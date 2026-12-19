# Database

This directory holds PostgreSQL initialization scripts and database notes.

- `init/01-init-pgvector.sql` runs automatically when the Docker `postgres` volume is created for the first time and enables the `vector` extension (`pgvector`).
- Schema tables and indexes are managed by Flyway migrations under `backend/src/main/resources/db/migration/`, not by Hibernate auto-DDL or ad-hoc SQL scripts here.

If you run PostgreSQL locally without Docker (for example via Homebrew `postgresql@16`), create the database and user manually, then install and enable `pgvector` before enabling vector migrations in later phases.
