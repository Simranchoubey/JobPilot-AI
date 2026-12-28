# Administrator dashboard

The admin dashboard reads operational counts from PostgreSQL. It does not substitute sample values when the database has no records. An empty table produces zero counts and an empty-state message.

## Dashboard metrics

- Registered users excludes accounts marked `DELETED`; active users counts `ACTIVE` accounts.
- Active and expired jobs use the current `jobs.status`.
- New jobs counts rows created in the previous 24 hours.
- Duplicate records sums `ingestion_logs.duplicate_count`.
- Ingestion failures counts `FAILED` and `PARTIAL` runs in the previous 30 days.
- Suspicious reports counts `HIGH` and `NEEDS_REVIEW` risk assessments; pending reviews counts assessments with `UNREVIEWED`.
- API errors counts recorded 4xx and 5xx responses from the previous 24 hours.
- Platform usage reports current saved-job, application, and resume totals, plus account registrations for the previous 30 days.
- Charts use stored ingestion logs for per-day counts and source-job links for jobs collected by source.

Connector health comes from the latest stored ingestion log. Disabled sources show `PAUSED`; a source with no run shows `UNKNOWN`; a running job shows `RUNNING`; successful runs show `HEALTHY`; partial or failed runs show `DEGRADED`.

## Admin API

All `/api/admin/**` routes require the `ADMIN` role in Spring Security. Admin controllers also apply method-level role checks. Mutating operations validate request fields and write an audit event with the admin identity.

| Method | Route | Purpose |
|---|---|---|
| `GET` | `/api/admin/dashboard` | Read live metrics, sources, daily activity, recent ingestion logs, API errors, and audit events |
| `GET` | `/api/admin/ingestion-logs?limit=50` | Read up to 200 stored ingestion runs |
| `GET` | `/api/admin/api-errors?limit=50` | Read up to 200 recorded API error responses |
| `GET` | `/api/admin/audit-log` | Read the most recent 100 administrator actions |
| `PATCH` | `/api/admin/sources/{sourceId}` | Enable or disable a configured source |
| `POST` | `/api/admin/sources/{sourceId}/ingestions` | Queue an ingestion run for an enabled source with a registered connector |
| `POST` | `/api/admin/jobs/{jobId}/mark-for-review` | Move an eligible job to `NEEDS_REVIEW` with a required note |
| `GET`, `POST`, `PATCH` | `/api/admin/job-risk-assessments/**` | Assess suspicious listings and record a human review decision |

Manual ingestion supports registered Greenhouse, Lever, and Ashby connectors. The source must be enabled. A queued run stores the requesting admin and returns its ingestion-log ID.

The backend records API error method, path, status, timestamp, and authenticated user when available. It does not store request or response bodies. The `V14` migration adds `api_error_logs` and `admin_audit_logs`; earlier API failures are not backfilled.

## Audited actions

The audit log records source enable/disable changes, manual ingestion requests, jobs marked for review, risk assessments, and risk review decisions. Audit rows include the actor email snapshot, action, entity, timestamp, and operation details. The audit API and dashboard are admin-only.
