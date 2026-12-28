# Independent audit report

**Project:** JobPilot AI  
**Audit date:** 2026-12-28  
**Review basis:** Repository inspection, executed backend, AI, frontend, migration, lint, and dependency checks

## Audit verdict

JobPilot AI has a substantial implementation. The implemented modules compile and a fresh PostgreSQL-backed backend suite passes. The standalone frontend E2E suite passes. However, the project is not complete for a public launch or for an evaluation claim of full end-to-end AI integration.

The result is mixed:

- Core job discovery, application tracking, authentication, admin APIs, suspicious-job rules, and explainable matching scoring are implemented.
- Resume upload and parsing exist inside the FastAPI service, but the candidate workflow does not upload or manage real resumes through the application.
- Resume improvement is absent.
- Notifications are written to the database but are not delivered through a user API or frontend view.
- Public endpoints do not have distributed or application-level throttling.
- The frontend has one high and one moderate npm advisory.

## Executed evidence

| Check | Result |
|---|---|
| Backend | `mvn -f backend/pom.xml clean verify` against a fresh PostgreSQL 16.16 database: 102 tests passed, 0 skipped. |
| Flyway | 14 migrations validated and applied on the audit database. |
| AI service | `pytest -q`: 40 tests passed. |
| AI dependencies | `pip-audit`: no known vulnerabilities after `pypdf` was raised to 7.2.0 or later. |
| Frontend types | `npm run typecheck`: passed. |
| Frontend lint | `npm run lint`: passed with no warnings or errors. |
| Playwright | 13 standalone-production tests passed. |
| Frontend dependencies | `npm audit --omit=dev`: 1 high and 1 moderate vulnerability remain. The nested affected package is `next@15.5.31 -> postcss@8.4.31`. |
| Security sample tests | SQL-injection-shaped search text and stored job-description XSS checks passed. |
| Containers | Docker was unavailable. No image build or Compose startup was executed. |

## Feature completion

| Area | Status | Evidence and remaining gap |
|---|---|---|
| Suspicious-job detection | Implemented | Deterministic payment, sensitive-information, misleading, contact, domain, and repeated-report signals exist. AI concerns are added only when evidence quotes the source text. Human review status is explicit. Unit coverage exists, but no representative precision/recall corpus. |
| Application management | Implemented | Saved/applied stages, dates, notes, history, outcomes, analytics, list, Kanban, and detail views exist. External submission requires candidate confirmation. |
| Notifications | Partially implemented | Application events insert notifications in PostgreSQL, but no notification list, read, or unread API exists. |
| Admin dashboard | Implemented | Database-backed metrics, source controls, ingestion logs, API errors, risk review, and audit logs exist. Admin routes use `ADMIN` role checks. |
| Authentication | Implemented | JWT cookies, refresh rotation, CSRF, account status checks, BCrypt, and role checks exist. Public login and registration need rate limiting. |
| Job discovery | Implemented | PostgreSQL search, filters, detail, saved jobs, and source attribution exist. |
| Job connectors | Implemented | Greenhouse, Lever, and Ashby connectors and normalization exist. Connector tests use fixtures; live API smoke tests are absent. |
| Duplicate detection | Implemented | Exact external ID, canonical URL, content fingerprint, and probable similarity detection exist. Tests pass. |
| Resume parsing | Service implemented; application integration incomplete | FastAPI parses PDF/DOCX, extracts sections and technical skills, stores originals locally, and has tests. No backend candidate resume upload/list/delete API is exposed and the frontend manager is local preview state. |
| Matching | Implemented, explainable | Skill, semantic, eligibility, and preference components are returned with weights and explanations. Matching uses candidate profile and job data. |
| Eligibility | Implemented | Graduation year, degree, duration, availability, experience, location, work mode, and skills are evaluated with reasons. |
| Recommendations | Implemented | Recommendations use candidate skills, preferences, applied jobs, saved jobs, semantic scores, and live active jobs. |
| Resume improvement | Not implemented | The only AI resume module directory content is an empty package. No factual-preservation or suggestion API exists. |
| Deployment assets | Partially implemented | Dockerfiles, Compose, Caddy, environment templates, health checks, CI, migration docs, and the production backend profile exist. Docker itself was unavailable for validation. |

## Critical bugs

No confirmed data-loss or remote code-execution bug was found in the audited paths. The current critical deployment blocker is the unresolved Next.js/PostCSS vulnerability.

## Major bugs

1. **Resume workflow is not end to end.** The FastAPI parser is operational, but the frontend `/resumes` page stores fake resume records in browser context and never calls the upload API. Candidate resume data is therefore not persisted, managed, or used for recommendations by the frontend.
2. **Resume improvement is absent.** No implementation or API is present for improving a resume while preserving factual data.
3. **Notifications are not accessible.** Application records insert notifications, but the backend has no notification controller/repository read method and the frontend has no notification view or unread count.
4. **Login and registration are not throttled.** There is no rate-limiter dependency or request-rate middleware. Public auth endpoints can be brute-forced or abused at scale.
5. **Deployment security header coverage is incomplete.** No application CSP or security-header configuration was found. The frontend has no restrictive CSP in Caddy or Next configuration.
6. **Connector activity is not live-smoke-tested.** The 2026 public APIs may change field shapes or require account-specific configuration. Existing tests validate fixtures and mapping logic, not real public board availability.
7. **The frontend npm dependency finding requires a major Next upgrade.** Upgrading Next without migration tests could introduce route or runtime regressions.

## Minor issues

- The dashboard mixes live backend job counts with browser-local application and resume preview counts.
- Several frontend development preview pages use sample data; they are labelled, but this increases the chance of treating mock records as real during demos.
- Auth logs include user UUID and role, but not resume text or credentials. The application does not have a centralized structured-log redaction policy.
- The application update logic preserves `outcomeAt` when a job moves from `OFFER` or `REJECTED` to a non-outcome status. The outcome timestamp should be cleared in that transition.
- The `next lint` script is deprecated.
- Public API error logs store request paths and status codes, but no user ID because the logging filter does not attach the authenticated principal.
- No notification retention or delivery retry behavior is documented.

## Security vulnerabilities

Confirmed:

- Missing public API rate limiting.
- Missing CSP and restrictive deployment security headers.
- No malware scanning or managed encryption for uploaded resumes.
- Resume originals are a local Docker volume, not durable managed object storage.
- Docker/Compose deployment has no automatic database backup or secret manager integration.

Existing controls:

- CSRF protection is enabled for state-changing requests.
- Refresh tokens are rotated and reused families are revoked.
- Access and refresh cookies are HTTP-only and can be secure.
- Admin routes require `ADMIN`.
- AI APIs require an internal token.
- Private-IP SSRF validation exists for submitted job links.
- Upload limits and bounded extraction limits exist.
- SQL values are parameterized and dynamic sort expressions are allowlisted.
- Stored job descriptions render as React text, not HTML.

## Missing tests

- Real live calls to Greenhouse, Lever, and Ashby public boards.
- Real multipart resume upload through the backend and AI service.
- Resume improvement factual-preservation evaluation.
- Representative resume parsing and skill extraction labeled corpus.
- Matching and suspicious-job precision/recall with ground truth.
- Notification list/read/delivery tests.
- Brute-force and distributed rate-limiter tests.
- CSP/browser security-header tests.
- DNS rebinding and redirect SSRF tests.
- Malware and file-polyglot upload tests.
- Database backup/restore and migration rollback tests.
- Docker image build and Compose startup tests.
- PostgreSQL migration upgrade test from every prior migration, not only fresh migration.
- Nondeterministic recommendation tests beyond the current fixture cases.

## Performance problems

- Match recomputation queues can fan out to every active job for a parsed resume or every parsed resume for a changed job. A database worker and bounded batch limits are missing.
- Sentence-transformer inference and model startup are cold/unbounded from the API worker perspective.
- No database or Redis cache for public auth abuse protection or API throttling.
- Full-text search and faceted filters exist, but the audit did not run query plans or load tests.
- The in-memory ingestion minimum interval is process-local and cannot coordinate multiple application instances.

## Architecture improvements

- Move upload, parsing, resume CRUD, and primary-resume selection behind authenticated backend APIs that call FastAPI.
- Implement a resume improvement module that takes the original parsed sections and returns suggestions with factual claims separately from rewrite text.
- Add notification APIs and mark-read operations.
- Add rate limiting at the edge and backend.
- Add a managed object store and malware scan for resume files.
- Separate ingestion execution into a durable queue for retries and horizontal workers.
- Add a catalog revision or no-match behavior for stale recommendation cache entries.
- Make logs structured and redact request bodies, credentials, tokens, resume text, and personal details.
- Add security headers and CSP at Caddy.
- Add image-scan and generated-SBOM steps to CI.

## Deployment blockers

1. Resolve the Next/PostCSS advisory or explicitly accept and document a major Next migration.
2. Implement or configure public rate limiting.
3. Configure CSP and security headers.
4. Replace or supplement local resume storage before storing real resumes.
5. Add representative AI evaluation evidence.
6. Run Docker builds and Compose startup on a Docker-enabled host.
7. Test backups and restores.
8. Add monitoring and alert routing for ingestion, API errors, AI service failures, and database readiness.

## Remediation plan

The following confirmed items will be fixed before the completion report:

- Add notification list/read endpoints and frontend notification support.
- Correct the application outcome timestamp when an offer or rejection is changed to a non-outcome status.
- Remove the in-app fake application and resume counts from the dashboard by replacing them with live application analytics and an explicit, clearly separated resume preview state.
- Add backend rate limiting where no proxy-specific limiter is available.
- Add security headers and an initial CSP to Caddy.
- Begin the Next.js major upgrade and run the complete frontend validation suite.
- Implement a backend resume upload API and frontend upload/list integration if the existing database and AI contracts permit it.

This plan does not claim that the complete AI accuracy corpus, malware scanning, or a third-party penetration test can be added as code-only fixes.
