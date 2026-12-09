package ke.kyu.grade.common;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface StudentListener extends Remote {
    void markPublished(String unitCode) throws RemoteException;
}