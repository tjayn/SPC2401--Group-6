package ke.kyu.grade.client;

import ke.kyu.grade.common.Config;
import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.StudentListener;
import ke.kyu.grade.common.UnknownStudentException;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/**
 * Usage: StudentClient [studentId] [unitCode] [waitSeconds]
 * Example: StudentClient KYU001 SPC2401 60
 */
public class StudentClient {

    public static void main(String[] args) throws Exception {
        Config.applyRmiTimeouts();

        String studentId  = args.length > 0 ? args[0] : "KYU001";
        String unitCode   = args.length > 1 ? args[1] : "SPC2401";
        int waitSeconds   = args.length > 2 ? Integer.parseInt(args[2]) : 60;
        final long lease  = Config.leaseMillis();

        Registry registry = LocateRegistry.getRegistry(
                Config.registryHost(), Config.registryPort());
        GradeService svc = (GradeService) registry.lookup(Config.serviceName());

        final StudentListenerImpl listener = new StudentListenerImpl();
        if (!subscribeWithRetry(svc, studentId, listener, lease)) {
            System.err.println("could not subscribe, giving up");
            System.exit(1);
        }
        System.out.printf("[%tT] subscribed %s (lease %d ms)%n",
                System.currentTimeMillis(), studentId, lease);

        Thread renewer = new Thread(() -> renewLoop(svc, studentId, listener, lease),
                "lease-renewer");
        renewer.setDaemon(true);
        renewer.start();

        try {
            System.out.printf("[%tT] current mark %s/%s = %d%n",
                    System.currentTimeMillis(), studentId, unitCode,
                    svc.getMark(studentId, unitCode));
        } catch (UnknownStudentException e) {
            System.out.printf("[%tT] no mark stored yet for %s/%s%n",
                    System.currentTimeMillis(), studentId, unitCode);
        }

        long deadline = System.currentTimeMillis() + waitSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            String unit = listener.awaitEvent(deadline - System.currentTimeMillis());
            if (unit == null) break;
            System.out.printf("[%tT] EVENT unit=%s mark=%s%n",
                    System.currentTimeMillis(), unit, safeGet(svc, studentId, unit));
        }

        renewer.interrupt();
        try {
            svc.unsubscribe(studentId);
        } catch (RemoteException e) {
            System.err.println("unsubscribe failed: " + e);
        }
        UnicastRemoteObject.unexportObject(listener, true);
        System.out.printf("[%tT] unsubscribed and exiting%n", System.currentTimeMillis());
    }

    private static boolean subscribeWithRetry(GradeService svc, String studentId,
                                              StudentListener listener, long lease) {
        for (int attempt = 1; attempt <= 5; attempt++) {
            try {
                svc.subscribe(studentId, listener, lease);
                return true;
            } catch (RemoteException e) {
                System.err.printf("[%tT] subscribe attempt %d failed: %s%n",
                        System.currentTimeMillis(), attempt, e.toString());
                try {
                    Thread.sleep(500L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return false;
    }

    private static void renewLoop(GradeService svc, String studentId,
                                  StudentListener listener, long lease) {
        long sleep = Math.max(250L, lease / 2);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                Thread.sleep(sleep);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            try {
                if (!svc.renewSubscription(studentId, lease)) {
                    System.err.printf("[%tT] lease lost for %s, re-subscribing%n",
                            System.currentTimeMillis(), studentId);
                    svc.subscribe(studentId, listener, lease);
                }
            } catch (RemoteException e) {
                System.err.printf("[%tT] renew failed: %s%n",
                        System.currentTimeMillis(), e.toString());
            }
        }
    }

    private static String safeGet(GradeService svc, String studentId, String unitCode) {
        try {
            return Integer.toString(svc.getMark(studentId, unitCode));
        } catch (UnknownStudentException e) {
            return "unknown";
        } catch (RemoteException e) {
            return "unreachable";
        }
    }
}