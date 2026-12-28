# JobPilot AI

AI-powered multi-source job aggregation and career recommendation platform.

Implemented modules include:
- **Database (`V1`–`V14`):** PostgreSQL schema managed by Flyway, including auth, ingestion, risk reviews, application tracking, and administrator audit logs.
- **Authentication and authorization:** Cookie-based JWT sessions with refresh rotation, CSRF protection, restricted CORS, and candidate/admin access checks.
- **Job ingestion and discovery:** Greenhouse, Lever, and Ashby connectors, database-backed search, source attribution, and duplicate prevention.
- **AI service:** Internal-token-protected resume parsing, matching, skill gaps, eligibility, and suspicious-job assessment. Risk results expose evidence and do not determine fraud from AI output alone.
- **Candidate workflows:** Saved jobs and application tracking with dates, status history, notes, outcomes, and explicit confirmation after external application submission.
- **Administrator operations:** Database-backed metrics, source controls, ingestion history, API error records, suspicious-job inspection, and audited reviews.
- **Frontend:** Responsive Next.js and TypeScript interface. The resume manager and some dashboard previews still use local sample data; they are not production upload or analytics workflows.

The project is not yet production-ready. See the [production readiness audit](docs/production-readiness-audit.md) for security and operational gaps.

## Structure

```text
jobpilot-ai/
├── frontend/            # Next.js, React, TypeScript, Tailwind CSS
├── backend/             # Spring Boot, Spring Security, JPA, Flyway (Maven)
├── ai-service/          # Python FastAPI internal AI service
├── database/            # PostgreSQL init scripts (pgvector)
├── docs/                # Architecture and technical documentation
├── docker-compose.yml      # Local PostgreSQL 16 + pgvector
├── docker-compose.prod.yml # Single-host production-style stack
├── Caddyfile               # HTTPS and same-origin API routing
├── .github/workflows/      # CI and tagged image publishing
└── .env.example            # Production Compose environment template
└── .gitignore
```

## Prerequisites

- Node.js 20+ and npm
- Java 25 LTS and Maven 3.9+
- Python 3.11+ for the AI service
- Docker Desktop or Docker Engine with Compose (or local PostgreSQL 16)

## Local setup

### 1. Environment variables

Copy the templates and adjust values for your machine. Never commit `.env` files.

```bash
cp .env.example .env
cp frontend/.env.example frontend/.env.local
cp backend/.env.example backend/.env
cp ai-service/.env.example ai-service/.env
```

### 2. PostgreSQL

With Docker Compose:

```bash
docker compose up -d postgres
docker compose ps
```

`database/init/01-init-pgvector.sql` runs on first boot and enables `pgvector`.

Without Docker (macOS Homebrew example):

```bash
brew services start postgresql@16
createdb jobpilot
```

Make sure `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in your environment match your local PostgreSQL role.

### 3. Backend (Spring Boot)

```bash
cd backend
mvn test
mvn spring-boot:run
```

Health check:

```bash
curl http://localhost:8080/api/health
```

### 4. AI service (FastAPI)

```bash
cd ai-service
python3.11 -m venv .venv
source .venv/bin/activate
pip install -r requirements-dev.txt
pytest
uvicorn app.main:app --reload --port 8000
```

Health check:

```bash
curl http://localhost:8000/health
```

### 5. Frontend (Next.js)

```bash
cd frontend
npm install
npm run build
npm run dev
```

Open `http://localhost:3000`.

## Notes

- See `docs/architecture.md` for baseline decisions and service boundaries.
- See `docs/database-er.md` for the PostgreSQL schema, ownership constraints, indexes, and ER diagram.
- See `docs/application-management.md` for tracker statuses, API routes, submission confirmation, and analytics.
- See `docs/admin-dashboard.md` for live operational metrics, source controls, ingestion logs, API errors, and admin audit events.
- See `docs/auth.md` for the cookie JWT, CSRF, and RBAC authentication flow.
- See `docs/job-ingestion.md` for supported public endpoints, company source configuration, scheduler settings, and ingestion tests.
- See `docs/ai-service-api.md` for the FastAPI resume parsing endpoint, authentication, limits, and private original-file storage.
- See `docs/software-requirements-specification.md` for system scope and requirements.
- See `docs/deployment.md` for production-style Compose deployment and migration guidance.
- See `docs/testing-report.md` for the executed test evidence and known gaps.
- See `docs/production-readiness-audit.md` for unresolved security and deployment risks.
- Run database migration and auth integration tests against a disposable PostgreSQL 16 database by setting `JOBPILOT_TEST_DB_URL`, `JOBPILOT_TEST_DB_USER`, and `JOBPILOT_TEST_DB_PASSWORD` before running `mvn test`.
