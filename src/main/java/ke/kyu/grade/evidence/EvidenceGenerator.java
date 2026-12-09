package ke.kyu.grade.evidence;

import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.StudentListener;
import ke.kyu.grade.server.DedupeCache;
import ke.kyu.grade.server.GradeServiceImpl;
import ke.kyu.grade.server.MarkStore;
import ke.kyu.grade.server.SubscriptionRegistry;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.RemoteObject;
import java.rmi.NoSuchObjectException;
import java.rmi.server.UnicastRemoteObject;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs local RMI scenarios and benchmarks, writing their actual output to evidence/. */
public final class EvidenceGenerator {

    private static final String UNIT = "SPC2401";
    private static final int[] THREAD_COUNTS = {1, 2, 4, 8, 16};
    private static final int OPERATIONS_PER_THREAD = 1_000;

    private final Path evidenceDirectory;
    private Registry registry;
    private GradeServiceImpl service;
    private MarkStore store;
    private SubscriptionRegistry subscriptions;
    private DedupeCache dedupe;
    private LoggingListener studentA;
    private LoggingListener studentB;

    private EvidenceGenerator(Path evidenceDirectory) {
        this.evidenceDirectory = evidenceDirectory.toAbsolutePath().normalize();
    }

    public static void main(String[] args) throws Exception {
        Path output = args.length == 0 ? Paths.get("evidence") : Paths.get(args[0]);
        new EvidenceGenerator(output).generate();
    }

    private void generate() throws Exception {
        Files.createDirectories(evidenceDirectory);
        Path serverLogPath = evidenceDirectory.resolve("server.log");

        try (PrintWriter lecturerLog = writer("client-lecturer.log");
             PrintWriter studentALog = writer("client-student-A.log");
             PrintWriter studentBLog = writer("client-student-B.log");
             OutputStream serverFile = Files.newOutputStream(serverLogPath,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
             ServerLogOutputStream serverOutput =
                     new ServerLogOutputStream(serverFile, System.out);
             PrintStream serverLog = new PrintStream(serverOutput, true,
                     StandardCharsets.UTF_8.name())) {
            PrintStream previousOut = System.out;
            PrintStream previousErr = System.err;
            System.setOut(serverLog);
            System.setErr(serverLog);
            try {
                runScenario(lecturerLog, studentALog, studentBLog, serverOutput);
            } finally {
                shutdownServer();
                serverLog.flush();
                System.setOut(previousOut);
                System.setErr(previousErr);
            }
        }

        System.out.println("Generated evidence in " + evidenceDirectory);
        System.out.println("  server.log");
        System.out.println("  client-lecturer.log");
        System.out.println("  client-student-A.log");
        System.out.println("  client-student-B.log");
        System.out.println("  perf.csv");
    }

    private PrintWriter writer(String fileName) throws IOException {
        return new PrintWriter(Files.newBufferedWriter(evidenceDirectory.resolve(fileName),
                StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING));
    }

    private void runScenario(PrintWriter lecturerLog, PrintWriter studentALog,
                             PrintWriter studentBLog, ServerLogOutputStream serverOutput)
            throws Exception {
        System.setProperty("java.rmi.server.hostname",
                System.getProperty("java.rmi.server.hostname", "127.0.0.1"));
        registry = LocateRegistry.createRegistry(0);
        store = new MarkStore();
        subscriptions = new SubscriptionRegistry(60_000L);
        dedupe = new DedupeCache(600_000L);
        service = new GradeServiceImpl(store, subscriptions, dedupe, 20);
        registry.rebind("GradeService", RemoteObject.toStub(service));
        GradeService remoteService = (GradeService) registry.lookup("GradeService");

        System.out.printf("[%tT] evidence RMI server started%n", System.currentTimeMillis());
        studentA = new LoggingListener(studentALog, 4);
        studentB = new LoggingListener(studentBLog, 0);

        remoteService.subscribe("KYU001", studentA, 60_000L);
        log(studentALog, "subscribed KYU001 lease=60000ms");
        remoteService.subscribe("KYU002", studentB, 60_000L);
        log(studentBLog, "subscribed KYU002 lease=60000ms");

        String submitRequest = "evidence-submit-" + UUID.randomUUID();
        remoteService.submitMark(submitRequest, "KYU001", UNIT, 78);
        log(lecturerLog, "submitMark OK student=KYU001 unit=" + UNIT
                + " mark=78 req=" + submitRequest);
        int mark = remoteService.getMark("KYU001", UNIT);
        log(lecturerLog, "getMark KYU001/" + UNIT + " = " + mark);

        remoteService.submitMark("evidence-submit-" + UUID.randomUUID(),
                "KYU002", UNIT, 66);
        log(lecturerLog, "submitMark OK student=KYU002 unit=" + UNIT + " mark=66");

        UnicastRemoteObject.unexportObject(studentB, true);
        log(studentBLog, "callback endpoint taken offline to exercise failed-delivery handling");
        for (int failure = 1; failure <= 3; failure++) {
            String requestId = "evidence-publish-" + UUID.randomUUID();
            remoteService.publishMarks(requestId, UNIT);
            log(lecturerLog, "publishMarks OK unit=" + UNIT + " req=" + requestId);
            if (!serverOutput.awaitOfflineWarnings(failure, 5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for offline subscriber evidence.");
            }
        }
        log(studentBLog, "offline callback was skipped after repeated delivery failures");

        long removalDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (subscriptions.size() != 1 && System.nanoTime() < removalDeadline) {
            Thread.sleep(10L);
        }
        if (subscriptions.size() != 1) {
            throw new IllegalStateException("Offline subscriber was not removed after repeated failures.");
        }

        String finalPublish = "evidence-publish-" + UUID.randomUUID();
        remoteService.publishMarks(finalPublish, UNIT);
        log(lecturerLog, "publishMarks OK unit=" + UNIT + " req=" + finalPublish);
        if (!studentA.awaitNotifications(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Student A did not receive all publication callbacks.");
        }

        boolean renewed = remoteService.renewSubscription("KYU001", 60_000L);
        log(studentALog, "lease renewal " + (renewed ? "succeeded" : "failed"));
        remoteService.unsubscribe("KYU001");
        log(studentALog, "unsubscribed KYU001");
        remoteService.unsubscribe("KYU002");
        log(studentBLog, "unsubscribed KYU002");

        store.put("BENCH", "PERF", 88);
        try (PrintWriter perf = writer("perf.csv")) {
            perf.println("mode,threads,operations,elapsed_ms,throughput_ops_per_sec,"
                    + "mean_latency_us,p50_latency_us,p95_latency_us,p99_latency_us");
            benchmark("local", service, perf);
            benchmark("rmi", remoteService, perf);
        }
        lecturerLog.flush();
        studentALog.flush();
        studentBLog.flush();
    }

    private static void benchmark(String mode, GradeService target, PrintWriter output)
            throws Exception {
        for (int threadCount : THREAD_COUNTS) {
            for (int i = 0; i < 50; i++) {
                target.getMark("BENCH", "PERF");
            }

            int operationCount = threadCount * OPERATIONS_PER_THREAD;
            long[] latencyNanos = new long[operationCount];
            CountDownLatch ready = new CountDownLatch(threadCount);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger nextIndex = new AtomicInteger();
            ExecutorService workers = Executors.newFixedThreadPool(threadCount);
            Future<?>[] tasks = new Future<?>[threadCount];
            try {
                for (int worker = 0; worker < threadCount; worker++) {
                    tasks[worker] = workers.submit(() -> {
                        ready.countDown();
                        start.await();
                        for (int i = 0; i < OPERATIONS_PER_THREAD; i++) {
                            int index = nextIndex.getAndIncrement();
                            long started = System.nanoTime();
                            target.getMark("BENCH", "PERF");
                            latencyNanos[index] = System.nanoTime() - started;
                        }
                        return null;
                    });
                }

                if (!ready.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Benchmark workers did not become ready.");
                }
                long started = System.nanoTime();
                start.countDown();
                for (Future<?> task : tasks) {
                    task.get();
                }
                long elapsed = System.nanoTime() - started;
                writeBenchmarkRow(mode, threadCount, latencyNanos, elapsed, output);
            } finally {
                start.countDown();
                workers.shutdownNow();
            }
        }
    }

    private static void writeBenchmarkRow(String mode, int threads, long[] latencyNanos,
                                         long elapsedNanos, PrintWriter output) {
        long totalLatency = 0;
        for (long latency : latencyNanos) {
            totalLatency += latency;
        }
        long[] sorted = latencyNanos.clone();
        Arrays.sort(sorted);
        double throughput = latencyNanos.length * 1_000_000_000.0 / elapsedNanos;
        double meanMicros = totalLatency / (double) latencyNanos.length / 1_000.0;
        output.printf(Locale.ROOT, "%s,%d,%d,%.3f,%.2f,%.3f,%.3f,%.3f,%.3f%n",
                mode, threads, latencyNanos.length, elapsedNanos / 1_000_000.0,
                throughput, meanMicros, percentileMicros(sorted, 0.50),
                percentileMicros(sorted, 0.95), percentileMicros(sorted, 0.99));
        output.flush();
    }

    private static double percentileMicros(long[] sortedNanos, double percentile) {
        int index = Math.max(0,
                (int) Math.ceil(percentile * sortedNanos.length) - 1);
        return sortedNanos[index] / 1_000.0;
    }

    private static void log(PrintWriter output, String message) {
        output.printf("[%tT] %s%n", System.currentTimeMillis(), message);
        output.flush();
    }

    private void shutdownServer() throws Exception {
        if (service != null) {
            service.shutdown();
        }
        if (subscriptions != null) {
            subscriptions.shutdown();
        }
        if (dedupe != null) {
            dedupe.shutdown();
        }
        unexportListener(studentA);
        unexportListener(studentB);
        if (registry != null) {
            try {
                UnicastRemoteObject.unexportObject(registry, true);
            } catch (NoSuchObjectException ignored) {
                // The registry was already unexported.
            }
        }
    }

    private static void unexportListener(LoggingListener listener) {
        if (listener == null) {
            return;
        }
        try {
            UnicastRemoteObject.unexportObject(listener, true);
        } catch (NoSuchObjectException ignored) {
            // The listener was already unexported.
        }
    }

    private static final class LoggingListener extends UnicastRemoteObject
            implements StudentListener {
        private final PrintWriter output;
        private final CountDownLatch notifications;

        private LoggingListener(PrintWriter output, int expectedNotifications)
                throws RemoteException {
            super(0);
            this.output = output;
            this.notifications = new CountDownLatch(expectedNotifications);
        }

        @Override
        public void markPublished(String unitCode) {
            log(output, "CALLBACK markPublished(" + unitCode + ")");
            notifications.countDown();
        }

        private boolean awaitNotifications(long timeout, TimeUnit unit)
                throws InterruptedException {
            return notifications.await(timeout, unit);
        }
    }

    private static final class ServerLogOutputStream extends OutputStream {
        private final OutputStream file;
        private final PrintStream console;
        private final StringBuilder line = new StringBuilder();
        private int offlineWarnings;

        private ServerLogOutputStream(OutputStream file, PrintStream console) {
            this.file = file;
            this.console = console;
        }

        @Override
        public synchronized void write(int value) throws IOException {
            file.write(value);
            console.write(value);
            if (value == '\n') {
                if (line.indexOf("WARN listener KYU002 unreachable") >= 0) {
                    offlineWarnings++;
                    notifyAll();
                }
                line.setLength(0);
            } else {
                line.append((char) (value & 0xff));
            }
        }

        @Override
        public synchronized void flush() throws IOException {
            file.flush();
            console.flush();
        }

        @Override
        public synchronized void close() throws IOException {
            file.close();
            flushConsole();
        }

        private void flushConsole() {
            console.flush();
        }

        private synchronized boolean awaitOfflineWarnings(int expected, long timeout,
                                                           TimeUnit unit)
                throws InterruptedException {
            long remaining = unit.toNanos(timeout);
            long deadline = System.nanoTime() + remaining;
            while (offlineWarnings < expected && remaining > 0) {
                TimeUnit.NANOSECONDS.timedWait(this, remaining);
                remaining = deadline - System.nanoTime();
            }
            return offlineWarnings >= expected;
        }
    }
}
