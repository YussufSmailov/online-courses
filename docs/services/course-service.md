# course-service

Owner: Zhanibek (Platform lead). Port `8082`, database `course_db`, package `kz.onlinecourses.course`.

The course catalog: courses (the `Course` aggregate with its lessons and seats) and seat reservations
for enrollments, made through Kafka.

## Endpoints

All paths are under `/api/v1`. Clients call them through the gateway (`http://localhost:8080`).
Every request needs `Authorization: Bearer <JWT>` (401 without it, or with an expired or invalid token).
Errors are `application/problem+json` (ProblemDetail from `common`).

| Method | Path | Who may call | Success | Errors |
|--------|------|--------------|---------|--------|
| GET | `/courses?category=&maxPrice=&status=&page=&size=` | any authenticated user | 200 page of courses, sorted by id; without `status` only `PUBLISHED`; what each role sees: see below | 400 (`size` not 1..100, `page` < 0), 401 |
| GET | `/courses/{id}` | any authenticated user; a `DRAFT` only its TEACHER author or ADMIN | 200 course with lessons | 400, 401, 404 (also a draft the caller may not see) |
| POST | `/courses` | TEACHER | 201 + `Location: /api/v1/courses/{id}`, status `DRAFT` | 400, 401, 403 |
| PUT | `/courses/{id}` | author of the course or ADMIN | 200 | 400, 401, 403, 404 (also someone else's draft), 409 archived or capacity below reserved seats |
| POST | `/courses/{id}/publish` | author of the course or ADMIN | 200, status `PUBLISHED` | 401, 403, 404 (also someone else's draft), 409 no lessons, already published or archived |
| POST | `/courses/{id}/lessons` | author of the course or ADMIN | 201 + `Location: /api/v1/courses/{id}/lessons/{lessonId}` | 400, 401, 403, 404 (also someone else's draft), 409 archived |
| DELETE | `/courses/{id}/lessons/{lessonId}` | author of the course or ADMIN | 204 | 401, 403, 404 (also someone else's draft), 409 last lesson of a published course |

Body of POST and PUT `/courses`:

```json
{"title": "Java", "description": "Basics", "category": "programming",
 "price": {"amount": 25000.00, "currency": "KZT"}, "capacity": 30}
```

Body of POST `/courses/{id}/lessons`: `{"title": "Intro", "durationMinutes": 45}`. The lesson goes to the end
of the course; the client does not send a position.

Rules:

- The author (`teacherId`) always comes from the token (`CurrentUser.id()`), never from the request body.
- Roles are `@PreAuthorize` on the controller: create needs `TEACHER`; change endpoints need `TEACHER` or `ADMIN`,
  so a student gets 403 before any database access.
- "Author or ADMIN" is checked in `CourseService` after the course is loaded
  (`CurrentUser.requireOwnerOrAdmin`), so an unknown id is 404 before 403.
- Catalog visibility (`CourseService.search`). `status` is a filter inside what the caller may see:

  | Role | May see | `?status=DRAFT` returns |
  |------|---------|-------------------------|
  | STUDENT (any role except TEACHER / ADMIN) | `PUBLISHED` only | an empty page |
  | TEACHER | `PUBLISHED` and own `DRAFT` (`teacherId` = `CurrentUser.id()`) | own drafts only |
  | ADMIN | every course | all drafts |

  Without `status` everybody gets `PUBLISHED` courses.
- A single draft follows the same rule. `GET /courses/{id}` (with its lessons) and every change endpoint
  (`PUT`, `publish`, `lessons`) answer **404** for a `DRAFT` unless the caller is ADMIN or the TEACHER who
  is its author. 404 and not 403, so a draft's existence is not revealed; the answer is the same as for an
  id that does not exist. The order in `CourseService` is: course exists and is visible (404) → author or
  ADMIN (403) → business rule (409). Lessons have no endpoint of their own for reading: they come inside
  `GET /courses/{id}`.
- Business rules live in `Course`: a course is published only with lessons; capacity cannot drop below the
  reserved seats; an archived course cannot change. A broken rule is 409.
- `@Version` on `Course`: two concurrent changes of one course → the second gets 409.
- The catalog list never loads lessons: one `SELECT` and one `COUNT` per page, no N+1.
  `GET /courses/{id}` loads the course and its lessons in one query (`@EntityGraph`).

## Seats and Kafka

| Topic | Event | Direction | What course-service does |
|-------|-------|-----------|--------------------------|
| `enrollment-events` | `EnrollmentCreated` | enrollment → course | reserves a seat, answers `SeatReserved` or `SeatRejected` |
| `enrollment-events` | `EnrollmentCancelled` | enrollment → course | releases the seat if it is still reserved |
| `enrollment-events` | any other type | — | ignored |
| `course-events` | `SeatReserved` | course → enrollment | sent after the seat is reserved |
| `course-events` | `SeatRejected` (`reason` = `COURSE_FULL` or `NOT_PUBLISHED`) | course → enrollment | sent when no seat can be given |

- Message key is `enrollmentId` (as text), values are JSON records from `kz.onlinecourses.common.events`.
- `SeatReservationService.reserve()` changes `courses.reserved_seats` and writes a `seat_reservation` row
  in **one database transaction**. The event is sent after the commit and synchronously: if Kafka does not
  accept it, the listener fails and the message is read again.
- Idempotency: `seat_reservation.enrollment_id` is the primary key. A repeated `EnrollmentCreated` finds the row,
  changes nothing and sends the same answer again. A repeated `EnrollmentCancelled` finds the row already
  `RELEASED` (or `REJECTED`) and does nothing.
- `EnrollmentCancelled` for an enrollment without a row, or with a `REJECTED` / `RELEASED` row, is logged
  and ignored: no exception, no change, no event.
- A missing course is answered with `SeatRejected(NOT_PUBLISHED)` and no row is written.
- Version conflict (`@Version` on `Course`, e.g. a teacher edits the course at the same moment):
  the listener repeats the whole step up to 3 times, each time in a new transaction.
- Other errors: the common `DefaultErrorHandler` retries 3 times (1 s apart), then moves the message to
  `enrollment-events.DLT`.

### seat_reservation

| Column | Meaning |
|--------|---------|
| `enrollment_id` | primary key, one row per enrollment |
| `course_id` | the course (FK to `courses`) |
| `status` | `RESERVED` → `RELEASED`, or `REJECTED` |
| `rejection_reason` | `COURSE_FULL` / `NOT_PUBLISHED`, only for `REJECTED` |

### Deviation from the task: status `REJECTED`

The task defined two statuses, `RESERVED` and `RELEASED`. A third one, `REJECTED` (with `rejection_reason`),
was added on purpose, for idempotency of a repeated `EnrollmentCreated`.

Without it a rejection leaves no row. Scenario: course 2 is full, `EnrollmentCreated` for enrollment 10 →
`SeatRejected(COURSE_FULL)`, enrollment-service cancels enrollment 10. Later another student cancels and a seat
becomes free. Kafka delivers the same `EnrollmentCreated` for enrollment 10 again (redelivery after a consumer
restart, or a retry). With no row, course-service would reserve the free seat and send `SeatReserved`;
enrollment-service ignores it because enrollment 10 is already `CANCELLED`, and nobody will ever send
`EnrollmentCancelled` for it again. The seat is lost for good.

With the `REJECTED` row the repeated event finds it, changes nothing and sends the same `SeatRejected` again.
So every `EnrollmentCreated` gets the same answer however many times it arrives.

## Database

Flyway only (`ddl-auto: validate`), scripts in `src/main/resources/db/migration`:

| Version | Content |
|---------|---------|
| V1 | `courses`, `lessons`, constraints and indexes |
| V2 | demo catalog: 3 published courses (one with a single seat) and 1 draft, author = teacher id 2 |
| V3 | `seat_reservation` |

## Configuration

Profiles: `dev` (default, run from the IDE), `docker` (inside Docker Compose), `test` (tests).

| Variable | Used for | Required |
|----------|----------|----------|
| `COURSE_DB_PASSWORD` | password of `course_user` | yes |
| `JWT_SECRET` | key that checks JWT signatures, at least 32 bytes, same in every service | yes |
| `POSTGRES_HOST_PORT` | `dev` only: local port of PostgreSQL, default `15432` | no |

`dev` expects PostgreSQL on `localhost:${POSTGRES_HOST_PORT}` and Kafka on `localhost:29092`
(`docker compose up postgres kafka`).

## Observability

- `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` (readiness includes the database),
  `/actuator/prometheus` — open without a token.
- Every log line carries the correlation id: `INFO [3f2a...]`.
- OpenAPI: `/v3/api-docs` on the service, or Swagger UI on the gateway (`http://localhost:8080/swagger-ui.html`).

## Tests

`mvn -pl course-service -am verify`

| Test | What it checks |
|------|----------------|
| `CourseTest`, `MoneyTest`, `SeatReservationTest` | business rules of the domain |
| `CourseServiceTest` | author / ADMIN rule, author taken from the token, 404 before 403, catalog visibility per role |
| `SeatReservationServiceTest` | reserve, reject, release, repeated events |
| `EnrollmentEventsListenerTest`, `CourseEventsPublisherTest` | event routing, retry on version conflict, key and payload |
| `CourseControllerTest` (`@WebMvcTest`) | 201, 204, 400, 401, 403, 404, 409 |
| `CourseServiceIntegrationTest` (Testcontainers) | migrations on real PostgreSQL; `EnrollmentCreated` → `SeatReserved` through real Kafka; drafts visible only to their author and ADMIN, in search and through `GET /courses/{id}` over HTTP |

The Testcontainers test is skipped when Docker is not running.
