# ADR 0004: Enrollment saga over Kafka, coordinated by enrollment-service

- Status: accepted
- Date: 2026-12-12
- Author: Yussuf (Integration lead)

## Context

One enrollment changes data in three services, each with its own database:

- enrollment-service creates the enrollment (`enrollment_db`);
- course-service takes one seat of the course (`course_db`);
- payment-service charges the student (`payment_db`), when the payment step is on.

There is no transaction that spans the three databases, so "all or nothing" cannot come from the database.
Any of the services can be stopped or restarted while an enrollment is in progress (the demo does this on purpose),
and a student must not end up with a taken seat and no enrollment, or an active enrollment that nobody paid for.

## Decision

**A saga over Kafka, coordinated by enrollment-service.** enrollment-service coordinates the saga: it keeps the
saga state and decides the next step, but talks to other services only through Kafka events (no direct calls),
except the synchronous course lookup. The saga state is the status of the `Enrollment` aggregate
(`PENDING`, `AWAITING_PAYMENT`, `ACTIVE`, `CANCELLED`, `COMPLETED`) with its history in `enrollment_status_history`.

- **Topics.** `enrollment-events` (enrollment → course, payment), `course-events` (course → enrollment),
  `payment-events` (payment → enrollment). Event classes are Java records in `kz.onlinecourses.common.events`,
  topic names in `Topics`.
- **Message key = `enrollmentId`.** All events of one enrollment land in one partition, so every consumer sees them
  in the order they were sent (for example `EnrollmentCreated` before `EnrollmentCancelled`).
- **Publish after commit.** Services raise an application event inside the transaction; `KafkaEventPublisher`
  sends it with `@TransactionalEventListener(phase = AFTER_COMMIT)` (enrollment-service and payment-service).
  A rolled-back change never produces an event. course-service sends its answer after `SeatReservationService`
  has committed.
- **Idempotent steps.** Kafka may deliver a message twice, so every step checks the current state first:
  - enrollment-service (`EnrollmentSagaService`) acts on seat events only in `PENDING` and on payment events only in
    `AWAITING_PAYMENT`; anything else is logged and skipped;
  - course-service keeps one row per enrollment in `seat_reservation` (`RESERVED`, `RELEASED`, `REJECTED`): a repeated
    `EnrollmentCreated` sends the stored answer again without taking a second seat, and a seat is released only from
    `RESERVED`;
  - payment-service has `UNIQUE (enrollment_id)` on `payments`: a repeated `PaymentRequested` does not charge twice,
    it sends the stored result again.
- **Compensation.** When the payment fails (`PaymentFailed`), enrollment-service cancels the enrollment and sends
  `EnrollmentCancelled`; course-service releases the seat. The same event is sent when a student or an admin cancels.
- **Errors.** `KafkaErrorHandlingAutoConfiguration` in `common` gives every service one `DefaultErrorHandler`:
  3 retries 1 s apart, then the record goes to `<topic>.DLT`. A message that cannot be deserialized
  (`ErrorHandlingDeserializer`) goes to `.DLT` at once.
- **Payment step switch.** `PAYMENT_STEP_ENABLED` (`enrollment.flow.payment-step-enabled`) selects exactly one
  `SeatReservedHandler` bean with `@ConditionalOnProperty`: `DirectActivationHandler` (`false`, default:
  `SeatReserved` → `ACTIVE`) or `PaymentStepHandler` (`true`: `SeatReserved` → `AWAITING_PAYMENT` + `PaymentRequested`).
- **One synchronous call.** `POST /api/v1/enrollments` calls `GET /api/v1/courses/{id}` on course-service to check that
  the course exists and is published and to read its price. `RestClient` with connect timeout 2 s and read timeout 3 s,
  wrapped in the Resilience4j circuit breaker `courseService`; on failure or an open circuit the client gets
  503 `Course catalog unavailable` and no enrollment is created.

## Alternatives considered

**Distributed transaction (2PC / XA).** One coordinator locks rows in all three databases until everyone votes "commit".
Locks are held across network calls, every participant must be up at the same moment, and Kafka does not take part
in an XA transaction with PostgreSQL in this setup. Rejected.

**A chain of synchronous REST calls** (enrollment → course → payment). Simple to read, but if one service is down the
whole enrollment fails, and the client waits for the slowest call. Undoing a step after a later failure would still
need compensation calls, which can fail too. Rejected for everything except the read-only course lookup.

**Pure choreography without a coordinator.** Each service reacts to the others' events and decides the next step
itself. No single place owns the process: the rules are spread over three services, and "what state is this
enrollment in?" has no single answer. Rejected: enrollment-service keeps the state and the decisions.

**Transactional outbox.** The event is written to an `outbox` table in the same transaction as the business change, and
a relay sends it to Kafka later, so an event is never lost. More reliable, but it needs a table, a relay and its
monitoring in every producing service. Postponed: the next step if the project continues.

## Consequences

- A stopped service does not break enrollment: events wait in Kafka and are processed when the service is back.
- The status history (`/api/v1/enrollments/{id}/history`) shows every step of the saga, with the reason of a
  cancellation; payments have their own history (`/api/v1/payments/{id}/history`).
- Eventual consistency: right after `POST /enrollments` the client sees `PENDING` and must read the enrollment again
  to see the result. The seat count and the payment appear a moment later.
- An event can be lost if a service crashes between the commit and the send (no outbox yet).
- The HTTP call to course-service runs inside the database transaction of `enroll`, so a database connection can be
  held for up to 3 s while course-service is slow.
- Consumers must stay idempotent; a new step must check the current status before it acts.
