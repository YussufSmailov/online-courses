Flyway migrations for enrollment-service. Never edit a migration that is already in main: add a new one.

- V1__init.sql — tables
- V2__seed.sql — demo data (a separate migration, as required)
- V3__payment_method.sql — optional payment method for the payment step
