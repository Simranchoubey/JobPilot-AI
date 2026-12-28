# JobPilot AI

AI-powered multi-source job aggregation and career recommendation platform.

Currently implemented:
- **Database foundation (`V1`–`V7`):** 22 PostgreSQL tables managed with Flyway, UUID primary keys, ownership constraints, full-text search indexes, and refresh token storage.
- **Authentication & RBAC:** Spring Boot cookie-based JWT auth, refresh token rotation with reuse detection, CSRF protection, restricted CORS, and `CANDIDATE` / `ADMIN` authorization.
- **Job ingestion:** Scheduled Greenhouse, Lever, and Ashby public-board ingestion, normalized PostgreSQL persistence, source attribution, and duplicate prevention.
- **AI service:** Token-protected PDF/DOCX resume parsing with explicit section and technical-skill extraction. Original files stay in private storage.
- **Resume matching:** Local sentence embeddings combined with weighted skill coverage, eligibility checks, and candidate preferences. Results include score breakdowns and are persisted in PostgreSQL.
- **Frontend UI:** Responsive dark-navy Next.js + TypeScript + Tailwind CSS interface covering landing, auth, dashboard, job discovery, job details, recommendations, resume manager, application tracker, saved jobs, settings, and admin dashboard. Live auth connects to Spring Boot; job listings, match scores, and admin metrics currently use clearly labelled mock UI data.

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
- See `docs/database-er.md` for the PostgreSQL schema, ownership constraints, indexes, and ER diagram. Flyway migrations cover the schema through `V7`.
- See `docs/auth.md` for the cookie JWT, CSRF, and RBAC authentication flow.
- See `docs/job-ingestion.md` for supported public endpoints, company source configuration, scheduler settings, and ingestion tests.
- See `docs/ai-service-api.md` for the FastAPI resume parsing endpoint, authentication, limits, and private original-file storage.
- Run database migration and auth integration tests against a disposable PostgreSQL 16 database by setting `JOBPILOT_TEST_DB_URL`, `JOBPILOT_TEST_DB_USER`, and `JOBPILOT_TEST_DB_PASSWORD` before running `mvn test`.
