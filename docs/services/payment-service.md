# payment-service

Owner: Akezhan (Quality lead). Port `8084`, database `payment_db`, package `kz.onlinecourses.payment`.

Simulated payments (the optional payment step of the enrollment saga) and certificates for completed courses.
Nothing depends on this service: with `PAYMENT_STEP_ENABLED=false` the saga never calls it, and if it is down
the rest of the system still starts (it is not in the gateway's `depends_on`).

## Endpoints

All paths are under `/api/v1`. Every request needs `Authorization: Bearer <JWT>` except the certificate check.
Errors are `application/problem+json` (ProblemDetail from `common`).

| Method | Path | Who may call | Success | Errors |
|--------|------|--------------|---------|--------|
| GET | `/payments/{id}` | the student who paid or ADMIN | 200 | 401, 403, 404 |
| GET | `/payments/{id}/history` | the student who paid or ADMIN | 200 list of status changes, oldest first (`PENDING` → `SUCCEEDED` / `FAILED`, with reason) | 401, 403, 404 |
| GET | `/payments/enrollment/{enrollmentId}` | the student who paid or ADMIN | 200 the payment of that enrollment | 401, 403, 404 no payment |
| GET | `/payments/my?page=&size=` | STUDENT | 200 page of the caller's payments, newest first | 400, 401, 403 |
| GET | `/payments?status=&page=&size=` | ADMIN | 200 page, `status` = `SUCCEEDED` / `FAILED`, optional | 400, 401, 403 |
| GET | `/certificates/my?page=&size=` | STUDENT | 200 page of the caller's certificates | 400, 401, 403 |
| GET | `/certificates/{id}` | owner or ADMIN | 200 | 401, 403, 404 |
| GET | `/certificates/verify/{number}` | **anyone, no token** | 200 `{number, courseId, issuedAt, valid: true}` | 400 malformed number, 404 |

Rules:

- **No endpoint creates a payment.** Only the saga does, through Kafka (`PaymentRequested`), so a client can
  neither pay for an enrollment that does not exist nor choose the amount: the amount is the course price that
  enrollment-service copied when the enrollment was created.
- "Owner or ADMIN" is checked in the service after loading (`CurrentUser.isOwnerOrAdmin`), so an unknown id is
  404 before 403. Roles are `@PreAuthorize` on the controllers.
- The public check shows no student id and no enrollment id: anyone can call it.
- Lists: one `SELECT` + one `COUNT` (no associations, so no N+1), `size` 1..100.

## Data model

`Payment` 1 → * `PaymentStatusHistory` (`@OneToMany(mappedBy, cascade = ALL, orphanRemoval)` / `@ManyToOne(LAZY)`).
A payment is created `PENDING` and moved once to `SUCCEEDED` (`succeed()`) or `FAILED` (`fail(reason)`); every change
adds a history row inside the domain method, any other transition is refused (409). History is read with
`@EntityGraph` (one SELECT with a JOIN, no N+1). Migration `V3__payment_status_history.sql` adds the table and the
history of the seed payments.

## Payment simulation

`PaymentSimulator` stands in for a real provider and is deterministic, so a demo can choose the outcome:

| Input (`PaymentRequested`) | Result |
|---|---|
| `paymentMethod` = `DECLINED_CARD` (any case) | `FAILED`, reason `Card declined` |
| `amount` above `payment.simulation.max-amount` (default 500000, env `PAYMENT_MAX_AMOUNT`) | `FAILED`, reason `Amount ... exceeds the limit of ...` |
| anything else, a free course (0) included | `SUCCEEDED` |

Empty `paymentMethod` is stored as `CARD`; methods are stored upper-case. The currency is `KZT`
(the event carries only the amount; course prices are in tenge).

## Kafka

| Topic | Event | Direction | What happens |
|-------|-------|-----------|--------------|
| `enrollment-events` | `PaymentRequested` | in | simulate the charge, store `payments` row, answer on `payment-events` |
| `enrollment-events` | `EnrollmentCompleted` | in | issue certificate `OC-<year>-<enrollmentId 6 digits>` |
| `enrollment-events` | `EnrollmentCreated`, `EnrollmentCancelled` | in | ignored (for course-service) |
| `payment-events` | `PaymentSucceeded` / `PaymentFailed` | out | key = enrollment id; sent **after commit** |

- Consumer group `payment-service`. JSON values with a `__TypeId__` header, trusted package `kz.onlinecourses.common.events`.
- **Idempotent, because Kafka delivers at least once.** One payment per enrollment (unique `uk_payments_enrollment_id`).
  A repeated `PaymentRequested` charges nothing and sends the stored result again (the first answer may have been lost;
  enrollment-service ignores an answer for an enrollment that is no longer `AWAITING_PAYMENT`). Two copies at the same
  moment: the second INSERT fails on the unique key, the retry finds the stored payment. Certificates: same idea with
  `uk_certificates_enrollment_id`.
- A broken `PaymentRequested` (no amount / student) throws: 3 retries, then `enrollment-events.DLT`
  (common `KafkaErrorHandlingAutoConfiguration`).
- Declares the topics it uses (`enrollment-events`, `payment-events` and their `.DLT`; 3 partitions, 1 replica,
  the same settings as enrollment-service).

## Observability

General guide for all services: [infra/prometheus/README.md](../../infra/prometheus/README.md).

| Endpoint | Checks |
|---|---|
| `/actuator/health/liveness` | `livenessState`, `ping`: never the database or Kafka, so their outage never restarts the service |
| `/actuator/health/readiness` | `readinessState`, `db`, `kafka` (`KafkaHealthIndicator`: `describeCluster`, timeout 3 s) |
| `/actuator/prometheus` | `payments_succeeded_total`, `payments_failed_total`, `payments_amount_KZT_sum/_count/_max`, `certificates_issued_total`, `http_server_requests_seconds_bucket`; every series has `application="payment-service"` |

Logs: `%5p [correlationId]`; every payment is one INFO line, e.g.
`Payment 5 for enrollment 7: FAILED 25000.00 KZT by DECLINED_CARD (Card declined)`.

## Configuration

| Variable | Used for |
|----------|----------|
| `PAYMENT_DB_PASSWORD` | PostgreSQL `payment_db` |
| `JWT_SECRET` | token validation (same value as identity-service) |
| `PAYMENT_MAX_AMOUNT` | simulation limit, default `500000` |

Profiles: `dev` (IDE, `localhost`), `docker` (Compose), `test` (Testcontainers).

## Demo data (`V2__seed.sql`, matches the enrollment-service seed)

| Enrollment | Payment | Certificate |
|---|---|---|
| 2 (course 1, `ACTIVE`) | `SUCCEEDED` 25000 KZT, `KASPI` | — |
| 3 (course 3, `COMPLETED`) | `SUCCEEDED` 18000 KZT, `CARD` | `OC-2026-000003` |

Ready-made requests: [`http/payment.http`](../../http/payment.http).

## Tests

```bash
mvn -pl payment-service -am verify
```

- Unit: `PaymentTest`, `PaymentSimulatorTest`, `CertificateTest`, `PaymentServiceTest` (new / declined / repeated /
  broken request, 403, 404), `CertificateServiceTest`, `EnrollmentEventsListenerTest`, `KafkaHealthIndicatorTest`.
- `@WebMvcTest`: `PaymentControllerTest`, `CertificateControllerTest` (200, 400, 401, 403, 404, public verify).
- Testcontainers (skipped without Docker, run in CI), setup in `src/test/.../support`
  (see [ADR 0002](../adr/0002-testcontainers-for-integration-tests.md)):
  - `PaymentRepositoryTest` (`@DataJpaTest`, PostgreSQL only): migrations, seed, unique keys.
  - `PaymentSagaIntegrationTest` (PostgreSQL + Kafka): `PaymentRequested` → `PaymentSucceeded` / `PaymentFailed`
    with key = enrollment id, a repeated request charges once, `EnrollmentCompleted` → certificate.
  - `ObservabilityIntegrationTest`: readiness has `db` and `kafka` UP, liveness has neither, Prometheus metrics
    with the `application` tag.
- Run the service without Compose: `TestPaymentServiceApplication` (`mvn -pl payment-service spring-boot:test-run`
  after one `mvn install -DskipTests`).

## Demo script

Kafka commands run inside the broker container: `docker compose exec kafka /opt/kafka/bin/<tool>.sh --bootstrap-server localhost:9092 ...`

1. **Saga with payment.** `PAYMENT_STEP_ENABLED=true` in `.env`, `docker compose up -d`. Watch the answers:
   `kafka-console-consumer.sh --topic payment-events --property print.key=true --property print.headers=true`.
   Enroll in course 2 with `"paymentMethod": "CARD"` → after `SeatReserved` the enrollment gets `ACTIVE`;
   `GET /payments/enrollment/{id}` shows `SUCCEEDED`.
2. **Declined payment → compensation.** Enroll with `"paymentMethod": "DECLINED_CARD"` → `PaymentFailed`, the enrollment
   is `CANCELLED` and enrollment-service sends `EnrollmentCancelled` (course-service releases the seat).
3. **Idempotency.** Send the same `PaymentRequested` twice by hand (same enrollment id):

   ```bash
   printf '__TypeId__:kz.onlinecourses.common.events.PaymentRequested\t900|{"eventId":"00000000-0000-0000-0000-000000000009","occurredAt":"2026-12-11T10:00:00Z","enrollmentId":900,"studentId":1,"amount":25000,"paymentMethod":"CARD"}\n' \
    | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 \
      --topic enrollment-events --property parse.headers=true --property parse.key=true --property key.separator='|'
   ```

   Run it twice: the log says `Repeated PaymentRequested for enrollment 900 ... sending the result again`,
   `payments_succeeded_total` grows by 1 only.
4. **Certificate.** Enrollment 3 is already `COMPLETED` in the seed: `GET /certificates/verify/OC-2026-000003`
   without a token → `valid: true`. Complete a fresh `ACTIVE` enrollment → a new certificate appears in `GET /certificates/my`.
5. **Health.** `docker compose exec payment-service curl -s localhost:8084/actuator/health/readiness`, then
   `docker compose stop kafka`: readiness → `DOWN` (`kafka`), liveness stays `UP`. `docker compose start kafka`.
6. **Prometheus.** http://localhost:9090 → Status → Targets: 5/5 UP; Graph: `payments_failed_total`.

## Known limits

- Results are sent after commit, not through a transactional outbox: a crash between commit and send loses the answer
  until the same `PaymentRequested` comes again (then the stored result is re-sent).
- No refunds: an enrollment cancelled after a successful payment keeps its payment.
- Simulation only; a real provider would need its own idempotency key (the enrollment id) and a webhook.
