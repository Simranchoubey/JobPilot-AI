CREATE TABLE job_link_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submitted_by_user_id UUID NOT NULL,
    job_id UUID,
    original_url TEXT NOT NULL,
    platform VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'AWAITING_USER_DETAILS',
    title VARCHAR(300),
    company_name VARCHAR(200),
    location_text VARCHAR(250),
    description_text TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_job_link_submissions_user
        FOREIGN KEY (submitted_by_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_link_submissions_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE SET NULL,
    CONSTRAINT chk_job_link_submissions_status
        CHECK (status IN ('AWAITING_USER_DETAILS', 'SUBMITTED'))
);

CREATE INDEX idx_job_link_submissions_user_created
    ON job_link_submissions (submitted_by_user_id, created_at DESC);

CREATE TRIGGER trg_job_link_submissions_updated_at
    BEFORE UPDATE ON job_link_submissions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
