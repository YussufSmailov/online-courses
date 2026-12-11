# Enrollment flow

How one enrollment moves through the services: the success path, the failure path with compensation, and what
happens when something breaks. enrollment-service coordinates the saga: it keeps the saga state and decides the next
step, but talks to other services only through Kafka events (no direct calls), except the synchronous course lookup.
Why it is built this way: [ADR 0004](adr/0004-enrollment-saga-over-kafka.md).

Every Kafka message key is `enrollmentId`, so all events of one enrollment are in one partition and are read in order.
Events are sent only after the database transaction has committed.

## Enrollment statuses

| From | To | Trigger |
|------|----|---------|
| — | `PENDING` | `POST /api/v1/enrollments` (course found and `PUBLISHED`) |
| `PENDING` | `AWAITING_PAYMENT` | `SeatReserved`, payment step on (`PAYMENT_STEP_ENABLED=true`) |
| `PENDING` | `ACTIVE` | `SeatReserved`, payment step off (default) |
| `PENDING` | `CANCELLED` | `SeatRejected` (course full or not published) |
| `AWAITING_PAYMENT` | `ACTIVE` | `PaymentSucceeded` |
| `AWAITING_PAYMENT` | `CANCELLED` | `PaymentFailed` (+ `EnrollmentCancelled` is sent) |
| `PENDING`, `AWAITING_PAYMENT`, `ACTIVE` | `CANCELLED` | `POST /api/v1/enrollments/{id}/cancel` (+ `EnrollmentCancelled`) |
| `ACTIVE` | `COMPLETED` | `POST /api/v1/enrollments/{id}/complete` (+ `EnrollmentCompleted`) |

`CANCELLED` and `COMPLETED` are final. Every change is written to the enrollment history
(`GET /api/v1/enrollments/{id}/history`). An event that arrives in an unexpected status is logged and ignored,
so a repeated delivery changes nothing.

## 1. Success path (`PAYMENT_STEP_ENABLED=true`)

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Gateway
    participant E as enrollment-service
    participant C as course-service
    participant K as Kafka
    participant P as payment-service

    Client->>Gateway: POST /api/v1/enrollments {courseId, paymentMethod} + JWT
    Gateway->>E: route (JWT checked, X-Correlation-Id added)
    E->>C: GET /api/v1/courses/{id} (timeouts 2 s / 3 s, circuit breaker courseService)
    C-->>E: 200 course: PUBLISHED, price
    E->>E: save Enrollment PENDING, commit
    E-->>Gateway: 201 Created, Location, status PENDING
    Gateway-->>Client: 201 PENDING
    E->>K: EnrollmentCreated (enrollment-events), after commit
    K->>C: EnrollmentCreated
    C->>C: reservedSeats + 1, seat_reservation RESERVED, commit
    C->>K: SeatReserved (course-events)
    K->>E: SeatReserved
    E->>E: PENDING -> AWAITING_PAYMENT, commit
    E->>K: PaymentRequested (enrollment-events): amount = course price, paymentMethod
    K->>P: PaymentRequested
    P->>P: Payment PENDING -> SUCCEEDED, commit
    P->>K: PaymentSucceeded (payment-events)
    K->>E: PaymentSucceeded
    E->>E: AWAITING_PAYMENT -> ACTIVE
    Client->>Gateway: GET /api/v1/enrollments/{id}
    Gateway->>E: route
    E-->>Client: 200 status ACTIVE
```

Topics: `enrollment-events` (`EnrollmentCreated`, `PaymentRequested`), `course-events` (`SeatReserved`),
`payment-events` (`PaymentSucceeded`), all with key `enrollmentId`. The client gets `201 PENDING` at once and sees
the result on the next read. In the end: the enrollment is `ACTIVE` with history
`PENDING -> AWAITING_PAYMENT -> ACTIVE`, the course has `reservedSeats` one higher, and the payment is `SUCCEEDED`
(`GET /api/v1/payments/enrollment/{enrollmentId}`).

With `PAYMENT_STEP_ENABLED=false` (default) steps 13-19 are replaced by one: `SeatReserved` moves the enrollment
straight to `ACTIVE`, and no payment is created.

## 2. Failure path: payment declined, compensation

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Gateway
    participant E as enrollment-service
    participant C as course-service
    participant K as Kafka
    participant P as payment-service

    Client->>Gateway: POST /api/v1/enrollments {courseId, "paymentMethod": "DECLINED_CARD"}
    Gateway->>E: route
    E->>C: GET /api/v1/courses/{id}
    C-->>E: 200 PUBLISHED
    E-->>Client: 201 PENDING
    E->>K: EnrollmentCreated
    K->>C: EnrollmentCreated
    C->>C: reservedSeats + 1, seat_reservation RESERVED
    C->>K: SeatReserved
    K->>E: SeatReserved
    E->>E: PENDING -> AWAITING_PAYMENT
    E->>K: PaymentRequested
    K->>P: PaymentRequested
    P->>P: Payment PENDING -> FAILED "Card declined"
    P->>K: PaymentFailed (payment-events)
    K->>E: PaymentFailed
    E->>E: AWAITING_PAYMENT -> CANCELLED "Payment failed: Card declined"
    E->>K: EnrollmentCancelled (enrollment-events): compensation
    K->>C: EnrollmentCancelled
    C->>C: reservedSeats - 1, seat_reservation RELEASED
```

payment-service declines every payment with method `DECLINED_CARD` (`payment.simulation.declined-methods`) and every
amount above `PAYMENT_MAX_AMOUNT` (default 500000 KZT). The compensation is `EnrollmentCancelled` on
`enrollment-events`, key `enrollmentId`; course-service releases the seat only if its reservation is `RESERVED`, so a
repeated event does not free a second seat. In the end: the enrollment is `CANCELLED` with history
`PENDING -> AWAITING_PAYMENT -> CANCELLED`, the payment is `FAILED` with history `PENDING -> FAILED`
(`GET /api/v1/payments/{id}/history`), and the course's `reservedSeats` is back where it started;
`enrollments_cancelled_total{reason="payment_failed"}` grows by 1.

## 3. No seats: `SeatRejected`

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Gateway
    participant E as enrollment-service
    participant C as course-service
    participant K as Kafka

    Client->>Gateway: POST /api/v1/enrollments {courseId: 2}
    Gateway->>E: route
    E->>C: GET /api/v1/courses/2
    C-->>E: 200 PUBLISHED
    E-->>Client: 201 PENDING
    E->>K: EnrollmentCreated
    K->>C: EnrollmentCreated
    C->>C: reservedSeats == capacity: seat_reservation REJECTED (COURSE_FULL)
    C->>K: SeatRejected (course-events), reason COURSE_FULL
    K->>E: SeatRejected
    E->>E: PENDING -> CANCELLED "Seat rejected: COURSE_FULL"
```

Course 2 of the seed data has one seat, so the second student who enrolls is rejected. `SeatRejected` goes on
`course-events` with key `enrollmentId` and reason `COURSE_FULL` or `NOT_PUBLISHED`.
No `EnrollmentCancelled` is sent: course-service took no seat (its reservation is `REJECTED`), so there is nothing to
undo. In the end: the enrollment is `CANCELLED`, `reservedSeats` is unchanged, no payment exists, and
`enrollments_cancelled_total{reason="seat_rejected"}` grows by 1.

## 4. course-service down: circuit breaker

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Gateway
    participant E as enrollment-service
    participant C as course-service

    Note over C: docker compose stop course-service
    Client->>Gateway: POST /api/v1/enrollments
    Gateway->>E: route
    E-xC: GET /api/v1/courses/{id}: connection fails or read timeout (3 s)
    E-->>Client: 503 "Course catalog unavailable", nothing saved
    Note over E: 5 of the last calls failed (50%): circuit courseService OPEN for 10 s
    Client->>Gateway: POST /api/v1/enrollments
    Gateway->>E: route
    E-->>Client: 503 at once, course-service is not called
    Note over C: docker compose start course-service
    Note over E: after 10 s HALF_OPEN: 3 trial calls
    Client->>Gateway: POST /api/v1/enrollments
    Gateway->>E: route
    E->>C: GET /api/v1/courses/{id}
    C-->>E: 200
    E-->>Client: 201 PENDING, circuit CLOSED
```

Only the synchronous REST call is involved; no event is sent because no enrollment is created. The circuit opens when
at least 50% of the last 10 calls failed (minimum 5), and a 404 from course-service is not counted as a failure.
In the end: no new enrollment, `resilience4j_circuitbreaker_state{name="courseService",state="open"}` is 1 while
the circuit is open. Calls through the gateway straight to the stopped service (`GET /api/v1/courses/{id}`) get 503
`Service unavailable` from the gateway.

## 5. Malformed message and processing errors: dead-letter topic

```mermaid
sequenceDiagram
    autonumber
    participant K as Kafka
    participant E as enrollment-service
    participant D as course-events.DLT

    Note over K: kafka-console-producer: key 777, value "this is not json"
    K->>E: record on course-events
    E->>E: ErrorHandlingDeserializer: DeserializationException
    E->>D: original bytes + kafka_dlt-* headers (no retries)
    Note over E: the listener goes on with the next record

    K->>E: SeatReserved for an enrollment that does not exist
    E->>E: NotFoundException
    E->>E: 3 retries, 1 s apart, all fail
    E->>D: the record + exception headers
```

Configured once in `common` (`KafkaErrorHandlingAutoConfiguration`) for every service that uses Kafka: the record goes
to `<topic>.DLT` (`enrollment-events.DLT`, `course-events.DLT`, `payment-events.DLT`) with the same key.
A message that cannot be read is moved at once, because retrying it would fail the same way; a message that fails
in the handler is retried 3 times first. The headers `kafka_dlt-original-topic`, `kafka_dlt-exception-fqcn` and
`kafka_dlt-exception-message` show where it came from and why it failed. Enrollment statuses, seats and payments do not
change. The commands for the demo are in the [README](../README.md#demo-scenario).
