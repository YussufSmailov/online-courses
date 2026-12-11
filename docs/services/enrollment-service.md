# enrollment-service

Owner: Yusuf (Integration lead). Port `8083`, database `enrollment_db`, package `kz.onlinecourses.enrollment`.

A student's enrollment in a course (the `Enrollment` aggregate with its status history) and the
enrollment saga that coordinates course-service (seats) and payment-service (payment) through Kafka.

## Endpoints

All paths are under `/api/v1`. Every request needs `Authorization: Bearer <JWT>` (401 without it).
Errors are `application/problem+json` (ProblemDetail from `common`).

| Method | Path | Who may call | Success | Errors |
|--------|------|--------------|---------|--------|
| POST | `/enrollments` body `{"courseId": 2, "paymentMethod": "CARD"}` | STUDENT | 201 + `Location: /api/v1/enrollments/{id}`, status `PENDING` | 400, 401, 403, 404 course not found, 409 open enrollment exists or course not published, 503 course-service unavailable |
| GET | `/enrollments/{id}` | student of the enrollment or ADMIN | 200 | 401, 403, 404 |
| GET | `/enrollments/my?page=&size=` | STUDENT | 200 page of the caller's enrollments, newest first | 401, 403 |
| GET | `/enrollments?status=&courseId=&page=&size=` | ADMIN | 200 page, every filter optional | 400, 401, 403 |
| POST | `/enrollments/{id}/cancel` body `{"reason": "..."}` (optional) | student of the enrollment or ADMIN | 204 | 401, 403, 404, 409 already closed |
| POST | `/enrollments/{id}/complete` | student of the enrollment or ADMIN | 200, status `COMPLETED` | 401, 403, 404, 409 not ACTIVE |
| GET | `/enrollments/{id}/history` | student of the enrollment or ADMIN | 200 list of `{status, changedAt, reason}`, oldest first | 401, 403, 404 |

Rules:

- The student id always comes from the token (`CurrentUser.id()`), the price from course-service. The client
  sends neither.
- **One open enrollment per student and course.** Open = `PENDING`, `AWAITING_PAYMENT`, `ACTIVE`.
  `EnrollmentService` checks it first (409 with a clear message); the partial unique index
  `uk_enrollments_open_student_course` in `V1__init.sql` catches two requests at the same moment (also 409).
  Cancelled and completed enrollments do not block a new one.
- Roles are `@PreAuthorize` on the controller. "Student of the enrollment or ADMIN" is checked in
  `EnrollmentService` after loading the enrollment, so an unknown id is 404 before 403.
- Lists never load the history: a page is one `SELECT` and one `COUNT`, no N+1. `size` is 1..100.
- `@Version` on `Enrollment`: two concurrent changes of one enrollment → the second gets 409.

## Statuses

```
PENDING --awaitPayment()--> AWAITING_PAYMENT --confirm()--> ACTIVE --complete()--> COMPLETED
PENDING --confirm()--> ACTIVE                               (flow without the payment step)
PENDING / AWAITING_PAYMENT / ACTIVE --cancel(reason)--> CANCELLED
```

Every transition is a method of `Enrollment` and writes a row to `enrollment_status_history`.
Any other transition is refused with 409 and changes nothing. `CANCELLED` and `COMPLETED` are final.

## Saga and Kafka events

Message key is always `enrollmentId` (as text), so all events of one enrollment are in one partition, in order.
Values are JSON with a `__TypeId__` header naming the record class from `kz.onlinecourses.common.events`
(the only trusted package on the consumer side).

| Topic | Event | Producer → consumer | Effect in enrollment-service |
|-------|-------|---------------------|------------------------------|
| `enrollment-events` | `EnrollmentCreated` | enrollment → course | sent after the new enrollment is committed |
| `course-events` | `SeatReserved` | course → enrollment | `PENDING` → next step (see payment step below) |
| `course-events` | `SeatRejected` | course → enrollment | `PENDING` → `CANCELLED` |
| `enrollment-events` | `PaymentRequested` | enrollment → payment | sent when the enrollment goes to `AWAITING_PAYMENT` |
| `payment-events` | `PaymentSucceeded` | payment → enrollment | `AWAITING_PAYMENT` → `ACTIVE` |
| `payment-events` | `PaymentFailed` | payment → enrollment | `AWAITING_PAYMENT` → `CANCELLED` + `EnrollmentCancelled` |
| `enrollment-events` | `EnrollmentCancelled` | enrollment → course | compensation: course releases the seat; also sent when a student or admin cancels |
| `enrollment-events` | `EnrollmentCompleted` | enrollment → (optional) | informational |

- Events are sent by `KafkaEventPublisher` with `@TransactionalEventListener(AFTER_COMMIT)`: nothing is sent
  for a rolled-back transaction.
- Listeners are idempotent: a step runs only if the enrollment is in the expected status
  (`PENDING` for seat events, `AWAITING_PAYMENT` for payment events); otherwise the event is logged and skipped.
- Errors: the common `DefaultErrorHandler` retries 3 times (1 s apart), then moves the message to
  `<topic>.DLT`. A message that cannot be deserialized goes to `.DLT` at once, as its original bytes.
- enrollment-service declares all six topics (`KafkaConfig`, 3 partitions, 1 replica).

### Payment step switch

`enrollment.flow.payment-step-enabled` (`PAYMENT_STEP_ENABLED` in `.env`), bound to `EnrollmentFlowProperties`.
Exactly one `SeatReservedHandler` exists, chosen with `@ConditionalOnProperty`:

| Value | Handler | After `SeatReserved` |
|-------|---------|----------------------|
| `false` or not set | `DirectActivationHandler` | `ACTIVE` |
| `true` | `PaymentStepHandler` | `AWAITING_PAYMENT` + `PaymentRequested` (amount = price, `paymentMethod` from the request) |

The active handler is written to the log at startup: `Enrollment flow: payment step ON -> PaymentStepHandler`.

## Call to course-service

`POST /enrollments` calls `GET /api/v1/courses/{id}` (`RestCourseCatalog`, address `COURSE_SERVICE_URL`).

- Timeouts: connect 2 s, read 3 s.
- `Authorization` and `X-Correlation-Id` of the incoming request are forwarded.
- 404 from course-service → 404 to the client (not counted as a failure). Course not `PUBLISHED` → 409.
- Circuit breaker `courseService` (Resilience4j): when at least 50% of the last 10 calls failed (minimum 5 calls),
  it opens for 10 s, then lets 3 trial calls through. Any failure or an open circuit →
  503 `"Course catalog unavailable"`, and no enrollment is created.

## Observability

- `X-Correlation-Id`: taken from the request (or generated), returned in the response, put into every log line
  (`logging.pattern.level: "%5p [%X{correlationId:-}]"`) and forwarded to course-service.
- `/actuator/prometheus`:
  - `enrollments_requested_total`
  - `enrollments_cancelled_total{reason="user|seat_rejected|payment_failed"}` (a fixed category, never the free text)
  - `resilience4j_circuitbreaker_state{name="courseService", ...}`
- `/actuator/health/readiness` includes `readinessState` and `db`.

## Configuration

| Variable | Used for |
|----------|----------|
| `ENROLLMENT_DB_PASSWORD` | PostgreSQL `enrollment_db` |
| `JWT_SECRET` | token validation (same value as identity-service) |
| `COURSE_SERVICE_URL` | course-service address, default `http://localhost:8082` |
| `PAYMENT_STEP_ENABLED` | payment step switch, default `false` |

Profiles: `dev` (IDE, `localhost`), `docker` (Compose), `test` (Testcontainers).

## Demo data (`V2__seed.sql`, student id 1 = `student@onlinecourses.kz`)

| id | Course | Status | Shows |
|----|--------|--------|-------|
| 1 | 1 Java Fundamentals | `CANCELLED` | a closed enrollment does not block a new one |
| 2 | 1 Java Fundamentals | `ACTIVE` | a new POST for course 1 → 409 |
| 3 | 3 SQL for Analysts | `COMPLETED` | full history PENDING → ACTIVE → COMPLETED |

Course 2 (one seat) is left free for the live saga demo. Ready-made requests: [`http/enrollment.http`](../../http/enrollment.http).

## Tests

```bash
mvn -pl enrollment-service -am verify
```

- Unit (JUnit 5 + Mockito): `EnrollmentTest`, `EnrollmentServiceTest`, `EnrollmentSagaServiceTest`, both
  `SeatReservedHandler`s, `SeatReservedHandlerSelectionTest`, Kafka listeners, `EnrollmentMetricsTest`.
- `EnrollmentControllerTest` (`@WebMvcTest`): 201, 400, 401, 403, 404, 409, 503.
- `RestCourseCatalogTest` (MockRestServiceServer) and `RestCourseCatalogCircuitBreakerTest` (real AOP proxy).
- Testcontainers (skipped without Docker, run in CI): `EnrollmentRepositoryTest` (migrations, partial unique
  index), `EnrollmentKafkaIntegrationTest` (PostgreSQL + Kafka: `EnrollmentCreated` is published,
  `SeatReserved` makes the enrollment `ACTIVE`).

## Demo script

Kafka commands run inside the broker container:
`docker compose exec kafka /opt/kafka/bin/<tool>.sh --bootstrap-server localhost:9092 ...`

1. **Event flow.** Watch `enrollment-events`
   (`kafka-console-consumer.sh --topic enrollment-events --from-beginning --property print.key=true --property print.headers=true`),
   then `POST /enrollments` for course 2 → `EnrollmentCreated` with key = enrollment id.
   Until course-service publishes `SeatReserved` itself, send it by hand:

   ```bash
   printf '__TypeId__:kz.onlinecourses.common.events.SeatReserved\t5|{"eventId":"00000000-0000-0000-0000-000000000001","occurredAt":"2026-12-11T10:00:00Z","enrollmentId":5,"courseId":2}\n' \
    | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 \
      --topic course-events --property parse.headers=true --property parse.key=true --property key.separator='|'
   ```

   `GET /enrollments/5` → `ACTIVE`; `/history` shows both steps. Sending it again is logged and ignored.
2. **course-service down.** `docker compose stop course-service`, repeat `POST /enrollments`: 503
   `Course catalog unavailable`; after 5 failures the log shows `Circuit breaker courseService is open` and 503 comes
   at once. `docker compose start course-service`: after 10 s the circuit tries again and `POST` returns 201.
3. **Broken message → DLT.**
   `printf '7|this is not json\n' | ... kafka-console-producer.sh --topic course-events --property parse.key=true --property key.separator='|'`,
   then read `course-events.DLT` with `--property print.headers=true`: the original text plus
   `kafka_dlt-exception-message`. The listener keeps working.
4. **Metrics.** `docker compose exec enrollment-service curl -s localhost:8083/actuator/prometheus | grep -E 'enrollments_|circuitbreaker_state'`.
5. **Payment step.** `PAYMENT_STEP_ENABLED=true` in `.env`, `docker compose up -d enrollment-service`. After `SeatReserved`
   the enrollment is `AWAITING_PAYMENT` and `PaymentRequested` appears; a `PaymentFailed` on `payment-events`
   cancels it, sends `EnrollmentCancelled` and adds 1 to `enrollments_cancelled_total{reason="payment_failed"}`.

## Known limits

- Events are sent after commit, not through a transactional outbox: if the service crashes between the commit and
  the send, the event is lost.
- The call to course-service runs inside the database transaction, so a connection is held for up to 3 s.
- course-service must release seats idempotently per enrollment: a student may cancel a `PENDING` enrollment whose
  seat was later rejected, and `EnrollmentCancelled` is still sent.
