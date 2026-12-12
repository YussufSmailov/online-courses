# Architecture

Online Courses: four Spring Boot microservices behind Spring Cloud Gateway.
Each service owns its own PostgreSQL database; services talk to each other through Kafka,
plus one synchronous REST call (enrollment → course). Everything starts with `docker compose up`.

enrollment-service coordinates the saga: it keeps the saga state and decides the next step, but talks to other
services only through Kafka events (no direct calls), except the synchronous course lookup.
Why: [ADR 0004](adr/0004-enrollment-saga-over-kafka.md). Step by step: [flow.md](flow.md).

## Component diagram

```mermaid
flowchart LR
    client([Client: Postman, browser]) -->|":8080"| gw[gateway<br/>Spring Cloud Gateway]

    gw -->|"/api/v1/auth/**, /api/v1/users/**"| identity[identity-service :8081]
    gw -->|"/api/v1/courses/**"| course[course-service :8082]
    gw -->|"/api/v1/enrollments/**"| enrollment[enrollment-service :8083]
    gw -->|"/api/v1/payments/**, /api/v1/certificates/**"| payment[payment-service :8084]

    enrollment -->|"REST GET /api/v1/courses/{id}<br/>timeouts + circuit breaker"| course

    identity --- identity_db[(identity_db)]
    course --- course_db[(course_db)]
    enrollment --- enrollment_db[(enrollment_db)]
    payment --- payment_db[(payment_db)]

    subgraph kafka [Kafka]
        t1[[enrollment-events]]
        t2[[course-events]]
        t3[[payment-events]]
        dlt[[enrollment-events.DLT<br/>course-events.DLT<br/>payment-events.DLT]]
    end

    enrollment -->|publish| t1
    t1 -->|consume| course
    t1 -->|consume| payment
    course -->|publish| t2
    t2 -->|consume| enrollment
    payment -->|publish| t3
    t3 -->|consume| enrollment
    course & enrollment & payment -.->|"after 3 failed retries<br/>or unreadable message"| dlt

    prometheus[Prometheus :9090] -.->|"scrape /actuator/prometheus"| gw
    prometheus -.-> identity
    prometheus -.-> course
    prometheus -.-> enrollment
    prometheus -.-> payment
    grafana[Grafana :3001] -->|PromQL queries| prometheus
```

- Only the gateway (8080), Prometheus (9090) and Grafana (3001) are published to the host for clients. The four services have no
  `ports:` in `docker-compose.yml` and are reachable only through the gateway.
  PostgreSQL (`POSTGRES_HOST_PORT`, default 15432) and Kafka (29092) are published only for running a service
  from the IDE (`dev` profile).
- One PostgreSQL container holds four databases (`infra/postgres/init-databases.sh`); each service has its own
  database and user and never reads another service's database.
- Every service validates the JWT itself; the gateway checks it first and forwards it with `X-Correlation-Id`.

## Context map

```mermaid
flowchart LR
    identity["Identity context<br/>users, roles, JWT"]
    catalog["Catalog context<br/>courses, lessons, seats"]
    enrollment["Enrollment context<br/>enrollments, saga"]
    payment["Payment context<br/>payments, certificates"]
    common{{"common: shared kernel<br/>events, error format,<br/>JWT validation, correlation id"}}

    identity -- "JWT (U → D), every context conforms" --> catalog
    identity -- "JWT (U → D)" --> enrollment
    identity -- "JWT (U → D)" --> payment

    catalog -- "U → D: REST course lookup<br/>+ SeatReserved / SeatRejected" --> enrollment
    enrollment -- "U → D: EnrollmentCreated / EnrollmentCancelled" --> catalog
    enrollment -- "U → D: PaymentRequested / EnrollmentCompleted" --> payment
    payment -- "U → D: PaymentSucceeded / PaymentFailed" --> enrollment

    common -.- identity
    common -.- catalog
    common -.- enrollment
    common -.- payment
```

| Relationship | Upstream | Downstream | How | Notes |
|--------------|----------|------------|-----|-------|
| Identity → all | identity | catalog, enrollment, payment | JWT claims (`sub`, `roles`) | conformist: the others take the token as it is and never call identity |
| Catalog → Enrollment | catalog | enrollment | REST `GET /api/v1/courses/{id}`; `course-events` | customer/supplier: enrollment needs course status and price; catalog answers seat requests |
| Enrollment → Catalog | enrollment | catalog | `enrollment-events` | catalog reserves or releases a seat per enrollment |
| Enrollment → Payment | enrollment | payment | `enrollment-events` | payment charges and issues certificates; enrollment decides when |
| Payment → Enrollment | payment | enrollment | `payment-events` | the payment result moves the saga on |
| Shared kernel | `common` | all services | Maven module | event records, topic names, ProblemDetail errors, JWT validation, correlation id filter, Kafka retry + DLT |

- **identity**: users, login, roles, JWT. Other services only validate the token.
- **catalog (course-service)**: courses, lessons, seats; the only place that knows how many seats are left.
- **enrollment**: the `Enrollment` aggregate and the enrollment saga.
- **payment**: simulated payments and certificates for completed courses. The saga works without it when
  `PAYMENT_STEP_ENABLED=false`.

## Topics and events

Every message key is `enrollmentId`. All events of one enrollment go to the same partition,
so consumers see them in the order they were published.
Event classes are Java records in `kz.onlinecourses.common.events`; topic names are in `Topics`.
Topics have 3 partitions and 1 replica.

| Topic | Event | Producer | Consumer | What the consumer does |
|-------|-------|----------|----------|------------------------|
| `enrollment-events` | `EnrollmentCreated` | enrollment | course | reserves a seat, answers `SeatReserved` or `SeatRejected` |
| `enrollment-events` | `PaymentRequested` | enrollment | payment | charges the student (simulated), answers `PaymentSucceeded` or `PaymentFailed` |
| `enrollment-events` | `EnrollmentCancelled` | enrollment | course | releases the seat (compensation) |
| `enrollment-events` | `EnrollmentCompleted` | enrollment | payment | issues a certificate |
| `course-events` | `SeatReserved` | course | enrollment | `PENDING` → `AWAITING_PAYMENT` + `PaymentRequested`, or → `ACTIVE` without the payment step |
| `course-events` | `SeatRejected` | course | enrollment | `PENDING` → `CANCELLED` |
| `payment-events` | `PaymentSucceeded` | payment | enrollment | `AWAITING_PAYMENT` → `ACTIVE` |
| `payment-events` | `PaymentFailed` | payment | enrollment | `AWAITING_PAYMENT` → `CANCELLED`, publishes `EnrollmentCancelled` |

Events are sent only after the database transaction commits. Consumers ignore event types they do not handle
(course-service ignores `PaymentRequested` and `EnrollmentCompleted`, payment-service ignores `EnrollmentCreated`
and `EnrollmentCancelled`).

**Dead-letter topics.** A listener that fails is retried 3 more times, 1 second apart.
After that the record is sent to `<topic>.DLT` (for example `course-events.DLT`) and the consumer moves on.
A message that cannot be deserialized goes to `.DLT` at once.
Configured once in `common` (`KafkaErrorHandlingAutoConfiguration`) for every service with spring-kafka.

The success path, the failure path with compensation, a full course, the circuit breaker and the DLT are drawn as
sequence diagrams in [flow.md](flow.md).

## Synchronous call enrollment → course

Before creating an enrollment, enrollment-service calls `GET /api/v1/courses/{id}` on course-service
to check that the course exists and is published and to read its price.
`RestClient` with connect timeout 2 s and read timeout 3 s, wrapped in the Resilience4j circuit breaker
`courseService`: if course-service is slow or down, the client gets 503 `Course catalog unavailable`, and once the
circuit is open the request fails fast instead of waiting for timeouts. No enrollment is created in that case.
Seat reservation itself is not done by this call: it goes through Kafka (`EnrollmentCreated`).

## Roles

| Role | Can do |
|------|--------|
| `STUDENT` | browse published courses; enroll; see, cancel and complete own enrollments; see own payments and certificates |
| `TEACHER` | browse courses; create courses; edit, publish and add or remove lessons of own courses; see own drafts |
| `ADMIN` | everything above for any course or enrollment; list and search users, enrollments and payments; change roles and block users |

Ownership rules: a student sees and cancels only their own enrollments and sees only their own payments and
certificates; a teacher changes only their own courses. Roles are checked with `@PreAuthorize`, ownership in the
application layer (`CurrentUser.isOwnerOrAdmin`).

## Glossary

| Term | Meaning |
|------|---------|
| Course | an offer in the catalog with a price, a capacity and lessons; statuses `DRAFT`, `PUBLISHED`, `ARCHIVED`; only `PUBLISHED` accepts enrollments |
| Seat | one place in a course with limited capacity; `reservedSeats` counts the taken ones |
| Seat reservation | course-service's record of the seat for one enrollment: `RESERVED`, `RELEASED`, `REJECTED` (reason `COURSE_FULL` or `NOT_PUBLISHED`) |
| Enrollment | a student's registration for one course; statuses `PENDING`, `AWAITING_PAYMENT`, `ACTIVE`, `CANCELLED`, `COMPLETED`; open = the first three, at most one open per student and course |
| Payment | a simulated charge for one enrollment; statuses `PENDING`, `SUCCEEDED`, `FAILED`; method `DECLINED_CARD` always fails |
| Payment step | the optional saga step that charges the student, switched by `PAYMENT_STEP_ENABLED` |
| Certificate | proof that a student completed a course, issued by payment-service on `EnrollmentCompleted` |
| Saga | a business process spread across services, driven by events, without a distributed transaction |
| Saga coordinator | enrollment-service: keeps the saga state (the enrollment status) and decides the next step |
| Compensation | an action that undoes an earlier step when a later one fails (releasing a seat) |
| DLT | dead-letter topic: where a message goes after all retries failed, for manual inspection |
| Circuit breaker | stops calling a failing service for a while and fails fast instead |
| Message key | value Kafka uses to pick the partition; here always `enrollmentId` |
| Correlation id | `X-Correlation-Id`: set by the gateway, logged by every service, follows one request through the logs |

## Architecture decision records

- [ADR 0001: JWT signed with HS256 and one shared key](adr/0001-jwt-hs256-shared-key.md)
- [ADR 0002: Integration tests with Testcontainers against real PostgreSQL and Kafka](adr/0002-testcontainers-for-integration-tests.md)
- [ADR 0003: Spring Cloud Gateway as the single entry point](adr/0003-spring-cloud-gateway-single-entry-point.md)
- [ADR 0004: Enrollment saga over Kafka, coordinated by enrollment-service](adr/0004-enrollment-saga-over-kafka.md)
