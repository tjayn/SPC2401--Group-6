package ke.kyu.grade.common;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Remote interface of KYUCampusGrade.
 * Scenario methods plus additive overloads that carry a requestId (at-most-once)
 * and a lease duration (subscription expiry).
 */
public interface GradeService extends Remote {

    /* ---------- scenario API ---------- */

    void submitMark(String studentId, String unitCode, int mark)
            throws RemoteException, InvalidMarkException;

    int getMark(String studentId, String unitCode)
            throws RemoteException, UnknownStudentException;

    void publishMarks(String unitCode) throws RemoteException;

    void subscribe(String studentId, StudentListener listener) throws RemoteException;

    void unsubscribe(String studentId) throws RemoteException;

    /* ---------- additive API (Sections 6.2 and 6.4) ---------- */

    /** Same as submitMark but idempotent: a repeated requestId applies once. */
    void submitMark(String requestId, String studentId, String unitCode, int mark)
            throws RemoteException, InvalidMarkException;

    /** Same as publishMarks but idempotent: a repeated requestId notifies once. */
    void publishMarks(String requestId, String unitCode) throws RemoteException;

    /** Subscribe with an explicit lease; the client must renew before it expires. */
    void subscribe(String studentId, StudentListener listener, long leaseMillis)
            throws RemoteException;

    /** Extends the lease. Returns false if the subscription is gone (re-subscribe). */
    boolean renewSubscription(String studentId, long leaseMillis) throws RemoteException;
}