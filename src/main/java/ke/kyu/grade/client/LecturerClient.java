package ke.kyu.grade.client;

import ke.kyu.grade.common.Config;
import ke.kyu.grade.common.GradeService;
import ke.kyu.grade.common.InvalidMarkException;
import ke.kyu.grade.common.UnknownStudentException;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.UUID;

/**
 * Usage: LecturerClient [studentId] [unitCode] [mark] [unitToPublish]
 * Example: LecturerClient KYU001 SPC2401 78 SPC2401
 */
public class LecturerClient {

    public static void main(String[] args) {
        Config.applyRmiTimeouts();

        String studentId = args.length > 0 ? args[0] : "KYU001";
        String unitCode  = args.length > 1 ? args[1] : "SPC2401";
        int mark         = args.length > 2 ? Integer.parseInt(args[2]) : 78;
        String toPublish = args.length > 3 ? args[3] : null;

        try {
            Registry registry = LocateRegistry.getRegistry(
                    Config.registryHost(), Config.registryPort());
            GradeService svc = (GradeService) registry.lookup(Config.serviceName());

            String submitReq = "sub-" + UUID.randomUUID();
            Retry.submit(svc, submitReq, studentId, unitCode, mark);
            System.out.printf("[%tT] submitMark OK req=%s%n",
                    System.currentTimeMillis(), submitReq);

            System.out.printf("[%tT] getMark %s/%s = %d%n",
                    System.currentTimeMillis(), studentId, unitCode,
                    Retry.getMark(svc, studentId, unitCode));

            if (toPublish != null) {
                String pubReq = "pub-" + UUID.randomUUID();
                Retry.publish(svc, pubReq, toPublish);
                System.out.printf("[%tT] publishMarks OK unit=%s req=%s%n",
                        System.currentTimeMillis(), toPublish, pubReq);
            }
        } catch (InvalidMarkException e) {
            System.err.println("REJECTED: " + e.getMessage());
            System.exit(3);
        } catch (UnknownStudentException e) {
            System.err.println("NOT FOUND: " + e.getMessage());
            System.exit(4);
        } catch (Exception e) {
            System.err.println("lecturer client failed: " + e);
            e.printStackTrace();
            System.exit(1);
        }
    }
}