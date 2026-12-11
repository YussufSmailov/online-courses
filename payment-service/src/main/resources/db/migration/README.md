Flyway migrations for payment-service. Never edit a migration that is already in main: add a new one.

- V1__init.sql — tables `payments` and `certificates`, unique keys that make the Kafka listeners idempotent
- V2__seed.sql — demo data (a separate migration, as required)
- V3__payment_status_history.sql — table `payment_status_history` (Payment 1→* history), status PENDING, history rows for the seed payments
