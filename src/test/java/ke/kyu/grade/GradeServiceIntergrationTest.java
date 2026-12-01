package ke.kyu.grade;

import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.StudentListener;
import ke.kyu.grade.server.DedupeCache;
import ke.kyu.grade.server.GradeServiceImpl;
import ke.kyu.grade.server.MarkStore;
import ke.kyu.grade.server.SubscriptionRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Section 7.2 integration test: registry + GradeService + two client-side listeners
 * reaching the server over real RMI.
 */
class GradeServiceIntegrationTest {

    private static final Random RND = new Random();
    private static Registry registry;
    private static int port;

    private GradeServiceImpl svc;
    private SubscriptionRegistry subs;
    private DedupeCache dedupe;

    static final class QueueListener implements StudentListener {
        private final BlockingQueue<String> events = new LinkedBlockingQueue<>();
        @Override public void markPublished(String unitCode) { events.add(unitCode); }
        String poll(long seconds) throws InterruptedException {
            return events.poll(seconds, TimeUnit.SECONDS);
        }
    }

    private static StudentListener export(StudentListener l) throws RemoteException {
        return (StudentListener) UnicastRemoteObject.exportObject(l, 0);
    }

    @BeforeAll
    static void startRegistry() throws Exception {
        for (int i = 0; i < 20 && registry == null; i++) {
            int candidate = 20_000 + RND.nextInt(20_000);
            try {
                registry = LocateRegistry.createRegistry(candidate);
                port = candidate;
            } catch (RemoteException busy) {
                // try another port
            }
        }
        assertNotNull(registry, "could not start a registry on any port");
    }

    @AfterAll
    static void stopRegistry() throws Exception {
        UnicastRemoteObject.unexportObject(registry, true);
    }

    @BeforeEach
    void bindService() throws Exception {
        subs = new SubscriptionRegistry(60_000L);
        dedupe = new DedupeCache(600_000L);
        svc = new GradeServiceImpl(new MarkStore(), subs, dedupe, 20);
        registry.rebind("GradeService", svc);
    }

    @AfterEach
    void unbindService() throws Exception {
        try { registry.unbind("GradeService"); } catch (Exception ignored) { }
        svc.shutdown();
        subs.shutdown();
        dedupe.shutdown();
    }

    @Test
    void twoClientsBothReceiveNotificationOverRmi() throws Exception {
        GradeService clientA = (GradeService) registry.lookup("GradeService");
        GradeService clientB = (GradeService) registry.lookup("GradeService");

        QueueListener la = new QueueListener();
        QueueListener lb = new QueueListener();
        StudentListener stubA = export(la);
        StudentListener stubB = export(lb);

        clientA.subscribe("KYU001", stubA, 60_000L);
        clientB.subscribe("KYU002", stubB, 60_000L);

        clientA.submitMark("REQ-1", "KYU001", "SPC2401", 78);
        clientB.submitMark("REQ-2", "KYU002", "SPC2401", 66);
        clientA.publishMarks("REQ-P1", "SPC2401");

        assertEquals("SPC2401", la.poll(5), "client A missed the event");
        assertEquals("SPC2401", lb.poll(5), "client B missed the event");
        assertEquals(78, clientB.getMark("KYU001", "SPC2401"));

        UnicastRemoteObject.unexportObject(stubA, true);
        UnicastRemoteObject.unexportObject(stubB, true);
    }

    @Test
    void crashedClientDoesNotBlockTheOther() throws Exception {
        GradeService client = (GradeService) registry.lookup("GradeService");

        StudentListener dead = export(unit -> {
            throw new IllegalStateException("simulated client crash");
        });
        QueueListener live = new QueueListener();
        StudentListener liveStub = export(live);

        client.subscribe("KYU003", dead, 60_000L);
        client.subscribe("KYU004", liveStub, 60_000L);
        client.publishMarks("REQ-P2", "SPC2401");

        assertEquals("SPC2401", live.poll(5), "live client was starved by the dead one");

        UnicastRemoteObject.unexportObject(dead, true);
        UnicastRemoteObject.unexportObject(liveStub, true);
    }
}