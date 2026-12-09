package ke.kyu.grade.common;

import java.io.Serializable;
import java.util.Objects;

/**
 * Serializable value object (by-value parameter / return type).
 * Carries a per-key version so stale replica reads can be detected.
 */
public final class MarkRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final String unitCode;
    private final int mark;
    private final long version;

    public MarkRecord(String studentId, String unitCode, int mark, long version) {
        this.studentId = Objects.requireNonNull(studentId);
        this.unitCode = Objects.requireNonNull(unitCode);
        this.mark = mark;
        this.version = version;
    }

    public String studentId() { return studentId; }
    public String unitCode()  { return unitCode; }
    public int mark()         { return mark; }
    public long version()     { return version; }

    @Override public String toString() {
        return "MarkRecord{" + studentId + "/" + unitCode + "=" + mark + ", v" + version + '}';
    }
}