# Architecture

Online Courses: four Spring Boot microservices behind Spring Cloud Gateway.
Each service owns its own PostgreSQL database; services talk to each other through Kafka,
plus one synchronous REST call (enrollment → course). Everything starts with `docker compose up`.

## Context map

```mermaid
flowchart LR
    client([Client]) --> gw[gateway :8080]

    gw --> identity[identity-service]
    gw --> course[course-service :8082]
    gw --> enrollment[enrollment-service :8083]
    gw --> payment[payment-service :8084]

    enrollment -- "REST GET /api/v1/courses/{id}<br/>circuit breaker" --> course

    enrollment -- enrollment-events --> kafka[(Kafka)]
    course -- course-events --> kafka
    payment -- payment-events --> kafka
    kafka -- course-events, payment-events --> enrollment
    kafka -- enrollment-events --> course
    kafka -- enrollment-events --> payment
```

- **identity**: users, login, JWT. Other services only validate the token.
- **course**: course catalog and seats (upstream for enrollment).
- **enrollment**: the `Enrollment` aggregate and the enrollment saga (orchestrates seat and payment).
- **payment**: simulated payments. Optional: the core saga works without it.

## Topics and events

Every message key is `enrollmentId`. All events of one enrollment go to the same partition,
so consumers see them in the order they were published.
Event classes are Java records in `kz.onlinecourses.common.events`; topic names are in `Topics`.

| Topic | Event | Producer | Consumer | What the consumer does |
|-------|-------|----------|----------|------------------------|
| `enrollment-events` | `EnrollmentCreated` | enrollment | course | reserves a seat |
| `enrollment-events` | `PaymentRequested` | enrollment | payment | charges the student (simulated) |
| `enrollment-events` | `EnrollmentCancelled` | enrollment | course | releases the seat (compensation) |
| `enrollment-events` | `EnrollmentCompleted` | enrollment | — (payment, optional) | informational: the student finished the course |
| `course-events` | `SeatReserved` | course | enrollment | moves to `AWAITING_PAYMENT` (or `ACTIVE` without payment) |
| `course-events` | `SeatRejected` | course | enrollment | moves to `CANCELLED` |
| `payment-events` | `PaymentSucceeded` | payment | enrollment | moves to `ACTIVE` |
| `payment-events` | `PaymentFailed` | payment | enrollment | moves to `CANCELLED`, publishes `EnrollmentCancelled` |

**Dead-letter topics.** A listener that fails is retried 3 more times, 1 second apart.
After that the record is sent to `<topic>.DLT` (for example `course-events.DLT`) and the consumer moves on.
Configured once in `common` (`KafkaErrorHandlingAutoConfiguration`) for every service with spring-kafka.

### Saga (happy path and compensation)

```mermaid
sequenceDiagram
    participant E as enrollment
    participant C as course
    participant P as payment
    E->>C: EnrollmentCreated (PENDING)
    alt seat available
        C-->>E: SeatReserved
        E->>P: PaymentRequested (AWAITING_PAYMENT)
        alt payment ok
            P-->>E: PaymentSucceeded (ACTIVE)
        else payment declined
            P-->>E: PaymentFailed (CANCELLED)
            E->>C: EnrollmentCancelled → seat released
        end
    else course full / not published
        C-->>E: SeatRejected (CANCELLED)
    end
```

## Synchronous call enrollment → course

Before creating an enrollment, enrollment-service calls `GET /api/v1/courses/{id}` on course-service
to check that the course exists and is published and to read its price.
The call is wrapped in a Resilience4j circuit breaker: if course-service is slow or down,
the breaker opens and the request fails fast instead of waiting for timeouts.
Seat reservation itself is not done by this call: it goes through Kafka (`EnrollmentCreated`).

## Roles

| Role | Can do |
|------|--------|
| `STUDENT` | browse courses, enroll, cancel own enrollment, pay |
| `TEACHER` | create and publish own courses, see enrollments of own courses |
| `ADMIN` | everything |

## Glossary

| Term | Meaning |
|------|---------|
| Enrollment | a student's registration for one course; statuses `PENDING`, `AWAITING_PAYMENT`, `ACTIVE`, `CANCELLED`, `COMPLETED` |
| Seat | one place in a course with limited capacity |
| Saga | a business process spread across services, driven by events, without a distributed transaction |
| Compensation | an action that undoes an earlier step when a later one fails (releasing a seat) |
| DLT | dead-letter topic: where a message goes after all retries failed, for manual inspection |
| Circuit breaker | stops calling a failing service for a while and fails fast instead |
| Message key | value Kafka uses to pick the partition; here always `enrollmentId` |
