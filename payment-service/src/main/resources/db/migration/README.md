Flyway migrations for payment-service. Never edit a migration that is already in main: add a new one.

- V1__init.sql — tables `payments` and `certificates`, unique keys that make the Kafka listeners idempotent
- V2__seed.sql — demo data (a separate migration, as required)
