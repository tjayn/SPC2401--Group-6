package ke.kyu.grade.server;

import ke.kyu.grade.common.StudentListener;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Lease table with a background reaper. Snapshots are copies, so no lock is held. */
public class SubscriptionRegistry {

    private final ConcurrentHashMap<String, Subscription> subs = new ConcurrentHashMap<>();
    private final ScheduledExecutorService reaper;

    public SubscriptionRegistry(long reaperPeriodMillis) {
        this.reaper = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "lease-reaper");
            t.setDaemon(true);
            return t;
        });
        this.reaper.scheduleAtFixedRate(this::evictExpired,
                reaperPeriodMillis, reaperPeriodMillis, TimeUnit.MILLISECONDS);
    }

    public void add(String studentId, StudentListener listener, long leaseMillis) {
        subs.put(studentId, new Subscription(studentId, listener, leaseMillis));
    }

    public boolean remove(String studentId) {
        return subs.remove(studentId) != null;
    }

    public boolean remove(String studentId, Subscription expected) {
        return subs.remove(studentId, expected);
    }

    public boolean renew(String studentId, long leaseMillis) {
        Subscription s = subs.get(studentId);
        if (s == null || s.isExpired(System.currentTimeMillis())) return false;
        s.renew(leaseMillis);
        return true;
    }

    /** Copy of the live subscriptions interested in this unit; expired ones dropped. */
    public List<Subscription> snapshotForUnit(String unitCode) {
        long now = System.currentTimeMillis();
        List<Subscription> out = new ArrayList<>();
        for (Subscription s : subs.values()) {
            if (s.isExpired(now)) {
                subs.remove(s.studentId(), s);
                continue;
            }
            if (s.coversUnit(unitCode)) out.add(s);
        }
        return out;
    }

    public int size() { return subs.size(); }

    public void evictExpired() {
        long now = System.currentTimeMillis();
        subs.forEach((id, s) -> {
            if (s.isExpired(now)) subs.remove(id, s);
        });
    }

    public void shutdown() { reaper.shutdownNow(); }
}