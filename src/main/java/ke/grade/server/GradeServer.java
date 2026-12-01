package ke.kyu.grade.server;

import ke.kyu.grade.common.Config;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

/** Boots the registry (if absent), binds GradeService and installs a shutdown hook. */
public class GradeServer {

    public static void main(String[] args) throws Exception {
        final String host = Config.registryHost();
        final int port = Config.registryPort();
        final String name = Config.serviceName();

        Registry registry;
        boolean createdHere = false;
        try {
            registry = LocateRegistry.createRegistry(port);
            createdHere = true;
        } catch (RemoteException alreadyRunning) {
            registry = LocateRegistry.getRegistry(host, port);
        }

        final MarkStore store = new MarkStore();
        final SubscriptionRegistry subs = new SubscriptionRegistry(60_000L);
        final DedupeCache dedupe = new DedupeCache(600_000L);
        final GradeServiceImpl svc =
                new GradeServiceImpl(store, subs, dedupe, Config.notifierThreads());

        registry.rebind(name, svc);
        System.out.printf("[%tT] %s bound at %s:%d (notifier threads=%d)%n",
                System.currentTimeMillis(), name, host, port, Config.notifierThreads());

        final Registry reg = registry;
        final boolean created = createdHere;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                reg.unbind(name);
            } catch (Exception ignored) { }
            svc.shutdown();
            subs.shutdown();
            dedupe.shutdown();
            if (created) {
                try { UnicastRemoteObject.unexportObject(reg, true); } catch (Exception ignored) { }
            }
            System.out.println("GradeServer stopped");
        }, "server-shutdown"));
    }
}