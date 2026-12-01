package ke.kyu.grade;

import ke.kyu.grade.common.UnknownStudentException;
import ke.kyu.grade.server.MarkStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkStoreTest {

    private MarkStore store;

    @BeforeEach
    void setUp() {
        store = new MarkStore();
    }

    @Test
    void storesAndReadsBackAMark() throws Exception {                 // T01
        store.put("KYU001", "SPC2401", 78);
        assertEquals(78, store.get("KYU001", "SPC2401"));
    }

    @Test
    void overwritesAnExistingMark() throws Exception {                // T02
        store.put("KYU001", "SPC2401", 78);
        store.put("KYU001", "SPC2401", 80);
        assertEquals(80, store.get("KYU001", "SPC2401"));
        assertEquals(2, store.submittedCount());
    }

    @Test
    void rejectsMarkAbove100() {                                      // T03
        assertThrows(IllegalArgumentException.class,
                () -> store.put("KYU001", "SPC2401", 150));
    }

    @Test
    void rejectsNegativeMark() {                                      // T04
        assertThrows(IllegalArgumentException.class,
                () -> store.put("KYU001", "SPC2401", -1));
    }

    @Test
    void unknownStudentThrows() {                                     // T05
        assertThrows(UnknownStudentException.class,
                () -> store.get("KYU999", "SPC2401"));
    }

    @Test
    void concurrentSubmitsLoseNoUpdates() throws Exception {          // T12
        final int threads = 20, perThread = 100;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger errors = new AtomicInteger();

        for (int t = 0; t < threads; t++) {
            final int id = t;
            pool.submit(() -> {
                try {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        store.put("S" + id + "_" + i, "SPC2401", 50 + (i % 50));
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS), "no deadlock");
        assertEquals(0, errors.get());
        assertEquals(threads * perThread, store.size());
        assertEquals(threads * perThread, store.submittedCount());   // no lost update
    }

    @Test
    void concurrentSameKeyStaysConsistent() throws Exception {
        final int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);

        for (int t = 0; t < threads; t++) {
            final int mark = t;
            pool.submit(() -> {
                start.await();
                store.put("KYU001", "SPC2401", mark);
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        int v = store.get("KYU001", "SPC2401");
        assertTrue(v >= 0 && v < threads);
        assertEquals(1, store.size());
        assertEquals(threads, store.submittedCount());
    }
}