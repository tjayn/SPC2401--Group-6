package ke.kyu.grade;

import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.InvalidMarkException;
import ke.kyu.grade.common.StudentListener;
import ke.kyu.grade.common.UnknownStudentException;
import ke.kyu.grade.server.DedupeCache;
import ke.kyu.grade.server.GradeServiceImpl;
import ke.kyu.grade.server.MarkStore;
import ke.kyu.grade.server.SubscriptionRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GradeServiceImplTest {

    private MarkStore store;
    private SubscriptionRegistry subs;
    private DedupeCache dedupe;
    private GradeServiceImpl svc;

    /** Local listener: called directly, so no RMI export is needed. */
    static final class FakeListener implements StudentListener {
        private final AtomicInteger calls = new AtomicInteger();
        private final CountDownLatch latch;
        private final boolean offline;
        volatile String lastUnit;

        FakeListener(int expected, boolean offline) {
            this.latch = new CountDownLatch(expected);
            this.offline = offline;
        }

        @Override
        public void markPublished(String unitCode) throws RemoteException {
            if (offline) throw new RemoteException("simulated client crash");
            lastUnit = unitCode;
            calls.incrementAndGet();
            latch.countDown();
        }

        boolean await(long ms) throws InterruptedException {
            return latch.await(ms, TimeUnit.MILLISECONDS);
        }

        int calls() { return calls.get(); }
    }

    @BeforeEach
    void setUp() throws Exception {
        store = new MarkStore();
        subs = new SubscriptionRegistry(60_000L);
        dedupe = new DedupeCache(600_000L);
        svc = new GradeServiceImpl(store, subs, dedupe, 20);
    }

    @AfterEach
    void tearDown() {
        svc.shutdown();
        subs.shutdown();
        dedupe.shutdown();
    }

    /* ---------- 6.1 core ---------- */

    @Test
    void submitThenGet() throws Exception {
        svc.submitMark("KYU001", "SPC2401", 78);
        assertEquals(78, svc.getMark("KYU001", "SPC2401"));
    }

    @Test
    void invalidMark150Rejected() {
        assertThrows(InvalidMarkException.class,
                () -> svc.submitMark("KYU001", "SPC2401", 150));
        assertEquals(0, store.size());
    }

    @Test
    void unknownStudentRejected() {
        assertThrows(UnknownStudentException.class,
                () -> svc.getMark("KYU999", "SPC2401"));
    }

    /* ---------- 6.2 notification ---------- */

    @Test
    void subscriberIsNotifiedOnPublish() throws Exception {           // T07
        svc.submitMark("KYU001", "SPC2401", 78);
        FakeListener l = new FakeListener(1, false);
        svc.subscribe("KYU001", l);
        svc.publishMarks("SPC2401");

        assertTrue(l.await(3000), "callback did not arrive");
        assertEquals("SPC2401", l.lastUnit);
        assertEquals(1, l.calls());
    }

    @Test
    void unreachableListenerIsSkippedAndOthersStillNotified() throws Exception {  // T08
        FakeListener dead = new FakeListener(0, true);
        FakeListener live = new FakeListener(1, false);
        svc.subscribe("KYU001", dead);
        svc.subscribe("KYU002", live);

        svc.publishMarks("SPC2401");

        assertTrue(live.await(3000), "live listener was starved");
        assertEquals(0, dead.calls());
        assertEquals(1, live.calls());
    }

    @Test
    void expiredLeaseIsNotNotified() throws Exception {               // T09
        FakeListener l = new FakeListener(0, false);
        svc.subscribe("KYU001", l, 200L);
        Thread.sleep(600L);
        svc.publishMarks("SPC2401");
        Thread.sleep(300L);
        assertEquals(0, l.calls(), "expired subscriber was still notified");
    }

    @Test
    void unsubscribeStopsNotifications() throws Exception {           // T10
        FakeListener l = new FakeListener(0, false);
        svc.subscribe("KYU001", l);
        svc.unsubscribe("KYU001");
        svc.publishMarks("SPC2401");
        Thread.sleep(300L);
        assertEquals(0, l.calls());
    }

    /* ---------- 6.4 at-most-once ---------- */

    @Test
    void retriedSubmitWithSameRequestIdAppliesOnce() throws Exception {  // T11
        svc.submitMark("REQ-1", "KYU001", "SPC2401", 78);
        svc.submitMark("REQ-1", "KYU001", "SPC2401", 78);      // simulated retry
        assertEquals(1, store.submittedCount());
        assertEquals(1, store.size());
    }

    @Test
    void repeatedPublishRequestIdNotifiesOnlyOnce() throws Exception {
        FakeListener l = new FakeListener(1, false);
        svc.subscribe("KYU001", l);
        svc.publishMarks("REQ-P1", "SPC2401");
        svc.publishMarks("REQ-P1", "SPC2401");                 // retry
        assertTrue(l.await(3000));
        Thread.sleep(300L);
        assertEquals(1, l.calls());
    }

    /* ---------- 4.2 regression: no lock held during callback ---------- */

    @Test
    void callbackThatCallsGetMarkDoesNotDeadlock() throws Exception {
        final GradeService self = svc;
        StudentListener reentrant = unit -> {
            try {
                self.getMark("KYU001", unit);
            } catch (UnknownStudentException ignored) {
                // first publish may run before the mark is visible in this test
            }
        };
        svc.submitMark("KYU001", "SPC2401", 78);
        svc.subscribe("KYU001", reentrant);

        ExecutorService one = Executors.newSingleThreadExecutor();
        Future<?> f = one.submit(() -> svc.publishMarks("SPC2401"));
        assertDoesNotThrow(() -> f.get(5, TimeUnit.SECONDS), "deadlock detected");
        one.shutdownNow();
    }
}