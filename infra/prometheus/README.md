# Observability: metrics, health, logs

Owner: Akezhan (Quality lead).

## Prometheus

`docker compose up --build`, then http://localhost:9090 → **Status → Targets**: job `online-courses` must show
**5/5 UP** (gateway, identity, course, enrollment, payment). Prometheus reads `/actuator/prometheus` of each service
every 15 s (`prometheus.yml`); every series gets the label `service="<name>"`.

The endpoint is open without a token in every service (`common/security` lets `/actuator/prometheus` through) and is
not routed by the gateway, so clients cannot reach it from outside; only Prometheus inside the Compose network does.

A target is DOWN when:

| Symptom on Targets page | Cause | Fix |
|---|---|---|
| `connection refused` / `no such host` | the container is not running or still starting | `docker compose ps`, `docker compose logs <service>` |
| `server returned HTTP status 401` | the service's own security chain does not let `/actuator/prometheus` through | use the chain from `common/security` |
| `404` | `prometheus` missing in `management.endpoints.web.exposure.include` or no `micrometer-registry-prometheus` | add both |

Check from the command line:

```bash
curl -s localhost:9090/api/v1/targets | grep -o '"health":"[a-z]*"' | sort | uniq -c   # 5 "up"
docker compose exec payment-service curl -s localhost:8084/actuator/prometheus | grep payments_
```

## Metrics to show on the demo

| Metric | Service | Meaning |
|---|---|---|
| `up{job="online-courses"}` | Prometheus | 1 = target answered the last scrape |
| `http_server_requests_seconds_count` | all | requests by `uri`, `method`, `status` |
| `enrollments_requested_total` | enrollment | enrollments created |
| `enrollments_cancelled_total{reason}` | enrollment | `user`, `seat_rejected`, `payment_failed` |
| `resilience4j_circuitbreaker_state{name="courseService"}` | enrollment | 1 on the current state (`closed`, `open`, `half_open`) |
| `payments_succeeded_total`, `payments_failed_total` | payment | results of the payment step |
| `payments_amount_KZT_sum` / `_count` | payment | money charged |
| `certificates_issued_total` | payment | certificates for completed courses |

PromQL for the Graph tab:

```promql
up{job="online-courses"}
sum by (service) (rate(http_server_requests_seconds_count[1m]))
sum by (reason) (enrollments_cancelled_total)
payments_failed_total
histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{service="payment-service"}[5m])))
```

Counters only grow and start at 0 after a restart; use `rate()` / `increase()` for "how many in the last N minutes".
Tags hold a few fixed values only (an outcome, a reason category), never ids or free text: every new value is a new
time series.

## Grafana

http://localhost:3001 opens the dashboard **Online Courses** without login (anonymous Viewer); admin login is `admin`
with `GRAFANA_ADMIN_PASSWORD` from `.env`. Grafana only reads Prometheus; no service depends on it.

| Row | Panels |
|---|---|
| Business | Enrollments requested, Payments failed, Certificates issued, Services up (green at 5/5), Enrollments per minute, Cancellations by reason |
| Resilience | Circuit breaker courseService: current state (`closed` green, `half_open` yellow, `open` red); Circuit breaker history: state over time |
| HTTP | Requests per second by service, 4xx / 5xx by service, Average response time by service (`_sum / _count`: histograms exist only in payment-service) |
| JVM | Heap used by service |

Refresh 5 s, last 15 minutes. Files, loaded at start-up (provisioning):

- `infra/grafana/provisioning/datasources/prometheus.yml`: datasource `Prometheus`, uid `prometheus`, `http://prometheus:9090`;
- `infra/grafana/provisioning/dashboards/dashboards.yml`: loads every JSON from `/var/lib/grafana/dashboards`;
- `infra/grafana/dashboards/online-courses.json`: the dashboard (uid `online-courses`), also the home dashboard.

The dashboard cannot be saved from the UI: change the JSON file, Grafana reads it again within 10 s.

## Health

| Endpoint | Question | Contains | Used by |
|---|---|---|---|
| `/actuator/health` | overall | every component | `healthcheck` in `docker-compose.yml` |
| `/actuator/health/liveness` | is the process alive? | `livenessState` (+ `ping`) | restart decisions |
| `/actuator/health/readiness` | can it serve requests now? | `readinessState`, `db` (+ `kafka` in payment-service) | traffic decisions |

Liveness never includes the database or Kafka: if PostgreSQL is down, restarting the service does not help, so the
service must stay alive and only report "not ready". Groups are set in each service's `application.yml`:

```yaml
management:
  endpoint:
    health:
      probes:
        enabled: true
      show-components: always
      group:
        liveness:
          include: livenessState,ping
        readiness:
          include: readinessState,db
```

Spring Boot has no Kafka health indicator; payment-service has its own (`KafkaHealthIndicator`, `describeCluster`
with a 3 s timeout), so its readiness also shows `kafka`.

Demo:

```bash
docker compose exec payment-service curl -s localhost:8084/actuator/health/readiness
docker compose stop kafka      # readiness -> DOWN (kafka), liveness stays UP
docker compose start kafka
```

## Logs

One format in all services: `logging.pattern.level: "%5p [%X{correlationId:-}]"`.

```
2026-12-11T10:15:02.123+06:00  INFO [demo-enroll-1] 1 --- [enrollment-service] [nio-8083-exec-1] k.o.e.web.EnrollmentController : ...
```

- `[demo-enroll-1]`: `X-Correlation-Id` of the request. The gateway creates it if the client did not send one, every
  service puts it into the log (`common/logging/CorrelationIdFilter`) and returns it in the response; enrollment-service
  forwards it to course-service. Empty for Kafka listeners (no HTTP request).
- `[enrollment-service]`: `spring.application.name`, added by Spring Boot.
- Follow one request across services: `docker compose logs | grep demo-enroll-1`.
- JSON logs for a log system: set `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` for a container (Spring Boot 3.4+); the
  correlation id is then the `correlationId` field.
- Never log passwords, tokens or card data: ids and statuses are enough.
