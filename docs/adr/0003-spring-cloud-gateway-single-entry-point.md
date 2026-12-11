# ADR 0003: Spring Cloud Gateway as the single entry point

- Status: accepted
- Date: 2026-12-11
- Author: Zhanibek (Platform lead)

## Context

The system has four services (identity 8081, course 8082, enrollment 8083, payment 8084).
A client (browser, Postman, the IntelliJ HTTP client) should not need to know four ports and four URLs,
and some concerns are the same for every request: CORS for the browser, a correlation id for tracing a request
through the logs, one place for API documentation. Inside Docker Compose the services should not be reachable
from outside at all, so a client cannot bypass the rules that apply at the edge.
The project must start with one `docker compose up` and be explained in a short defense.

## Decision

- One **Spring Cloud Gateway** application (`gateway/`, port 8080, Spring Cloud 2025.0.x, Server Web MVC variant)
  is the only service published to the host. The four services have no `ports:` in `docker-compose.yml`.
- Routes by path prefix, target URLs from environment variables (`COURSE_SERVICE_URL`, ...):

  | Path | Service |
  |------|---------|
  | `/api/v1/auth/**`, `/api/v1/users/**` | identity-service |
  | `/api/v1/courses/**` | course-service |
  | `/api/v1/enrollments/**` | enrollment-service |
  | `/api/v1/payments/**`, `/api/v1/certificates/**` | payment-service |

- Cross-cutting concerns at the gateway:
  - **CORS** — the allowed origin comes from `CORS_ALLOWED_ORIGIN` (`GatewayCorsProperties`); services do not
    configure CORS.
  - **Correlation id** — `CorrelationIdFilter` from `common/logging` takes `X-Correlation-Id` from the request or
    creates one, and the gateway forwards it to the service; `DownstreamCorrelationIdFilter` drops the service's
    copy from the response, so the client gets the header once. Every service puts the id into the MDC, so one
    id appears in the logs of every service a request passes.
  - **Common Swagger UI** — the gateway serves Swagger UI and proxies each service's `/v3/api-docs`
    (`/course/v3/api-docs`, ...), so all APIs are documented on one page.
  - **JWT check at the edge** — the gateway uses the same `common/security` decoder and rejects a missing or
    invalid token with 401 before the request reaches a service. Login and registration are open.
- Services still validate the JWT themselves (ADR 0001). The gateway is the first check, not the only one.

## Alternatives considered

**No gateway, clients call each service directly.** Nothing extra to run, but the client must know four
addresses, CORS and correlation ids are configured four times, and every service port is open to the outside.
Rejected.

**Nginx (or another reverse proxy) in front of the services.** Fast and well known, but the routing lives in a
separate config language, it cannot reuse our Java code (`common/security`, `common/logging`, the ProblemDetail
format), and its errors are HTML pages, not ProblemDetail. Rejected for this project.

**Spring Cloud Gateway on WebFlux (reactive).** The usual variant, but every other module is Servlet / Spring MVC;
the WebFlux variant would need a second, reactive version of the shared security and logging code. The Server
Web MVC variant reuses `common` as is. Chosen for that reason.

**Service discovery (Eureka / Consul) with `lb://` routes.** Useful with many instances that come and go.
Here every service is one container with a fixed Docker DNS name, so static URLs from environment variables are
enough. Can be added later without changing the routes' paths.

## Consequences

- One address for clients: `http://localhost:8080`. All `http/*.http` files call the gateway.
- CORS, correlation id and the Swagger page are configured once.
- The gateway is a single point of failure: if it is down, the whole API is down even when the services are up.
  It has a health check, and Compose starts it only after identity, course and enrollment are healthy.
- Every request has one extra network hop (small on one Docker network).
- A new endpoint under an existing prefix needs no gateway change; a new prefix needs a new route.
- Each service still checks the JWT itself, so a request that reaches a service from inside the Docker network
  without a token is still rejected.
