package ke.kyu.grade.client;

import ke.kyu.grade.common.GradeService;

import java.rmi.RemoteException;

/** Retries RMI calls with the SAME requestId, so the server dedupes a replay. */
public final class Retry {

    private static final int MAX_ATTEMPTS = 3;
    private static final long BACKOFF_MILLIS = 500L;

    private Retry() { }

    @FunctionalInterface
    private interface RemoteCall<T> {
        T run() throws Exception;
    }

    private static <T> T withRetry(String what, RemoteCall<T> call) throws Exception {
        RemoteException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return call.run();
            } catch (RemoteException e) {
                last = e;
                System.err.printf("[%tT] %s attempt %d/%d failed: %s%n",
                        System.currentTimeMillis(), what, attempt, MAX_ATTEMPTS, e.toString());
                if (attempt < MAX_ATTEMPTS) Thread.sleep(BACKOFF_MILLIS * attempt);
            }
        }
        throw last;
    }

    public static void submit(GradeService svc, String requestId,
                              String studentId, String unitCode, int mark) throws Exception {
        withRetry("submitMark(" + studentId + "," + unitCode + ")",
                () -> { svc.submitMark(requestId, studentId, unitCode, mark); return null; });
    }

    public static void publish(GradeService svc, String requestId, String unitCode)
            throws Exception {
        withRetry("publishMarks(" + unitCode + ")",
                () -> { svc.publishMarks(requestId, unitCode); return null; });
    }

    public static int getMark(GradeService svc, String studentId, String unitCode)
            throws Exception {
        return withRetry("getMark(" + studentId + "," + unitCode + ")",
                () -> svc.getMark(studentId, unitCode));
    }
}