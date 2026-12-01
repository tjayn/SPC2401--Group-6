package ke.kyu.grade.server;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** requestId -> expiry. claim() is atomic per key, so a retried call applies once. */
public class DedupeCache {

    private final long ttlMillis;
    private final ConcurrentHashMap<String, Long> seen = new ConcurrentHashMap<>();
    private final ScheduledExecutorService purger;

    public DedupeCache(long ttlMillis) {
        this.ttlMillis = ttlMillis;
        this.purger = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dedupe-purger");
            t.setDaemon(true);
            return t;
        });
        long period = Math.max(1_000L, ttlMillis / 2);
        this.purger.scheduleAtFixedRate(this::purgeExpired, period, period, TimeUnit.MILLISECONDS);
    }

    /** @return true if this is the first time the requestId is seen (go ahead and apply). */
    public boolean claim(String requestId) {
        if (requestId == null) return true;
        long now = System.currentTimeMillis();
        final boolean[] claimed = {false};
        seen.compute(requestId, (k, expiry) -> {
            if (expiry == null || expiry < now) {
                claimed[0] = true;
                return now + ttlMillis;
            }
            return expiry;
        });
        return claimed[0];
    }

    public int size() { return seen.size(); }

    public void purgeExpired() {
        long now = System.currentTimeMillis();
        seen.forEach((k, expiry) -> {
            if (expiry < now) seen.remove(k, expiry);
        });
    }

    public void shutdown() { purger.shutdownNow(); }
}