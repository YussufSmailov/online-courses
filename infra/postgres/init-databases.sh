#!/bin/bash
# Runs once, when the postgres volume is empty.
# Creates one database and one user per service: no service can read another service's tables.
# Passwords come from environment variables (.env), never from this file.
set -euo pipefail

create_db() {
  local db="$1" user="$2" password="$3"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<SQL
CREATE USER ${user} WITH PASSWORD '${password}';
CREATE DATABASE ${db} OWNER ${user};
REVOKE ALL ON DATABASE ${db} FROM PUBLIC;
SQL
}

create_db identity_db   identity_user   "$IDENTITY_DB_PASSWORD"
create_db course_db     course_user     "$COURSE_DB_PASSWORD"
create_db enrollment_db enrollment_user "$ENROLLMENT_DB_PASSWORD"
create_db payment_db    payment_user    "$PAYMENT_DB_PASSWORD"
