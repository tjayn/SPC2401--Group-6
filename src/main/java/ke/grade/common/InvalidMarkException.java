package ke.kyu.grade.common;

/** Checked exception: mark outside 0..100. Declared in the remote interface. */
public class InvalidMarkException extends Exception {

    private static final long serialVersionUID = 1L;
    private final int mark;

    public InvalidMarkException(int mark) {
        super("invalid mark: " + mark + " (expected 0..100)");
        this.mark = mark;
    }

    public int mark() { return mark; }
}