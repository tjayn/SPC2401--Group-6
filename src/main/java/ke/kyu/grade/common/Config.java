package ke.kyu.grade.common;

/** All deployment settings come from -D properties; nothing is hard-coded. */
public final class Config {

    private Config() { }

    public static String registryHost() {
        return System.getProperty("grade.registry.host", "localhost");
    }

    public static int registryPort() {
        return Integer.getInteger("grade.registry.port", 1099);
    }

    public static String serviceName() {
        return System.getProperty("grade.service.name", "GradeService");
    }

    public static long leaseMillis() {
        return Long.getLong("grade.lease.millis", 120_000L);
    }

    public static int notifierThreads() {
        return Integer.getInteger("grade.notifier.threads", 20);
    }

    public static long callTimeoutMillis() {
        return Long.getLong("grade.call.timeout.millis", 3_000L);
    }

    /** Must be called before the first RMI call in a client JVM. */
    public static void applyRmiTimeouts() {
        System.setProperty("sun.rmi.transport.tcp.responseTimeout",
                Long.toString(callTimeoutMillis()));
        System.setProperty("sun.rmi.transport.connectionTimeout", "5000");
    }
}