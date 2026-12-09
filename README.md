# SPC2401 — KYUCampusGrade (Java RMI)

Distributed grading service: lecturers submit/publish marks, students read marks and
receive `markPublished` callbacks. Implements lease-based subscriptions, at-most-once
`submitMark`/`publishMarks` via request IDs, a notification thread pool, and no lock
held during a callback.

## Requirements
- JDK 11+
- Maven 3.8+

## Build
    mvn clean package          # compiles + runs all tests
    mvn -DskipTests package    # compile only

## Run (4 terminals)
    # 1. registry (optional: GradeServer creates one if absent)
    ./scripts/run-registry.sh

    # 2. server (binds "GradeService")
    ./scripts/run-server.sh

    # 3. lecturer: submit KYU001/SPC2401 = 78, then publish SPC2401
    ./scripts/run-lecturer.sh KYU001 SPC2401 78 SPC2401

    # 4. student: subscribe, wait 60 s for events
    ./scripts/run-student.sh KYU001 SPC2401 60

## Tests
    mvn test
    mvn -Dtest=GradeServiceIntegrationTest test

## Configuration (no hard-coded host or port)
| Property | Default | Meaning |
|---|---|---|
| -Dgrade.registry.host | localhost | registry host |
| -Dgrade.registry.port | 1099 | registry port |
| -Dgrade.service.name | GradeService | bound name |
| -Dgrade.lease.millis | 120000 | subscription lease |
| -Dgrade.notifier.threads | 20 | callback pool size |
| -Dgrade.call.timeout.millis | 3000 | RMI call timeout |

Multi-host: add `-Djava.rmi.server.hostname=<server-ip>` to the server JVM.

## Layout
    src/main/java/ke/kyu/grade/{common,server,client}
    src/test/java/ke/kyu/grade.
    docs/     report + diagrams + perf graphs
    evidence/ logs, screenshots, perf.csv
    scripts/  run-*.sh
