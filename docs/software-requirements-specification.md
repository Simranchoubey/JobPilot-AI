# JobPilot AI software requirements specification

## Purpose and scope

JobPilot AI collects public job listings and gives candidates tools to inspect
job fit, evaluate suspicious listings, and manage an application pipeline. The
system consists of a Next.js web client, a Spring Boot API, a FastAPI AI service,
and PostgreSQL with Flyway-managed schema changes.

## Actors

- **Candidate**: registers, manages candidate data, searches listings, and
  tracks applications.
- **Administrator**: monitors ingestion and platform operations, controls
  configured sources, and reviews suspicious listings.
- **Job source**: a public Greenhouse, Lever, or Ashby board consumed by a
  configured connector.
- **AI service**: internal service called by the backend with a shared service
  token.

## Functional requirements

| ID | Requirement |
|---|---|
| FR-01 | A candidate can register and authenticate with secure cookies, rotate a refresh session, and log out. |
| FR-02 | The API enforces candidate ownership and administrator roles for protected operations. |
| FR-03 | The platform imports supported public job boards, attributes source records, and avoids duplicate canonical jobs. |
| FR-04 | A candidate can search and filter job listings and inspect source and application links. |
| FR-05 | Matching and skill-gap responses expose scores, evidence, and unknown eligibility rather than inventing facts. |
| FR-06 | Suspicious-job assessments return a score, level, signals, evidence, action, and timestamp. AI output alone cannot establish fraud. |
| FR-07 | Candidates can save a job and track an application through supported statuses, notes, dates, history, and outcomes. Marking `APPLIED` requires explicit candidate confirmation after applying externally. |
| FR-08 | Administrators can view real database metrics, control supported sources, trigger permitted ingestion, inspect logs, and mark jobs for review. |
| FR-09 | Sensitive administrator actions and API errors are recorded without request or response bodies. |
| FR-10 | Database changes are versioned, validated, and applied through Flyway. |

## Non-functional requirements

- **Security**: deny by default, cookie-based authentication, CSRF checks on
  mutations, strict CORS origins, parameterized SQL, internal AI token, and
  bounded resume parsing.
- **Privacy**: do not expose credentials in client JavaScript or logs. Resume
  files contain personal data and require private, access-controlled storage.
- **Explainability**: risk and matching results identify evidence and state
  when verification is unavailable.
- **Reliability**: health checks distinguish application liveness from database
  readiness; ingestion errors remain inspectable.
- **Maintainability**: Maven/JUnit, pytest, Playwright, and Flyway checks run in
  CI against declared service versions.
- **Deployment**: containers run as non-root users; only the HTTPS proxy binds
  public ports in the provided Compose deployment.

## Constraints and known gaps

- Listing discovery, application tracking, and administrator metrics connect to
  the backend; some other frontend workspaces still use local preview data.
- The resume page is a local preview and is not connected to the internal AI
  upload endpoint.
- Current AI tests are deterministic fixtures, not a representative labeled
  evaluation corpus with measured precision, recall, or parsing accuracy.
- The Compose deployment is single-host. Rate limiting, centralized secret
  management, encrypted object storage, and a production cloud deployment
  remain operational requirements.
