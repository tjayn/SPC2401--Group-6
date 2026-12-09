# SPC2401 — KYUCampusGrade (Java RMI)

Distributed grading service: lecturers submit/publish marks, students read marks and
receive `markPublished` callbacks. Implements lease-based subscriptions, at-most-once
`submitMark`/`publishMarks` via request IDs, a notification thread pool, and no lock
held during a callback.

## Requirements
- JDK 11+
- Maven 3.8+ for Maven builds and tests

## Build
    mvn clean package          # compiles + runs all tests
    mvn -DskipTests package    # compile only

The Maven compiler plugin is configured as version 3.13.0 and compiles for
Java 11 (`maven.compiler.release`).

## Run on Linux/macOS (Bash)
Run these commands from the repository root. `GradeServer` creates an RMI
registry on port 1099 if one is not already running, so the separate registry
terminal is optional.

    # Terminal 1: optional standalone registry
    ./scripts/run-registry.sh

    # Terminal 2: server (binds "GradeService")
    ./scripts/run-server.sh

    # Terminal 3: lecturer submits KYU001/SPC2401 = 78, then publishes SPC2401
    ./scripts/run-lecturer.sh KYU001 SPC2401 78 SPC2401

    # Terminal 4: student subscribes and waits 60 seconds for events
    ./scripts/run-student.sh KYU001 SPC2401 60

## Run on Windows
The `.sh` scripts require Bash and cannot be run directly from PowerShell or
Command Prompt. The `.cmd` launchers compile the Java sources using `javac
--release 11` and start the process without Maven. They require a JDK 11+
installation with `java` and `javac` on `PATH`. `GradeServer` creates its own
RMI registry unless one is already running.

    :: Terminal 1: start the server (also starts the registry if needed)
    .\scripts\run-server.cmd

    :: Terminal 2: submit and publish a mark
    .\scripts\run-lecturer.cmd KYU001 SPC2401 78 SPC2401

    :: Terminal 3: subscribe and wait for notifications
    .\scripts\run-student.cmd KYU001 SPC2401 60

To override the default registry address, set `GRADE_REGISTRY_HOST` and
`GRADE_REGISTRY_PORT` before running the clients (for example,
`$env:GRADE_REGISTRY_HOST = "server-host"` in PowerShell).

To compile only on Windows, run `.\scripts\build.cmd`. The generated classes
are written to `target\classes`.

## Generate documentation assets
The report source and instructions are in `docs/`. To create the PDF and PNG
files from the project and current benchmark data, run:

    python scripts\generate-docs.py

This writes `docs\report.pdf`, `docs\class-diagram.png`,
`docs\perf-graphs\throughput.png`, and `docs\perf-graphs\latency.png`.
Generate fresh performance data first with the evidence generator. The docs
generator requires Python 3.10+ and Matplotlib; see `docs\README.md`.

## Generate evidence on demand
Run the evidence generator when you need fresh runtime evidence:

    # Windows
    .\scripts\generate-evidence.cmd

    # Linux/macOS (Bash)
    bash ./scripts/generate-evidence.sh

The generator starts an isolated local RMI service, performs lecturer and
student calls (including an offline-listener scenario), and benchmarks local
versus RMI reads at 1, 2, 4, 8, and 16 threads. It writes real run output to
`evidence/server.log`, `evidence/client-lecturer.log`,
`evidence/client-student-A.log`, `evidence/client-student-B.log`, and raw
measurements to `evidence/perf.csv`. Running it again replaces those generated
files; it does not create screenshots, diagrams, or report content.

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
<<<<<<< HEAD
    src/test/java/ke/kyu/grade
    docs/     report.md, report.pdf, class-diagram.png, perf-graphs/
    scripts/  Bash launchers (*.sh), Windows launchers/build (*.cmd)
=======
    src/test/java/ke/kyu/grade.
    docs/     report + diagrams + perf graphs
    evidence/ logs, screenshots, perf.csv
    scripts/  run-*.sh
>>>>>>> c54cd12034d81e908e7ee4482a395a26f373445a
