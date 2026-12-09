# Group: KYU-DistSys

| Member | Name | Reg No. | Role | Branch / PR |
|---|---|---|---|---|
| A | ONESMAS NDIVO | CT101/G/20498/23 | RMI core, interfaces, exceptions | feature/rmi-core (PR #1, reviewed by B) |
| B | THUKU JOSPHAT  | CT101/G/19448/23 | Notification, leases, reaper | feature/notification (PR #2, reviewed by C) |
| C | SOLOMON MUKHOBE | CT101/G/19976/23 | Concurrency, dedupe, retry | feature/concurrency (PR #3, reviewed by D) |
| D | REVIVAL THURANIRA | CT101/G/18176/23 | JUnit tests + evidence capture | feature/tests (PR #4, reviewed by A) |
| E | SHADRACK OMONDI | CT101/G/21120/23 | Report, diagrams, README, perf graphs | feature/docs (PR #5, reviewed by B) |

Rules: nobody pushes to `main`; every merge goes through a reviewed PR; tag `v1.0`;
add `ewairi` as collaborator; never commit `target/` or secrets.

## Build and run
- Java sources use the `ke.kyu.grade` package under `src/main/java/ke/kyu/grade`.
- Maven compiles for Java 11 using `maven-compiler-plugin` 3.13.0.
- On Windows, use `scripts/build.cmd` to compile and `scripts/run-server.cmd`,
  `scripts/run-lecturer.cmd`, and `scripts/run-student.cmd` to launch processes.
  These scripts need JDK 11+ (`java` and `javac` on `PATH`) but do not require
  Maven to start the application.
- On Linux/macOS, the `scripts/run-*.sh` launchers use Maven and Bash.
- The server starts an RMI registry on port 1099 when one is not already
  available. Do not start a second server against the same registry.
- Generate fresh runtime logs and performance measurements on demand with
  `scripts/generate-evidence.cmd` (Windows) or
  `bash scripts/generate-evidence.sh` (Linux/macOS). These replace the generated
  evidence logs and `evidence/perf.csv`; do not edit those outputs by hand.
- Generate the report PDF and PNG diagrams/plots with
  `python scripts/generate-docs.py` after `evidence/perf.csv` exists.
  Update `docs/report.md` as the report source; do not edit generated images
  or `docs/report.pdf` by hand.