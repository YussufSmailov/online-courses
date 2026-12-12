# Online Courses

A platform for online courses: students find a course, enroll in it and pay; teachers publish courses; admins manage
users. Built as four Spring Boot microservices behind one API gateway:

| Service | Port (inside Compose) | Database | What it does |
|---------|----------------------|----------|--------------|
| `gateway` | 8080 (published) | — | single entry point: routing, JWT check, CORS, correlation id, aggregated Swagger UI |
| `identity-service` | 8081 | `identity_db` | users, registration, login, JWT, roles |
| `course-service` | 8082 | `course_db` | course catalog, lessons, seats |
| `enrollment-service` | 8083 | `enrollment_db` | enrollments and the enrollment saga |
| `payment-service` | 8084 | `payment_db` | simulated payments, certificates |

Each service has its own PostgreSQL database. Services exchange events through Kafka (`enrollment-events`,
`course-events`, `payment-events`, each with a `.DLT` dead-letter topic); the only synchronous call is
enrollment → course. Prometheus collects metrics from every service; Grafana shows them on one dashboard.
enrollment-service coordinates the saga: it keeps the saga state and decides the next step, but talks to other
services only through Kafka events (no direct calls), except the synchronous course lookup.

Component diagram, context map, events and glossary: [docs/architecture.md](docs/architecture.md).

## Team

| Member | Role | Service | Shared area |
|--------|------|---------|-------------|
| Yussuf | Integration lead | `enrollment-service` | Kafka topics and event contracts, the enrollment saga and its compensation, dead-letter topics, circuit breaker on the enrollment → course call |
| Zhanibek | Platform lead | `course-service` | Maven parent and `common` (error format), API gateway (routing, CORS, correlation id, aggregated Swagger), Dockerfiles, Docker Compose |
| Edige | Security lead | `identity-service` | JWT issuing and validation, gateway auth filter, roles and ownership rules in all services |
| Akezhan | Quality lead | `payment-service` | Testcontainers example setup, Actuator health groups, Prometheus, log format |

Details and team rules: [TEAM.md](TEAM.md).

## Requirements

- To run: **Docker Desktop** (Docker Compose v2) and nothing else.
- To develop and run the tests: **Java 21** and **Maven** (integration tests also need Docker running).

## Run from a fresh clone

```bash
cp .env.example .env
docker compose up --build
```

The first build downloads dependencies and takes a few minutes. Check that everything is up:

```bash
docker compose ps
```

All containers (`postgres`, `kafka`, `identity-service`, `course-service`, `enrollment-service`, `payment-service`,
`gateway`, `prometheus`, `grafana`) must show `healthy`. The gateway waits until identity-service, course-service and enrollment-service are healthy.

**Port already in use.** PostgreSQL is published on host port `15432` (`POSTGRES_HOST_PORT` in `.env`), so a local
PostgreSQL on 5432 does not get in the way. If 15432 is also taken, set another free port in `.env` and run
`docker compose up` again. The other host ports are 8080 (gateway), 9090 (Prometheus), 3001 (Grafana) and 29092 (Kafka).

Stop: `docker compose down`. Start again from empty databases (seed data restored): `docker compose down -v`.

## URLs

| What | URL |
|------|-----|
| API gateway (every API call) | http://localhost:8080 |
| Swagger UI (all four services, pick one at the top right) | http://localhost:8080/swagger-ui.html |
| Prometheus | http://localhost:9090 (Status → Targets: 5/5 UP) |
| Grafana | http://localhost:3001: dashboard **Online Courses** opens without login; admin login `admin` with `GRAFANA_ADMIN_PASSWORD` from `.env` |

The four services are **not published** to the host: every request goes through the gateway on port 8080, which
checks the JWT and routes by path (`/api/v1/auth/**` and `/api/v1/users/**` → identity, `/api/v1/courses/**` → course,
`/api/v1/enrollments/**` → enrollment, `/api/v1/payments/**` and `/api/v1/certificates/**` → payment).

## Demo users

Created by `identity-service/src/main/resources/db/migration/V2__seed.sql`. Demo values only.

| Email | Password | Role |
|-------|----------|------|
| `student@onlinecourses.kz` | `Student123!` | STUDENT |
| `teacher@onlinecourses.kz` | `Teacher123!` | TEACHER |
| `admin@onlinecourses.kz` | `Admin123!` | ADMIN |

Log in with `POST http://localhost:8080/api/v1/auth/login` and `{"email": "...", "password": "..."}`; send the
`accessToken` as `Authorization: Bearer <token>`.

Seed courses: 1 Java Fundamentals (30 seats), 2 Spring Boot Workshop (**1 seat**, for the "course full" demo),
3 SQL for Analysts (20 seats), 4 Kafka in Practice (`DRAFT`).

## Payment step: `PAYMENT_STEP_ENABLED`

Set in `.env` (default `false`), read by enrollment-service.

| Value | After course-service reserves a seat |
|-------|--------------------------------------|
| `false` | the enrollment becomes `ACTIVE` at once; no payment is made |
| `true` | the enrollment becomes `AWAITING_PAYMENT`, payment-service charges the student; `ACTIVE` on success, `CANCELLED` + seat released on failure |

**The payment failure demo needs `true`.** Change the value in `.env` and recreate the service:
`docker compose up -d enrollment-service`. The log shows `Enrollment flow: payment step ON -> PaymentStepHandler`.

To make a payment fail, enroll with the test payment method **`DECLINED_CARD`**:
`{"courseId": 3, "paymentMethod": "DECLINED_CARD"}`. Any other method (for example `CARD`) succeeds
up to 500000 KZT.

## Demo scenario

The seven steps of the defence demo. All requests go through the gateway and are ready in the
[Postman collection](#postman); sequence diagrams of each path are in [docs/flow.md](docs/flow.md).
Set `PAYMENT_STEP_ENABLED=true` in `.env` before `docker compose up` to show step 4.

1. **Start.** `cp .env.example .env && docker compose up --build`, then `docker compose ps`: all `healthy`.
2. **Security.** Register a user, log in, call a protected endpoint (`GET /api/v1/auth/me`); 401 without a token,
   403 with the wrong role (a student calling `GET /api/v1/enrollments`, which is for ADMIN). Postman folder 1.
3. **Success path.** Enroll in course 3 → `201 PENDING`; a moment later the enrollment is `ACTIVE`, course 3 has one
   more reserved seat, the payment is `SUCCEEDED` (with the payment step on). Postman folder 2.
4. **Failure path and compensation.** Enroll with `DECLINED_CARD` → `CANCELLED` with reason `Payment failed`,
   payment `FAILED` (history `PENDING -> FAILED`), the seat of course 3 is released. Postman folder 3.
   Full course: two students enroll in course 2, the second one is `CANCELLED` with `Seat rejected`. Postman folder 4.
5. **Business metric in Prometheus or Grafana.** http://localhost:9090, query `enrollments_requested_total`,
   `enrollments_cancelled_total` or `payments_failed_total`. Postman folder 6. Or Grafana http://localhost:3001:
   the **Business** row of the dashboard shows the same numbers, updated every 5 s.
6. **Circuit breaker.** `docker compose stop course-service`; `POST /api/v1/enrollments` → 503
   `Course catalog unavailable`, after 5 failures the circuit opens and 503 comes at once.
   `docker compose start course-service`, wait about 15 s, enroll again → 201. Postman folder 5 (run by hand).
   On the Grafana dashboard (row **Resilience**) the circuit breaker panel turns from `closed` (green) to `open` (red),
   then `half_open` (yellow); it is `closed` again after 3 successful trial calls.
7. **Malformed event → dead-letter topic.** Send a message that is not JSON to `course-events`:

   ```bash
   printf '777|this is not json\n' | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
     --bootstrap-server localhost:9092 --topic course-events --property parse.key=true --property key.separator='|'
   ```

   Read it from `course-events.DLT`:

   ```bash
   docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
     --topic course-events.DLT --from-beginning --property print.key=true --property print.headers=true
   ```

   The record has the original text and the headers `kafka_dlt-original-topic=course-events` and
   `kafka_dlt-exception-message`; enrollment-service keeps processing other messages. Stop with Ctrl+C.

Follow one request through all logs: `docker compose logs | grep <X-Correlation-Id>`.

## Postman

1. Import `http/online-courses.postman_collection.json` and `http/online-courses.postman_environment.json`.
2. Select the environment **Online Courses — local** (top right).
3. Start from clean data (`docker compose down -v && docker compose up -d`) and **Run collection**.
   Folder 3 needs `PAYMENT_STEP_ENABLED=true`. Run folder **5. Circuit breaker** by hand, request by request,
   while stopping and starting course-service.

Requests for each service in the IntelliJ HTTP client format: `http/*.http`.

## Tests

```bash
mvn verify
```

Runs unit tests, `@WebMvcTest` slice tests and Testcontainers integration tests (real PostgreSQL and Kafka) for every
module. Integration tests need Docker running; without Docker they are skipped. One module:
`mvn -pl enrollment-service -am verify`. CI runs the same command for every pull request and
push to `main` (`.github/workflows/ci.yml`).

## Repository layout

```
.
├── pom.xml                   parent POM: Java 21, Spring Boot, Spring Cloud and library versions, modules
├── common/                   shared kernel: event records and topics, ProblemDetail errors, JWT validation, correlation id, Kafka retry + DLT
├── gateway/                  Spring Cloud Gateway: routes, JWT check, CORS, aggregated Swagger UI
├── identity-service/         users, registration, login, JWT issuing
├── course-service/           course catalog, lessons, seat reservations
├── enrollment-service/       enrollments and the saga coordinator
├── payment-service/          simulated payments and certificates
├── infra/
│   ├── grafana/              Grafana datasource and dashboard provisioning, dashboard JSON
│   ├── postgres/             init script: one database and user per service
│   └── prometheus/           prometheus.yml (scrape config) and observability notes
├── docs/
│   ├── architecture.md       component diagram, context map, events, roles, glossary
│   ├── flow.md               sequence diagrams of the success and failure paths
│   ├── adr/                  architecture decision records
│   └── services/             one page per service: endpoints, rules, configuration
├── http/                     Postman collection and environment, IntelliJ .http requests
├── .github/workflows/        CI: mvn verify on every pull request and push to main
├── docker-compose.yml        the whole system: PostgreSQL, Kafka, 4 services, gateway, Prometheus, Grafana
├── .env.example              environment variables to copy into .env
├── TEAM.md                   members, roles, owned service and area
└── README.md                 this file
```

## Documentation

- [docs/architecture.md](docs/architecture.md): component diagram, context map, topics and events, roles, glossary
- [docs/flow.md](docs/flow.md): enrollment statuses and sequence diagrams (success, payment failure, course full,
  circuit breaker, dead-letter topic)
- Architecture decision records:
  - [ADR 0001: JWT signed with HS256 and one shared key](docs/adr/0001-jwt-hs256-shared-key.md)
  - [ADR 0002: Integration tests with Testcontainers against real PostgreSQL and Kafka](docs/adr/0002-testcontainers-for-integration-tests.md)
  - [ADR 0003: Spring Cloud Gateway as the single entry point](docs/adr/0003-spring-cloud-gateway-single-entry-point.md)
  - [ADR 0004: Enrollment saga over Kafka, coordinated by enrollment-service](docs/adr/0004-enrollment-saga-over-kafka.md)
- Services: [identity-service](docs/services/identity-service.md), [course-service](docs/services/course-service.md),
  [enrollment-service](docs/services/enrollment-service.md), [payment-service](docs/services/payment-service.md)
- [infra/prometheus/README.md](infra/prometheus/README.md): metrics, Grafana dashboard, health groups, log format
