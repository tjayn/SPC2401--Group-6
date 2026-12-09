package ke.kyu.grade.client;

import ke.kyu.grade.common.StudentListener;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Exported callback object; queues events so the RMI thread returns fast. */
public class StudentListenerImpl extends UnicastRemoteObject implements StudentListener {

    private final BlockingQueue<String> events = new LinkedBlockingQueue<>();

    public StudentListenerImpl() throws RemoteException {
        super(0);
    }

    @Override
    public void markPublished(String unitCode) {
        events.add(unitCode);
        System.out.printf("[%tT] CALLBACK markPublished(%s)%n",
                System.currentTimeMillis(), unitCode);
    }

    public String awaitEvent(long timeoutMillis) throws InterruptedException {
        return events.poll(Math.max(1L, timeoutMillis), TimeUnit.MILLISECONDS);
    }
}