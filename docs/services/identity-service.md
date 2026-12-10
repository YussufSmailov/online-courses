# identity-service

Owner: Edige (Security lead). Port `8081`, database `identity_db`, package `kz.onlinecourses.identity`.

Users, roles (`STUDENT`, `TEACHER`, `ADMIN`), registration, login and JWT access tokens.
Every other service only **validates** the token; only identity-service **issues** it.

## Endpoints

All paths are under `/api/v1`. Errors are `application/problem+json` (ProblemDetail from `common`).

| Method | Path | Who may call | Success | Errors |
|--------|------|--------------|---------|--------|
| POST | `/auth/register` | anyone | 201 + `Location: /api/v1/users/{id}`, user without password | 400 validation, 409 email taken |
| POST | `/auth/login` | anyone | 200 `{accessToken, tokenType: "Bearer", expiresIn}` | 400, 401 wrong email/password or blocked user |
| GET | `/auth/me` | any valid token | 200 current user | 401 |
| GET | `/users?email=&role=&page=&size=&sort=` | ADMIN | 200 page of users | 400 unknown role, 401, 403 |
| GET | `/users/{id}` | ADMIN or the user themself | 200 | 401, 403, 404 |
| PUT | `/users/{id}/roles` body `{"roles": ["TEACHER"]}` | ADMIN | 200 user with the new roles | 400 empty set, 401, 403, 404, 409 last admin |
| PATCH | `/users/{id}/block` | ADMIN | 204 | 401, 403, 404, 409 last admin |

Rules:

- A new user always gets `STUDENT`. Other roles are given only by an ADMIN through `PUT /users/{id}/roles`.
- `PUT /users/{id}/roles` replaces the whole set of roles; at least one role is required.
- **Last admin rule** (`User.changeRoles`, `User.block`): the last *active* (not blocked) ADMIN cannot be
  blocked and cannot lose the `ADMIN` role, otherwise nobody could manage users any more. Answer: 409.
  `UserService` locks the active admin rows (`SELECT ... FOR UPDATE`) before counting them, so two admins
  who block each other at the same moment cannot both succeed.
- A blocked user cannot log in: 401 with the same message as a wrong password, so an attacker cannot
  learn which accounts exist or are blocked. Blocking is idempotent.
- `GET /users` loads a page of users first and then their roles in one more query
  (`findAllWithRolesByIdIn`): at most 3 SQL statements per page (page, count, roles), no N+1.
  `size` is capped at 100.
- The password is stored only as a BCrypt hash and never appears in a response, a log line or `toString()`.

## Demo users (seed migration `V2__seed.sql`)

| Email | Password | Role |
|-------|----------|------|
| `student@onlinecourses.kz` | `Student123!` | STUDENT |
| `teacher@onlinecourses.kz` | `Teacher123!` | TEACHER |
| `admin@onlinecourses.kz` | `Admin123!` | ADMIN |

Demo only. The ready-made requests are in [`http/identity.http`](../../http/identity.http).

## How the JWT works

A JWT is three Base64URL parts joined by dots: `header.payload.signature`.

```json
{ "alg": "HS256" }
```

```json
{
  "iss": "online-courses",
  "sub": "3",
  "iat": 1765346400,
  "exp": 1765350000,
  "email": "admin@onlinecourses.kz",
  "roles": ["ADMIN"]
}
```

- `sub` is the user id. Services take the caller's id **only** from here (`CurrentUser.id()`),
  never from a request field or header that the client controls.
- `roles` becomes Spring authorities `ROLE_ADMIN`, ... so `@PreAuthorize("hasRole('ADMIN')")` works.
- `signature = HMAC-SHA256(secret, base64url(header) + "." + base64url(payload))`.
  The payload is only encoded, not encrypted: anyone can read it, nobody without the secret can change it.

**Issuing** (identity-service, `AuthService.login` → `JwtService.issue`): find the user by email,
check the password with BCrypt (a dummy hash is checked for unknown emails so timing does not reveal them),
refuse blocked users, then sign the claims with `JWT_SECRET`. Lifetime: `security.jwt.ttl`, 1 hour.

**Validating** (every service, `common/security/JwtSecurityAutoConfiguration`):

1. `Authorization: Bearer <token>` is read by Spring Security's resource server filter.
2. `NimbusJwtDecoder` recomputes the HMAC with the same `JWT_SECRET`; a different signature → 401.
3. Only `HS256` is accepted (an `alg: none` or RS256 token is rejected).
4. `exp`/`nbf` are checked (60 s clock skew) and `iss` must be `online-courses` → otherwise 401.
5. Roles from the `roles` claim become authorities; `@PreAuthorize` and `CurrentUser` decide 403.

The secret comes only from the `JWT_SECRET` environment variable (`.env` → `docker-compose.yml`);
the service refuses to start if it is missing or shorter than 32 bytes.

Known limits (accepted for this project, see the ADR): no refresh token and no logout list.
A blocked user's token that was issued before the block stays valid until it expires (at most 1 hour).

## Security checklist for the team

Roles and ownership rules for the other services. Roles are checked with `@PreAuthorize` on the
controller; ownership is checked in the application service after the entity is loaded, with
`CurrentUser.requireOwnerOrAdmin(ownerId, message)` (→ 403 ProblemDetail).

**Before these rules can work**, course-service and enrollment-service must actually validate the JWT:

- add `spring-boot-starter-oauth2-resource-server` (and `spring-boot-starter-security`) to the service pom,
  so `JwtSecurityAutoConfiguration` from `common` switches on;
- replace `@RequestHeader("X-User-Id") Long userId` with `currentUser.id()`.
  Today the caller's id comes from a header that any client can set to any value,
  so any user can act as any other user;
- declare public endpoints with a `PublicEndpoints` bean (example: `identity-service/config/SecurityConfig`).

### course-service

| Endpoint | Role | Ownership |
|----------|------|-----------|
| `GET /courses`, `GET /courses/{id}` | public (`PublicEndpoints.of(GET, "/api/v1/courses", "/api/v1/courses/**")`) | — |
| `POST /courses` | TEACHER, ADMIN | `teacherId = currentUser.id()`, never from the body |
| `PUT /courses/{id}` | TEACHER, ADMIN | author or ADMIN — `CourseService.requireAuthor` |
| `POST /courses/{id}/publish` | TEACHER, ADMIN | author or ADMIN — `CourseService.requireAuthor` |
| `POST /courses/{id}/lessons`, `DELETE /courses/{id}/lessons/{lessonId}` | TEACHER, ADMIN | author or ADMIN — `CourseService.requireAuthor` |

### enrollment-service

| Endpoint | Role | Ownership |
|----------|------|-----------|
| `POST /enrollments` | STUDENT | `studentId = currentUser.id()` |
| `GET /enrollments/my` | any valid token | only the caller's own enrollments |
| `GET /enrollments/{id}`, `GET /enrollments/{id}/history` | any valid token | student of the enrollment or ADMIN — check in `EnrollmentService` after loading (today **no check**) |
| `GET /enrollments` (search all) | ADMIN | — (today open to everyone) |
| `POST /enrollments/{id}/cancel` | STUDENT, ADMIN | student of the enrollment or ADMIN — `EnrollmentService.requireOwner` |
| `POST /enrollments/{id}/complete` | STUDENT, ADMIN | student of the enrollment or ADMIN — `EnrollmentService.requireOwner` |

### payment-service (not implemented yet)

| Endpoint | Role | Ownership |
|----------|------|-----------|
| payment creation | nobody over HTTP — only from the `PaymentRequested` Kafka event | — |
| `GET /payments/{id}` | any valid token | student of the payment or ADMIN |
| `GET /payments` | ADMIN | — |
| `GET /certificates/{id}` | any valid token | owner of the certificate or ADMIN |

### Gateway

Token validation in the gateway is task #8 (Zhanibek). The gateway moves to Spring Cloud Gateway on
Spring MVC, so the same `JwtSecurityAutoConfiguration` from `common/security` switches on there too:
same `JWT_SECRET`, same checks (signature, HS256 only, `exp`, `iss`), same 401/403 ProblemDetail.
The gateway must declare a `PublicEndpoints` bean for the requests that need no token:
`POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/courses/**`.
Security lead reviews that pull request.

The services keep validating the token themselves (defense in depth); the gateway check never replaces it.
