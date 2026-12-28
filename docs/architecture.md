# JobPilot AI architecture

## Components

- `frontend/`: Next.js (App Router), React 19, TypeScript, Tailwind CSS v4. Communicates only with Spring Boot over REST.
- `backend/`: Spring Boot 3.5.6 modular monolith targeting Java 25 LTS. Owns authentication, authorization, persistence, Flyway migrations, job ingestion, workflow state, and calls to the AI service.
- `ai-service/`: Python 3.11 FastAPI service. Stays internal to the backend. Resume parsing is implemented; embeddings, matching, skill gaps, recommendations, and LLM-backed suggestions remain separate planned modules behind replaceable provider interfaces.
- `database/`: PostgreSQL initialization scripts (enabling `pgvector`). All schema tables and indexes will be added as Flyway migrations under `backend/src/main/resources/db/migration/`.
- `Caddyfile` and `docker-compose.prod.yml`: HTTPS termination and single-host container deployment.

## Key baseline decisions

- **Java LTS target:** `pom.xml` sets `java.version` to `25`; build and run the backend with JDK 25 LTS.
- **Python 3.11 for AI service:** Uses Python 3.11 for the virtual environment because ML libraries added in later phases (PyTorch, Sentence Transformers) ship reliable prebuilt wheels for 3.11.
- **No Hibernate auto-DDL:** `spring.jpa.hibernate.ddl-auto` is set to `validate`. Schema changes live only in Flyway migrations.
- **Deny by default in Spring Security:** Explicit auth routes and liveness are public. Candidate APIs require authentication, and administrator APIs require the `ADMIN` role.
- **Schema ownership:** Hibernate validates mappings; Flyway applies versioned schema changes. Production starts with the `prod` profile and requires explicit secrets and origins.
- **Deferred infrastructure:** Redis and Kafka are not part of this deployment. In-memory work queues and the lack of distributed rate limiting limit horizontal scaling.

## Health endpoints

- Backend: `GET http://localhost:8080/api/health`
- AI service: `GET http://localhost:8000/health`
- Backend readiness: `GET http://localhost:8080/actuator/health/readiness` (internal deployment check)
