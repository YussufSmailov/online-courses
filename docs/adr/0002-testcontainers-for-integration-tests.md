# ADR 0002: Integration tests with Testcontainers against real PostgreSQL and Kafka

- Status: accepted
- Date: 2026-12-11
- Author: Akezhan (Quality lead)

## Context

Every service stores data in PostgreSQL (Flyway migrations, partial unique indexes, `CHECK` constraints) and talks to
the others through Kafka (JSON with `__TypeId__` headers, retries, dead-letter topics). The bugs that hurt most live
exactly there: a migration that does not match the entity, a unique index that does not fire, a header the consumer
does not trust, a listener that is not idempotent. Unit tests with mocks cannot see any of these.
Tests must run with one command (`mvn verify`) on a laptop and in GitHub Actions, without a shared test server.

## Decision

- Integration tests start **real PostgreSQL and Kafka in Docker with Testcontainers**, the same images as
  `docker-compose.yml` (`postgres:16-alpine`, `apache/kafka:3.9.1`).
- Containers are **Spring beans with `@ServiceConnection`** in `@TestConfiguration` classes, not static `@Container`
  fields: Spring Boot reads URL and credentials from the container (no `spring.datasource.*`, no
  `@DynamicPropertySource`), and test classes with the same configuration share one cached context and one set of
  containers.
- Slices take only what they need: `@DataJpaTest` imports only PostgreSQL; `@WebMvcTest` and unit tests use no container.
- `@Testcontainers(disabledWithoutDocker = true)`: without Docker these tests are **skipped, not failed**.
  CI (GitHub Actions `ubuntu-latest`) has Docker and runs all of them on every pull request.

Reference setup: `payment-service/src/test/java/kz/onlinecourses/payment/support`.

```java
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfiguration {
    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return new PostgreSQLContainer<>("postgres:16-alpine");
    }
}

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)          // PostgreSQL + Kafka
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractIntegrationTest { }
```

A repository test: `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + `@Import(PostgresContainerConfiguration.class)`.
A test that needs the broker address autowires the container bean (`kafkaContainer.getBootstrapServers()`).
`TestPaymentServiceApplication` runs the service on the same containers without Compose
(`mvn -pl payment-service spring-boot:test-run` after one `mvn install -DskipTests`).

## Alternatives considered

**H2 in PostgreSQL mode + `@EmbeddedKafka`.** Fast, no Docker. Rejected: H2 does not support our partial unique
indexes (`WHERE status IN (...)`) and differs in `TIMESTAMP WITH TIME ZONE`, identity columns and error messages; a
green test on H2 proves little about PostgreSQL. `@EmbeddedKafka` runs a broker inside the test JVM, a different
version and setup than production.

**A shared test database / broker.** Tests interfere with each other, the environment must always be up, and CI
needs network access to it. Rejected.

**Only mocks.** Fast, but misses the bugs above. Mocks stay for unit tests of domain and application logic;
containers are used only where the database or the broker is the thing under test.

## Consequences

- Integration tests need Docker and are slower (first context about 10–20 s for both containers; later classes reuse it).
- Without Docker a developer sees "skipped" for them; the CI check on the pull request is where they must be green.
- Tests that share a context share data: each test uses its own ids (payment-service: enrollment ids 1000+);
  `@DataJpaTest` tests are rolled back.
- A `@MockitoBean` or different properties in one subclass create a second context and a second set of containers:
  keep the integration test classes on the same configuration.
- Image versions must equal `docker-compose.yml`; when Compose is upgraded, `PostgresContainerConfiguration.IMAGE`
  and `KafkaContainerConfiguration.IMAGE` change in the same PR.
