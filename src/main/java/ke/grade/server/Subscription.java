package ke.kyu.grade.server;

import ke.kyu.grade.common.StudentListener;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** One live subscription: listener stub + lease expiry + failure counter. */
public final class Subscription {

    private final String studentId;
    private final StudentListener listener;
    private final Set<String> units;          // empty set = interested in every unit
    private volatile long expiresAt;
    private volatile int failures;

    public Subscription(String studentId, StudentListener listener, long leaseMillis) {
        this(studentId, listener, Collections.emptySet(), leaseMillis);
    }

    public Subscription(String studentId, StudentListener listener,
                        Set<String> units, long leaseMillis) {
        this.studentId = Objects.requireNonNull(studentId);
        this.listener = Objects.requireNonNull(listener);
        this.units = units == null ? Collections.emptySet() : new HashSet<>(units);
        this.expiresAt = System.currentTimeMillis() + leaseMillis;
    }

    public String studentId()            { return studentId; }
    public StudentListener listener()    { return listener; }
    public int failures()                { return failures; }
    public long expiresAt()              { return expiresAt; }

    public boolean coversUnit(String unitCode) {
        return units.isEmpty() || units.contains(unitCode);
    }

    public boolean isExpired(long now)   { return now > expiresAt; }

    public void renew(long leaseMillis)  { expiresAt = System.currentTimeMillis() + leaseMillis; }

    public void onSuccess()              { failures = 0; }

    public void onFailure()              { failures++; }
}