ALTER TABLE jobs
    ADD COLUMN first_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN normalized_company_name VARCHAR(200),
    ADD COLUMN normalized_title VARCHAR(300),
    ADD COLUMN normalized_location VARCHAR(250),
    ADD COLUMN canonical_identifier VARCHAR(64),
    ADD COLUMN possible_duplicate_of UUID;

UPDATE jobs
SET first_seen_at = created_at,
    normalized_company_name = TRIM(REGEXP_REPLACE(
        TRIM(REGEXP_REPLACE(LOWER(REGEXP_REPLACE(company_name, '&', ' and ', 'g')),
                            '[^[:alnum:]]+', ' ', 'g')),
        ' (inc|incorporated|corp|corporation|llc|ltd|limited|plc)$', '')),
    normalized_title = TRIM(REGEXP_REPLACE(LOWER(title), '[^[:alnum:]]+', ' ', 'g')),
    normalized_location = TRIM(REGEXP_REPLACE(
        LOWER(COALESCE(location_text, '')), '[^[:alnum:]]+', ' ', 'g'));

ALTER TABLE jobs
    ALTER COLUMN normalized_company_name SET NOT NULL,
    ALTER COLUMN normalized_title SET NOT NULL,
    ALTER COLUMN normalized_location SET NOT NULL,
    ADD CONSTRAINT fk_jobs_possible_duplicate
        FOREIGN KEY (possible_duplicate_of) REFERENCES jobs (id) ON DELETE SET NULL;

ALTER TABLE jobs DROP CONSTRAINT chk_jobs_status;
ALTER TABLE jobs
    ADD CONSTRAINT chk_jobs_status
        CHECK (status IN ('ACTIVE', 'CLOSED', 'EXPIRED', 'FLAGGED', 'ARCHIVED', 'NEEDS_REVIEW'));

ALTER TABLE ingestion_logs
    ADD COLUMN review_required_count INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_ingestion_logs_review_required_count CHECK (review_required_count >= 0);

DROP INDEX uq_jobs_active_fingerprint;

CREATE INDEX idx_jobs_canonical_apply_url
    ON jobs (canonical_apply_url)
    WHERE status IN ('ACTIVE', 'NEEDS_REVIEW', 'EXPIRED');
CREATE INDEX idx_jobs_canonical_identifier
    ON jobs (canonical_identifier)
    WHERE canonical_identifier IS NOT NULL;
CREATE INDEX idx_jobs_company_status_seen
    ON jobs (normalized_company_name, status, last_seen_at DESC);
CREATE INDEX idx_jobs_possible_duplicate
    ON jobs (possible_duplicate_of)
    WHERE possible_duplicate_of IS NOT NULL;
CREATE INDEX idx_jobs_active_expiration
    ON jobs (expires_at)
    WHERE status = 'ACTIVE' AND expires_at IS NOT NULL;
CREATE INDEX idx_jobs_active_last_seen
    ON jobs (last_seen_at)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_source_job_links_exact_source_id
    ON source_job_links (job_source_id, external_job_id)
    INCLUDE (job_id);
