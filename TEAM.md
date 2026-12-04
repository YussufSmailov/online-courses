# Team

Domain: **Online courses**.

| Member   | Role                 | Owned service        | Owned cross-cutting area |
|----------|----------------------|----------------------|--------------------------|
| Yussuf    | B — Integration lead | `enrollment-service` | Kafka topics and event contracts, the enrollment saga and its compensation, dead-letter topics, circuit breaker on the enrollment → course call |
| Zhanibek | C — Platform lead    | `course-service`     | Maven parent and `common` (error format), API gateway (routing, CORS, correlation id, aggregated Swagger), Dockerfiles, Docker Compose |
| Edige    | A — Security lead    | `identity-service`   | JWT issuing and validation, gateway auth filter, roles and ownership rules in all services |
| Akezhan  | D — Quality lead     | `payment-service`    | Testcontainers example setup, Actuator health groups, Prometheus, log format |

## Additional team-wide responsibilities

| Area | Owner | Contributors |
|------|-------|--------------|
| `docs/architecture.md`, `docs/flow.md`, glossary | Yusuf | everyone adds their service's terms |
| ADRs (`docs/adr/`) | Yusuf | each member writes one ADR for their area (Edige — JWT, Zhanibek — Spring Cloud Gateway, Akezhan — Testcontainers) |
| `http/` demo collection, demo script | Yusuf | each member adds the requests for their service |
| `README.md` | Yusuf | each member fills in their service's section |
| CI pipeline (`.github/workflows/ci.yml`) | Yusuf | — |

## Rules we follow

- Each member writes at least 80% of the code of their own service.
- All work goes through feature branches and pull requests into protected `main`; one approval required.
- Each member reviews at least one pull request of every other member, with real comments.
- CI (`mvn verify`) must be green before a pull request can be merged.
