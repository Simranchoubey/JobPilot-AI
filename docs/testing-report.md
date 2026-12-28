# Technical audit: test evidence

**Run date:** 2026-12-28  
**Verdict:** Tests pass, but the project is not production-ready. See the [production readiness audit](./production-readiness-audit.md).

## Executed checks

| Area | Command/check | Result |
|---|---|---|
| Backend | `mvn -f backend/pom.xml clean verify` with PostgreSQL 16.16 | Passed: 102 tests, 0 failures, 0 errors, 0 skipped. The suite exercised the Flyway migration chain and PostgreSQL-backed API/integration tests. |
| SQL injection regression | PostgreSQL-backed job search with an SQL-injection-shaped keyword | Passed: input is treated as search text; no records were returned and the API returned normally. |
| AI service | `cd ai-service && pytest -q` (Python 3.11) | Passed: 40 tests after updating the `pypdf` constraint to `>=7.2.0,<8.0.0` (resolved to 7.4.2 in the audit environment). These are unit/API tests, not an accuracy evaluation against a representative labeled corpus. |
| AI dependency scan | `pip-audit -r ai-service/requirements.txt` | Passed: no known vulnerabilities after the `pypdf` constraint update. |
| Frontend types | `cd frontend && npm run typecheck` | Passed. |
| Frontend lint | `cd frontend && npm run lint` | Passed with no ESLint warnings or errors. Next.js reports that `next lint` is deprecated and will be removed in Next 16. |
| Browser flows | `cd frontend && CI=1 npm run test:e2e -- --workers=4` | Passed: 13 Playwright tests against the standalone production server. Includes login validation, responsive layout, job discovery/detail, application tracking, admin dashboard, recoverable API errors, and untrusted-description rendering. |
| XSS regression | Render a job description containing an event-handler image payload | Passed: the payload is rendered as text; no image element or script execution occurs. |
| Java dependency scan | Resolved direct Maven runtime dependencies, after the Spring Boot parent update | No known CVEs requiring a fix in the direct dependency scan. Transitive and non-Java results are reported separately below. |
| npm production dependency scan | `cd frontend && npm audit --omit=dev` | **Failed:** 2 vulnerable dependency findings (1 high, 1 moderate), rooted in `next@15.5.31`'s nested `postcss@8.4.31`. npm reports `next@16.5.3` as a fix, which is a major-version upgrade. |
| Container/Compose validation | Docker CLI unavailable in the audit environment | Not run. No local image build or Compose startup is claimed. |

The backend integration run used a disposable local PostgreSQL 16.16 database. It applied and validated 14 Flyway migrations. The separate migration test class reported 9 passing tests.

## Security test coverage and limits

- Existing backend tests cover authentication, role-restricted admin routes, CSRF behavior, input validation, upload limits/type handling, and URL validation that rejects private destinations.
- The new SQL injection test exercises a hostile search keyword against PostgreSQL. Repository inspection found the variable search values bound as query parameters; dynamic SQL fragments are fixed predicates and an allowlisted sort expression.
- The new XSS test checks that untrusted job description text is not interpreted as HTML by the frontend.
- These are focused regression checks, not a penetration test. DNS rebinding, real outbound-network SSRF behavior, broad browser CSRF scenarios, and deployment-header behavior were not dynamically tested.
- AI tests validate deterministic behavior and API contracts. No representative dataset was available to measure parsing, matching, skill extraction, recommendation, or suspicious-job precision/recall.

## Remaining verification

1. Resolve the npm/PostCSS advisory without silently taking an untested major upgrade; rerun npm audit, frontend tests, and the production build.
2. Run Compose configuration, image builds, and a deployment smoke test on a host with Docker.
3. Add a labeled AI evaluation corpus and report task-specific quality metrics.
4. Perform production-like security and operations validation, including rate limiting, CSP, storage controls, backups, and monitoring.
