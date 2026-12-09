package ke.kyu.grade.server;

import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.InvalidMarkException;
import ke.kyu.grade.common.StudentListener;
import ke.kyu.grade.common.UnknownStudentException;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * GradeService implementation.
 *  - thread-safe store (MarkStore)
 *  - at-most-once submitMark/publishMarks via DedupeCache
 *  - callbacks from a bounded pool, never with a lock held (fixes 4.2)
 */
public class GradeServiceImpl extends UnicastRemoteObject implements GradeService {

    private static final int MAX_FAILURES = 3;

    private final MarkStore store;
    private final SubscriptionRegistry subs;
    private final DedupeCache dedupe;
    private final ExecutorService notifyPool;

    public GradeServiceImpl(MarkStore store,
                            SubscriptionRegistry subs,
                            DedupeCache dedupe,
                            int notifierThreads) throws RemoteException {
        super(0);                                   // anonymous port
        this.store = store;
        this.subs = subs;
        this.dedupe = dedupe;
        this.notifyPool = Executors.newFixedThreadPool(notifierThreads, r -> {
            Thread t = new Thread(r, "notifier");
            t.setDaemon(true);
            return t;
        });
    }

    /* ---------------- submitMark ---------------- */

    @Override
    public void submitMark(String studentId, String unitCode, int mark)
            throws InvalidMarkException {
        submitMark(UUID.randomUUID().toString(), studentId, unitCode, mark);
    }

    @Override
    public void submitMark(String requestId, String studentId, String unitCode, int mark)
            throws InvalidMarkException {
        if (mark < 0 || mark > 100) throw new InvalidMarkException(mark);
        if (!dedupe.claim(requestId)) return;        // retried call: apply once
        try {
            store.put(studentId, unitCode, mark);
            System.out.printf("[%tT] submitMark %s/%s=%d req=%s%n",
                    System.currentTimeMillis(), studentId, unitCode, mark, requestId);
        } catch (IllegalArgumentException e) {
            throw new InvalidMarkException(mark);
        }
    }

    /* ---------------- getMark ---------------- */

    @Override
    public int getMark(String studentId, String unitCode) throws UnknownStudentException {
        return store.get(studentId, unitCode);
    }

    /* ---------------- publishMarks ---------------- */

    @Override
    public void publishMarks(String unitCode) {
        publishMarks(UUID.randomUUID().toString(), unitCode);
    }

    @Override
    public void publishMarks(String requestId, String unitCode) {
        if (!dedupe.claim(requestId)) return;        // at-most-once
        List<Subscription> snapshot = subs.snapshotForUnit(unitCode);  // copy, no lock held
        System.out.printf("[%tT] publishMarks %s -> %d subscriber(s) req=%s%n",
                System.currentTimeMillis(), unitCode, snapshot.size(), requestId);
        for (Subscription s : snapshot) {
            notifyPool.execute(() -> deliver(s, unitCode));            // callback off-lock
        }
    }

    private void deliver(Subscription s, String unitCode) {
        try {
            s.listener().markPublished(unitCode);
            s.onSuccess();
        } catch (Exception e) {                       // RemoteException or runtime failure
            s.onFailure();
            System.err.printf("[%tT] WARN listener %s unreachable (%s) failures=%d%n",
                    System.currentTimeMillis(), s.studentId(), e.toString(), s.failures());
            if (s.failures() >= MAX_FAILURES) subs.remove(s.studentId(), s);
        }
    }

    /* ---------------- subscribe / unsubscribe / renew ---------------- */

    @Override
    public void subscribe(String studentId, StudentListener listener) {
        subscribe(studentId, listener, 120_000L);
    }

    @Override
    public void subscribe(String studentId, StudentListener listener, long leaseMillis) {
        subs.add(studentId, listener, leaseMillis);
        System.out.printf("[%tT] subscribe %s lease=%dms%n",
                System.currentTimeMillis(), studentId, leaseMillis);
    }

    @Override
    public void unsubscribe(String studentId) {
        boolean removed = subs.remove(studentId);
        System.out.printf("[%tT] unsubscribe %s removed=%s%n",
                System.currentTimeMillis(), studentId, removed);
    }

    @Override
    public boolean renewSubscription(String studentId, long leaseMillis) {
        return subs.renew(studentId, leaseMillis);
    }

    /* ---------------- lifecycle ---------------- */

    public void shutdown() {
        notifyPool.shutdownNow();
        try {
            UnicastRemoteObject.unexportObject(this, true);
        } catch (Exception ignored) {
            // already unexported
        }
    }
}