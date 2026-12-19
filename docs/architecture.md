# JobPilot AI architecture baseline

Phase 0 sets up the monorepo skeleton with no business modules yet.

## Components

- `frontend/`: Next.js (App Router), React 19, TypeScript, Tailwind CSS v4. Communicates only with Spring Boot over REST.
- `backend/`: Spring Boot 3.5.6 modular monolith targeting Java 17 LTS (builds and runs on JDK 17 or JDK 25 LTS). Owns authentication, authorization, persistence, Flyway migrations, job ingestion, workflow state, and calls to the AI service.
- `ai-service/`: Python 3.11 FastAPI service. Stays internal to the backend and will own resume parsing, embeddings, matching calculations, skill gap extraction, and LLM-backed suggestions through a replaceable provider interface.
- `database/`: PostgreSQL initialization scripts (enabling `pgvector`). All schema tables and indexes will be added as Flyway migrations under `backend/src/main/resources/db/migration/`.

## Key baseline decisions

- **Java LTS target:** `pom.xml` sets `java.version` to `17` so the backend builds cleanly on both JDK 17 and newer LTS JDKs such as JDK 25.
- **Python 3.11 for AI service:** Uses Python 3.11 for the virtual environment because ML libraries added in later phases (PyTorch, Sentence Transformers) ship reliable prebuilt wheels for 3.11.
- **No Hibernate auto-DDL:** `spring.jpa.hibernate.ddl-auto` is set to `validate`. Schema changes live only in Flyway migrations.
- **Deny by default in Spring Security:** Only `GET /api/health` and `/error` are public in Phase 0. Every other route requires authentication.
- **Deferred infrastructure:** Redis and Kafka are intentionally absent until the phases that need distributed rate limiting, caching, or async event fanout.

## Health endpoints

- Backend: `GET http://localhost:8080/api/health`
- AI service: `GET http://localhost:8000/health`
