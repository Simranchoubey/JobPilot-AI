# Production readiness audit

**Audit date:** 2026-12-28  
**Verdict: NOT PRODUCTION-READY**

The project now has a PostgreSQL-backed backend test suite, AI service tests, Playwright flows, production-oriented container definitions, a Compose topology, health checks, and deployment documentation. This evidence is not sufficient for a public production launch. In particular, a high-severity dependency advisory remains, production containers were not built or started locally, and application security/operations controls are incomplete.

## Findings

### Release blockers

1. **Frontend dependency advisory — unresolved.** `npm audit --omit=dev` reports one high and one moderate vulnerable dependency finding. `next@15.5.31` resolves nested `postcss@8.4.31`; the advisories include PostCSS path traversal/arbitrary file-read exposure and CSS output XSS. npm offers `next@16.5.3` as a fix, which is a major upgrade and needs a dedicated compatibility migration and full regression run. Do not waive this finding for a public deployment.
2. **Container deployment is unverified.** Docker is not installed in the audit environment. Compose interpolation, image builds, container health checks, reverse-proxy routing, and service startup therefore were not executed locally. CI defines these checks but has not been run as part of this audit; its frontend audit step is expected to fail until the advisory is resolved.
3. **No distributed rate limiting.** Authentication, registration, and other exposed API routes need per-account/IP throttling and abuse monitoring before public exposure.
4. **Resume data protection is incomplete.** Resume objects use a local Docker volume. There is no malware scanning, managed encrypted object storage, verified retention/deletion workflow, or tested restore process for that data.
5. **AI quality is not measured against representative data.** The 40 passing AI tests are not evidence of production accuracy. A labeled evaluation set and acceptance thresholds are required before relying on resume parsing, matching, recommendations, skill extraction, or suspicious-job scores.

### Security review

| Control | Evidence/status | Remaining work |
|---|---|---|
| Authentication | Cookie-based JWT lifecycle, refresh rotation, and authentication tests are present. | Complete a deployment-specific review of cookie settings, secret rotation, account recovery, and brute-force controls. |
| Authorization | Candidate/admin route restrictions and admin operation tests are present. | Review every new endpoint as the API surface evolves; retain audit evidence for sensitive operations. |
| CSRF | CSRF protection is configured and backend tests cover protected operations. | Validate the full browser flow through the production proxy and trusted-origin configuration. |
| File uploads | Type/size/document checks and bounded extraction paths have tests. | Add malware scanning, encrypted managed storage, retention/deletion, and restore validation. |
| SSRF | Job-link URL validation rejects unsupported/private destinations and has focused unit tests. | Test DNS rebinding, redirects, IPv6 edge cases, and any future server-side fetch path in an isolated environment. |
| SQL injection | Search parameters are bound; an injection-shaped keyword regression test passes against PostgreSQL. | Continue requiring parameter binding and allowlists for every query/sort addition. |
| XSS | React renders job descriptions as text; a malicious-markup browser regression test passes. | Add and verify a restrictive Content Security Policy before production. |
| Secrets | Runtime configuration is externalized; examples use placeholders and `.env` files are ignored. | Use a managed secret store, rotation process, and restricted operator access in the deployment environment. |
| Dependency security | Direct Java runtime scan found no known fixable CVEs after the Spring Boot parent update. AI requirements pass `pip-audit` after the `pypdf` range was raised to include patched 7.2.0+. | Resolve the frontend PostCSS findings; scan all resolved/transitive dependencies in CI. |

The above checks are limited code review and focused tests, not a third-party penetration test.

### Operations and infrastructure

- [Deployment guide](./deployment.md) documents a single-host Docker Compose deployment with Caddy HTTPS termination, internal-only database/AI services, persistent volumes, health checks, migration handling, backups, and rollback considerations.
- The architecture is a single-host deployment with no high availability or multi-region failover. Production use requires tested backups, recovery objectives, monitoring, alerting, log retention, and an incident response process.
- PostgreSQL schema changes use Flyway. The local PostgreSQL 16.16 verification applied the 14-migration chain; production upgrade/rollback behavior against a representative existing database and backup has not been exercised.
- Admin metrics and activity views read persisted database data, but production retention, alert thresholds, and operational response procedures remain to be defined.
- CI is configured for backend, AI, frontend, advisory, and container checks, and for tag-based image publishing. It does not deploy to a cloud environment. The full hosted workflow and GHCR publishing path were not exercised in this audit.

## Verification snapshot

See the [testing report](./testing-report.md) for commands and detailed counts:

- Backend: 102 tests passed against PostgreSQL 16.16; no skips.
- AI service: 40 tests passed and `pip-audit` found no known vulnerabilities after the pypdf update; no representative accuracy evaluation.
- Frontend: typecheck and lint passed; 13 Playwright tests passed against the standalone build.
- Java direct runtime dependency scan: no known CVEs requiring a fix in its declared direct dependencies.
- npm production dependency audit: 1 high and 1 moderate finding remain.
- Packaged backend started with the `prod` profile and returned readiness `UP` against PostgreSQL 16.16.
- Docker/Compose: not locally validated because Docker is unavailable.

## Launch gate

Do not describe or operate this system as production-ready until the frontend advisory is resolved, production containers and deployment are validated, rate limiting and resume-data protections are implemented, AI quality is measured, and backup/recovery plus monitoring/alerting procedures have been exercised.
