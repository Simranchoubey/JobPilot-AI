-- Job sources, canonical jobs, multi-source links, job skills, and ingestion logs.

CREATE TABLE job_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(150) NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    board_identifier VARCHAR(200),
    base_url TEXT,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sync_interval_minutes INTEGER,
    last_synced_at TIMESTAMPTZ,
    config JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_sources_code UNIQUE (code),
    CONSTRAINT chk_job_sources_type
        CHECK (source_type IN ('GREENHOUSE', 'LEVER', 'ASHBY', 'CAREER_PAGE', 'PUBLIC_API', 'USER_SUBMITTED', 'MANUAL')),
    CONSTRAINT chk_job_sources_sync_interval
        CHECK (sync_interval_minutes IS NULL OR sync_interval_minutes >= 15)
);

CREATE UNIQUE INDEX uq_job_sources_type_board
    ON job_sources (source_type, LOWER(board_identifier))
    WHERE board_identifier IS NOT NULL;
CREATE INDEX idx_job_sources_enabled ON job_sources (is_enabled, source_type);

CREATE TRIGGER trg_job_sources_updated_at
    BEFORE UPDATE ON job_sources
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(300) NOT NULL,
    company_name VARCHAR(200) NOT NULL,
    company_domain VARCHAR(255),
    location_text VARCHAR(250),
    location_city VARCHAR(120),
    location_country VARCHAR(120),
    work_mode VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    employment_type VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    experience_level VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    min_experience_years NUMERIC(4, 1),
    max_experience_years NUMERIC(4, 1),
    salary_min NUMERIC(14, 2),
    salary_max NUMERIC(14, 2),
    salary_currency CHAR(3),
    salary_period VARCHAR(16),
    description_text TEXT NOT NULL,
    canonical_apply_url TEXT NOT NULL,
    primary_source_id UUID,
    submitted_by_user_id UUID,
    content_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    posted_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    search_vector TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('english', COALESCE(title, '')), 'A') ||
        setweight(to_tsvector('english', COALESCE(company_name, '')), 'B') ||
        setweight(to_tsvector('english', COALESCE(location_text, '')), 'C') ||
        setweight(to_tsvector('english', COALESCE(description_text, '')), 'D')
    ) STORED,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_jobs_primary_source
        FOREIGN KEY (primary_source_id) REFERENCES job_sources (id) ON DELETE SET NULL,
    CONSTRAINT fk_jobs_submitted_by_user
        FOREIGN KEY (submitted_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_jobs_work_mode
        CHECK (work_mode IN ('ONSITE', 'HYBRID', 'REMOTE', 'UNKNOWN')),
    CONSTRAINT chk_jobs_employment_type
        CHECK (employment_type IN ('FULL_TIME', 'PART_TIME', 'INTERNSHIP', 'CONTRACT', 'FELLOWSHIP', 'UNKNOWN')),
    CONSTRAINT chk_jobs_experience_level
        CHECK (experience_level IN ('INTERN', 'ENTRY', 'MID', 'SENIOR', 'LEAD', 'UNKNOWN')),
    CONSTRAINT chk_jobs_experience_range
        CHECK (
            (min_experience_years IS NULL OR min_experience_years >= 0) AND
            (max_experience_years IS NULL OR max_experience_years >= 0) AND
            (min_experience_years IS NULL OR max_experience_years IS NULL OR max_experience_years >= min_experience_years)
        ),
    CONSTRAINT chk_jobs_salary_range
        CHECK (
            (salary_min IS NULL OR salary_min >= 0) AND
            (salary_max IS NULL OR salary_max >= 0) AND
            (salary_min IS NULL OR salary_max IS NULL OR salary_max >= salary_min)
        ),
    CONSTRAINT chk_jobs_salary_period
        CHECK (salary_period IS NULL OR salary_period IN ('HOURLY', 'MONTHLY', 'YEARLY')),
    CONSTRAINT chk_jobs_status
        CHECK (status IN ('ACTIVE', 'CLOSED', 'EXPIRED', 'FLAGGED', 'ARCHIVED'))
);

-- Prevents duplicate active canonical jobs while keeping closed/archived history.
CREATE UNIQUE INDEX uq_jobs_active_fingerprint
    ON jobs (content_fingerprint)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_jobs_search_vector ON jobs USING GIN (search_vector);
CREATE INDEX idx_jobs_status_posted_at ON jobs (status, posted_at DESC NULLS LAST);
CREATE INDEX idx_jobs_filter_facets ON jobs (status, work_mode, employment_type, experience_level);
CREATE INDEX idx_jobs_company_lower ON jobs (LOWER(company_name));
CREATE INDEX idx_jobs_location_lower ON jobs (LOWER(location_country), LOWER(location_city));
CREATE INDEX idx_jobs_primary_source ON jobs (primary_source_id);
CREATE INDEX idx_jobs_submitted_by ON jobs (submitted_by_user_id) WHERE submitted_by_user_id IS NOT NULL;
CREATE INDEX idx_jobs_salary_filter ON jobs (salary_currency, salary_min, salary_max) WHERE status = 'ACTIVE';

CREATE TRIGGER trg_jobs_updated_at
    BEFORE UPDATE ON jobs
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE source_job_links (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL,
    job_source_id UUID NOT NULL,
    external_job_id VARCHAR(255) NOT NULL,
    external_url TEXT NOT NULL,
    canonical_url TEXT NOT NULL,
    apply_url TEXT NOT NULL,
    source_attribution VARCHAR(250) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_by_user_id UUID,
    raw_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    first_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_source_job_links_external UNIQUE (job_source_id, external_job_id),
    CONSTRAINT uq_source_job_links_canonical_url UNIQUE (job_source_id, canonical_url),
    CONSTRAINT fk_source_job_links_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_source_job_links_source
        FOREIGN KEY (job_source_id) REFERENCES job_sources (id) ON DELETE RESTRICT,
    CONSTRAINT fk_source_job_links_submitted_by
        FOREIGN KEY (submitted_by_user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX uq_source_job_links_primary_per_job
    ON source_job_links (job_id)
    WHERE is_primary = TRUE;
CREATE INDEX idx_source_job_links_job ON source_job_links (job_id);
CREATE INDEX idx_source_job_links_source_seen ON source_job_links (job_source_id, last_seen_at DESC);

CREATE TRIGGER trg_source_job_links_updated_at
    BEFORE UPDATE ON source_job_links
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE job_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL,
    skill_id UUID NOT NULL,
    requirement_level VARCHAR(32) NOT NULL DEFAULT 'REQUIRED',
    source VARCHAR(32) NOT NULL DEFAULT 'EXTRACTED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_skills_pair UNIQUE (job_id, skill_id),
    CONSTRAINT fk_job_skills_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_skills_skill
        FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE RESTRICT,
    CONSTRAINT chk_job_skills_requirement
        CHECK (requirement_level IN ('REQUIRED', 'PREFERRED', 'NICE_TO_HAVE')),
    CONSTRAINT chk_job_skills_source
        CHECK (source IN ('EXTRACTED', 'SOURCE_TAG', 'ADMIN_VERIFIED'))
);

CREATE INDEX idx_job_skills_skill_req ON job_skills (skill_id, requirement_level);

CREATE TRIGGER trg_job_skills_updated_at
    BEFORE UPDATE ON job_skills
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE ingestion_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_source_id UUID NOT NULL,
    triggered_by_user_id UUID,
    trigger_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    finished_at TIMESTAMPTZ,
    fetched_count INTEGER NOT NULL DEFAULT 0,
    created_count INTEGER NOT NULL DEFAULT 0,
    updated_count INTEGER NOT NULL DEFAULT 0,
    duplicate_count INTEGER NOT NULL DEFAULT 0,
    error_count INTEGER NOT NULL DEFAULT 0,
    error_summary TEXT,
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_ingestion_logs_source
        FOREIGN KEY (job_source_id) REFERENCES job_sources (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ingestion_logs_triggered_by
        FOREIGN KEY (triggered_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_ingestion_logs_trigger
        CHECK (trigger_type IN ('SCHEDULED', 'MANUAL_ADMIN', 'RETRY', 'USER_SUBMISSION')),
    CONSTRAINT chk_ingestion_logs_status
        CHECK (status IN ('STARTED', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    CONSTRAINT chk_ingestion_logs_times
        CHECK (finished_at IS NULL OR finished_at >= started_at),
    CONSTRAINT chk_ingestion_logs_counts
        CHECK (
            fetched_count >= 0 AND
            created_count >= 0 AND
            updated_count >= 0 AND
            duplicate_count >= 0 AND
            error_count >= 0
        )
);

CREATE INDEX idx_ingestion_logs_source_started ON ingestion_logs (job_source_id, started_at DESC);
CREATE INDEX idx_ingestion_logs_status_started ON ingestion_logs (status, started_at DESC);

CREATE TRIGGER trg_ingestion_logs_updated_at
    BEFORE UPDATE ON ingestion_logs
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
