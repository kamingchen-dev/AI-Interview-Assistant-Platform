# Flyway Database Migrations

This directory contains PostgreSQL schema migration scripts automatically executed by Flyway. On startup, the application applies `V*.sql` migrations in version order and records execution history in `flyway_schema_history`.

Schema management conventions:

- `V1__init_schema.sql` initializes an empty database.
- Subsequent `V*.sql` scripts apply incremental changes and must remain idempotent or safely replayable to the target version state.
- Hibernate `ddl-auto` is set to `validate`; Hibernate verifies the schema and does not create or alter tables.
- Spring AI `pgvector` tables and indexes are also created via Flyway, so `initialize-schema` must remain `false`.
- Tests use H2 with `ddl-auto: create-drop` and disable Flyway by default.

Do not run these scripts directly via `psql`, as doing so bypasses Flyway's history tracking and can cause version mismatches on subsequent startups.
