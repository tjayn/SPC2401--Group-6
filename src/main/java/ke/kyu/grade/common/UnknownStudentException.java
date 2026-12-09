package ke.kyu.grade.common;

/** Checked exception: no mark stored for this student/unit pair. */
public class UnknownStudentException extends Exception {

    private static final long serialVersionUID = 1L;
    private final String studentId;
    private final String unitCode;

    public UnknownStudentException(String studentId, String unitCode) {
        super("no mark for student " + studentId + " in unit " + unitCode);
        this.studentId = studentId;
        this.unitCode = unitCode;
    }

    public String studentId() { return studentId; }
    public String unitCode()  { return unitCode; }
}