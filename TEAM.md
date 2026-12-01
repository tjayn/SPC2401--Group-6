# Group: KYU-DistSys

| Member | Name | Reg No. | Role | Branch / PR |
|---|---|---|---|---|
| A | name | CT101/… | RMI core, interfaces, exceptions | feature/rmi-core (PR #1, reviewed by B) |
| B | name | CT101/… | Notification, leases, reaper | feature/notification (PR #2, reviewed by C) |
| C | name | CT101/… | Concurrency, dedupe, retry | feature/concurrency (PR #3, reviewed by D) |
| D | name | CT101/… | JUnit tests + evidence capture | feature/tests (PR #4, reviewed by A) |
| E | name | CT101/… | Report, diagrams, README, perf graphs | feature/docs (PR #5, reviewed by B) |

Rules: nobody pushes to `main`; every merge goes through a reviewed PR; tag `v1.0`;
add `ewairi` as collaborator; never commit `target/` or secrets.