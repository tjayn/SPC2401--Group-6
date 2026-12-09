# KYUCampusGrade: Distributed Grading Service

**Course project:** SPC2401  
**Group:** KYU-DistSys  
**Implementation:** Java 11+ and Java RMI  
**Report generated from:** project source, test sources, and `evidence/` outputs

## Abstract

KYUCampusGrade is a Java RMI service for submitting and retrieving student marks
and publishing notifications to subscribed student clients. The implementation
uses a thread-safe in-memory mark store, request-ID deduplication, expiring
subscriptions, and asynchronous callbacks. This report describes the current
implementation and records the verification that was actually performed. It
does not treat an unrun test suite or a generated sample as a successful
production deployment.

## 1. Introduction

The project demonstrates a distributed client/server grading workflow. A
lecturer submits a mark for a student and unit, reads the stored mark, and may
publish marks for a unit. Student clients subscribe to the service and receive
remote `markPublished` callbacks. The Java RMI registry locates the remote
service; callback objects are exported by student clients and passed to the
service as remote references.

The main design goals are:

- Keep the service API and serializable value types in a shared package.
- Make concurrent mark updates safe and reject marks outside 0-100.
- Avoid duplicate writes or publications when a request is retried.
- Expire stale subscriptions and renew active leases.
- Deliver callbacks outside service locks and isolate failed clients.
- Keep registry, lease, retry-timeout, and notifier settings configurable.

## 2. Functional and quality requirements

The service provides operations to submit and retrieve marks, publish a unit,
subscribe and unsubscribe a listener, and renew a subscription lease. The
request-ID overloads of `submitMark` and `publishMarks` provide at-most-once
behavior while their identifiers remain in the deduplication cache.

Marks are validated in the range 0-100. Missing marks are reported with the
checked `UnknownStudentException`; invalid marks use the checked
`InvalidMarkException`. `MarkRecord` is a serializable value object containing
student ID, unit code, mark, and version. The current service lookup API returns
the mark as an integer.

The implementation targets Java 11 (`maven.compiler.release=11`) and uses JUnit
5 for its automated tests. The service stores marks in memory; they are not
persisted across a server restart.

## 3. Architecture

The shared `ke.kyu.grade.common` package contains `GradeService`,
`StudentListener`, `MarkRecord`, the checked exceptions, and `Config`.
`GradeServer` creates or connects to an RMI registry and binds the service name.
`GradeServiceImpl` coordinates `MarkStore`, `DedupeCache`, and
`SubscriptionRegistry`. `Subscription` holds each remote listener, expiry, and
delivery-failure count.

The lecturer client calls the grade service through the registry. A student
client exports `StudentListenerImpl`, subscribes that remote callback, renews
its lease, reads its mark, and unsubscribes when it exits. `Retry` retries
remote calls using the same request ID so that the server can recognize a
replay.

The generated [class diagram](class-diagram.png) summarizes these types and
their relationships. In the current client API, subscriptions cover all
published units; the internal `Subscription` type can also represent a
unit-filtered subscription.

## 4. Concurrency and failure handling

`MarkStore` uses concurrent maps and atomic counters for mark values, versions,
and submission counts. `DedupeCache` uses an atomic per-key map computation and
a TTL-based purger. `SubscriptionRegistry` stores subscriptions in a
`ConcurrentHashMap`, removes expired entries, and returns a snapshot for each
publication.

`GradeServiceImpl` submits callback work to a fixed-size notification pool
after taking the subscription snapshot. It does not hold a subscription lock
while invoking a client. A failed callback increments that subscription's
failure count; after three failures, the subscription is removed. Student
clients renew leases periodically and attempt to resubscribe if a renewal
reports that their subscription has expired.

The retry helper makes up to three attempts for remote calls. Submit and
publish retries preserve their original request IDs; the configured RMI
response timeout defaults to 3000 ms.

## 5. Build, configuration, and operation

Requirements are a JDK 11 or newer. Maven 3.8 or newer is required for Maven
builds and JUnit tests. The configured Maven compiler plugin is 3.13.0.
Windows users can compile and launch the application with the `.cmd` scripts;
these use `javac --release 11` and do not require Maven for runtime startup.

Typical Windows startup uses separate terminals:

1. `.\scripts\run-server.cmd`
2. `.\scripts\run-lecturer.cmd KYU001 SPC2401 78 SPC2401`
3. `.\scripts\run-student.cmd KYU001 SPC2401 60`

`GradeServer` creates a registry on port 1099 if one is not already running.
The host and port can be overridden with `GRADE_REGISTRY_HOST` and
`GRADE_REGISTRY_PORT`. Java system-property defaults are:

- `grade.registry.host=localhost`
- `grade.registry.port=1099`
- `grade.service.name=GradeService`
- `grade.lease.millis=120000`
- `grade.notifier.threads=20`
- `grade.call.timeout.millis=3000`

The Bash launchers are under `scripts/` and use Maven. Windows PowerShell or
Command Prompt users should use the `.cmd` launchers rather than running `.sh`
files directly.

## 6. Performance and runtime evidence

The opt-in evidence generator starts an isolated local RMI registry and service,
exercises lecturer and student operations, simulates a subscriber whose
callback endpoint is offline, and benchmarks local service calls against RMI
calls. The benchmark measures `getMark` at 1, 2, 4, 8, and 16 concurrent
threads, recording operation count, elapsed time, throughput, mean latency,
and p50/p95/p99 latency.

The raw measurements are in `evidence/perf.csv`. The generated throughput and
latency plots are [throughput.png](perf-graphs/throughput.png) and
[latency.png](perf-graphs/latency.png). These are local measurements and are
environment-dependent; they should not be interpreted as production capacity
claims. Generate fresh source data with `scripts/generate-evidence.cmd` on
Windows or `bash scripts/generate-evidence.sh` on Linux/macOS, then regenerate
the report and plots with `python scripts/generate-docs.py`.

## 7. Test and verification report

The checked-in Java test sources contain 19 `@Test` methods: 7 in
`MarkStoreTest`, 10 in `GradeServiceImplTest`, and 2 in
`GradeServiceIntegrationTest`. They cover mark validation and concurrency,
subscription delivery and expiry, request deduplication, callback failure
handling, the callback/get-mark deadlock regression, and real RMI callbacks.

The supplied checklist also names a separate `DedupeCacheTest`. That test file
is not present in the current repository, so the two cache-specific tests
listed there are not included in the count above.

**Verification performed for this report:** all production Java sources,
including the evidence generator, compiled with `javac --release 11`. The
on-demand evidence generator completed its RMI scenario and wrote ten
benchmark rows (local and RMI at five thread counts). The existing server on
port 1099 remained available because the generator uses an isolated registry.

**Not verified here:** `mvn test` and the JUnit suite. Maven was unavailable in
the environment during this run. Do not report the JUnit suite as passing until
it has been run successfully with Maven.

## 8. Contribution statement

The supplied `TEAM.md` contains role descriptions but still uses placeholder
names and registration numbers. The following role allocation is transcribed
from that template; individual names, registration numbers, and actual
contributions must be confirmed by the team before submission.

- Member A: RMI core, interfaces, and exceptions.
- Member B: notifications, leases, and the reaper.
- Member C: concurrency, deduplication, and retry.
- Member D: JUnit tests and evidence capture.
- Member E: report, diagrams, README, and performance graphs.
