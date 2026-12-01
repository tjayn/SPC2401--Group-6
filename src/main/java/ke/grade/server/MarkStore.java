package ke.kyu.grade.server;

import ke.kyu.grade.common.MarkRecord;
import ke.kyu.grade.common.UnknownStudentException;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe mark store (fixes Section 4.1 defects 1 and 2):
 * ConcurrentHashMap for the map and AtomicLong for the counter, so no lost updates.
 */
public class MarkStore {

    private final ConcurrentHashMap<String, Integer> marks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> versions = new ConcurrentHashMap<>();
    private final AtomicLong submitted = new AtomicLong();
    private final AtomicLong versionSeq = new AtomicLong();

    private static String key(String studentId, String unitCode) {
        return studentId + "|" + unitCode;
    }

    public void put(String studentId, String unitCode, int mark) {
        if (mark < 0 || mark > 100)
            throw new IllegalArgumentException("mark out of range: " + mark);
        marks.put(key(studentId, unitCode), mark);
        versions.put(key(studentId, unitCode), versionSeq.incrementAndGet());
        submitted.incrementAndGet();
    }

    public int get(String studentId, String unitCode) throws UnknownStudentException {
        Integer v = marks.get(key(studentId, unitCode));
        if (v == null) throw new UnknownStudentException(studentId, unitCode);
        return v;
    }

    public MarkRecord record(String studentId, String unitCode) throws UnknownStudentException {
        int m = get(studentId, unitCode);
        long ver = versions.getOrDefault(key(studentId, unitCode), 0L);
        return new MarkRecord(studentId, unitCode, m, ver);
    }

    public boolean contains(String studentId, String unitCode) {
        return marks.containsKey(key(studentId, unitCode));
    }

    public int size()                 { return marks.size(); }
    public long submittedCount()      { return submitted.get(); }
    public Set<String> allKeys()      { return marks.keySet(); }

    public void clear() {
        marks.clear();
        versions.clear();
        submitted.set(0);
    }
}