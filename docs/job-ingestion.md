# Job ingestion

The backend fetches public job postings from Greenhouse, Lever, and Ashby. It uses each provider's documented job-board API and does not crawl career pages or protected sites.

## Configure a company

Add one enabled `job_sources` row per company board. `name` is the canonical company name stored on imported jobs, and `board_identifier` is the provider's board token or site name.

```sql
INSERT INTO job_sources (code, name, source_type, board_identifier, sync_interval_minutes)
VALUES ('gh-acme', 'Acme Corp', 'GREENHOUSE', 'acme', 60);

INSERT INTO job_sources (code, name, source_type, board_identifier, sync_interval_minutes)
VALUES ('lever-example', 'Example Inc', 'LEVER', 'example', 60);

INSERT INTO job_sources (code, name, source_type, board_identifier, sync_interval_minutes, config)
VALUES ('ashby-sample', 'Sample Co', 'ASHBY', 'SampleCo', 60, '{}'::jsonb);
```

For Lever's EU API, set `config` to `'{"region":"eu"}'::jsonb`. The source must have a supported `source_type` and a non-null `board_identifier` to be ingested.

## Run settings

The scheduler starts after one minute and polls enabled sources every 15 minutes by default. Change these environment variables to adjust it:

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `JOB_INGESTION_SCHEDULER_ENABLED` | `true` | Enable or disable scheduled ingestion |
| `JOB_INGESTION_INITIAL_DELAY` | `PT1M` | Delay before the first run |
| `JOB_INGESTION_FIXED_DELAY` | `PT15M` | Delay after a run completes |
| `JOB_INGESTION_REQUEST_INTERVAL` | `PT0.25S` | Minimum time between requests per connector |
| `JOB_INGESTION_CONNECT_TIMEOUT` | `PT3S` | HTTP connection timeout |
| `JOB_INGESTION_READ_TIMEOUT` | `PT10S` | HTTP response timeout |

GET requests retry up to two times after the first attempt for network failures, HTTP 429 responses, and server errors. A numeric `Retry-After` header is honored up to 30 seconds. Each run writes counts and status to `ingestion_logs`. Canonical jobs deduplicate by normalized title, company, and location; source IDs and exact application URLs remain in `source_job_links`.

## Public endpoints

- Greenhouse: `GET https://boards-api.greenhouse.io/v1/boards/{board_token}/jobs?content=true`
- Lever: `GET https://api.lever.co/v0/postings/{site}?mode=json&skip={offset}&limit=100`
- Ashby: `GET https://api.ashbyhq.com/posting-api/job-board/{job_board_name}?includeCompensation=true`

Greenhouse and Ashby return their public board listings in one response. Lever uses its documented `skip` and `limit` parameters. Ashby's `publishedAt` populates `posted_at`; Greenhouse and Lever's documented list responses do not include a posting date, so their `posted_at` remains null. Other absent fields remain unknown or null rather than being inferred.

## Tests

Connector tests use fixed JSON fixtures and mock HTTP responses. The PostgreSQL integration test is enabled when `JOBPILOT_TEST_DB_URL` is set and should use a disposable PostgreSQL database:

```bash
cd backend
JOBPILOT_TEST_DB_URL=jdbc:postgresql://localhost:5432/jobpilot_test \
JOBPILOT_TEST_DB_USER=jobpilot JOBPILOT_TEST_DB_PASSWORD=... \
mvn -Dtest=JobSourceConnectorTest,JobIngestionPostgresIntegrationTest test
```