ALTER TABLE job_matches
    ADD COLUMN eligibility_score NUMERIC(5, 2),
    ADD COLUMN preference_score NUMERIC(5, 2),
    ADD COLUMN eligibility_status VARCHAR(32) NOT NULL DEFAULT 'NEEDS_REVIEW',
    ADD COLUMN recompute_pending BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_job_matches_eligibility_score
        CHECK (eligibility_score IS NULL OR (eligibility_score >= 0 AND eligibility_score <= 100)),
    ADD CONSTRAINT chk_job_matches_preference_score
        CHECK (preference_score IS NULL OR (preference_score >= 0 AND preference_score <= 100)),
    ADD CONSTRAINT chk_job_matches_eligibility_status
        CHECK (eligibility_status IN ('ELIGIBLE', 'INELIGIBLE', 'NEEDS_REVIEW'));

CREATE TABLE match_recompute_queue (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_id UUID NOT NULL,
    job_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    queued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_match_recompute_queue PRIMARY KEY (id),
    CONSTRAINT uq_match_recompute_queue_pair UNIQUE (user_id, resume_id, job_id),
    CONSTRAINT fk_match_recompute_queue_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_match_recompute_queue_resume
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_match_recompute_queue_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT chk_match_recompute_queue_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'FAILED')),
    CONSTRAINT chk_match_recompute_queue_attempts
        CHECK (attempts >= 0)
);

CREATE INDEX idx_match_recompute_queue_pending
    ON match_recompute_queue (queued_at)
    WHERE status = 'PENDING';

CREATE TRIGGER trg_match_recompute_queue_updated_at
    BEFORE UPDATE ON match_recompute_queue
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE OR REPLACE FUNCTION queue_matches_for_resume()
RETURNS TRIGGER AS $$
DECLARE
    target_resume_id UUID;
    target_user_id UUID;
BEGIN
    target_resume_id := COALESCE(NEW.id, OLD.id);
    SELECT user_id INTO target_user_id FROM resumes WHERE id = target_resume_id;
    IF target_user_id IS NULL THEN
        RETURN NULL;
    END IF;

    INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
    SELECT target_user_id, target_resume_id, j.id
    FROM jobs j
    WHERE j.status IN ('ACTIVE', 'NEEDS_REVIEW')
      AND EXISTS (
          SELECT 1 FROM resumes r
          WHERE r.id = target_resume_id AND r.parse_status = 'PARSED'
      )
    ON CONFLICT (user_id, resume_id, job_id)
    DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();

    UPDATE job_matches
    SET recompute_pending = TRUE
    WHERE resume_id = target_resume_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_resume_matches_after_insert
    AFTER INSERT ON resumes
    FOR EACH ROW WHEN (NEW.parse_status = 'PARSED')
    EXECUTE FUNCTION queue_matches_for_resume();

CREATE TRIGGER trg_resume_matches_after_change
    AFTER UPDATE OF extracted_text, parsed_data, parse_status ON resumes
    FOR EACH ROW
    WHEN (
        OLD.extracted_text IS DISTINCT FROM NEW.extracted_text
        OR OLD.parsed_data IS DISTINCT FROM NEW.parsed_data
        OR OLD.parse_status IS DISTINCT FROM NEW.parse_status
    )
    EXECUTE FUNCTION queue_matches_for_resume();

CREATE OR REPLACE FUNCTION queue_matches_for_job()
RETURNS TRIGGER AS $$
DECLARE
    target_job_id UUID;
BEGIN
    target_job_id := COALESCE(NEW.id, OLD.id);
    INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
    SELECT r.user_id, r.id, target_job_id
    FROM resumes r
    WHERE r.parse_status = 'PARSED'
      AND r.is_primary = TRUE
      AND EXISTS (
          SELECT 1 FROM jobs j
          WHERE j.id = target_job_id AND j.status IN ('ACTIVE', 'NEEDS_REVIEW')
      )
    ON CONFLICT (user_id, resume_id, job_id)
    DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();

    UPDATE job_matches
    SET recompute_pending = TRUE
    WHERE job_id = target_job_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_job_matches_after_insert
    AFTER INSERT ON jobs
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_job();

CREATE TRIGGER trg_job_matches_after_change
    AFTER UPDATE OF title, description_text, location_text, work_mode,
        employment_type, experience_level, min_experience_years,
        salary_min, salary_currency, company_name, metadata ON jobs
    FOR EACH ROW
    WHEN (
        OLD.title IS DISTINCT FROM NEW.title
        OR OLD.description_text IS DISTINCT FROM NEW.description_text
        OR OLD.location_text IS DISTINCT FROM NEW.location_text
        OR OLD.work_mode IS DISTINCT FROM NEW.work_mode
        OR OLD.employment_type IS DISTINCT FROM NEW.employment_type
        OR OLD.experience_level IS DISTINCT FROM NEW.experience_level
        OR OLD.min_experience_years IS DISTINCT FROM NEW.min_experience_years
        OR OLD.salary_min IS DISTINCT FROM NEW.salary_min
        OR OLD.salary_currency IS DISTINCT FROM NEW.salary_currency
        OR OLD.company_name IS DISTINCT FROM NEW.company_name
        OR OLD.metadata IS DISTINCT FROM NEW.metadata
    )
    EXECUTE FUNCTION queue_matches_for_job();

CREATE OR REPLACE FUNCTION queue_matches_for_user()
RETURNS TRIGGER AS $$
DECLARE
    target_user_id UUID;
BEGIN
    target_user_id := COALESCE(NEW.user_id, OLD.user_id);
    INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
    SELECT m.user_id, m.resume_id, m.job_id
    FROM job_matches m
    WHERE m.user_id = target_user_id
    ON CONFLICT (user_id, resume_id, job_id)
    DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();

    UPDATE job_matches SET recompute_pending = TRUE WHERE user_id = target_user_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_preferences_matches_after_change
    AFTER INSERT OR UPDATE ON job_preferences
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_user();

CREATE TRIGGER trg_profile_matches_after_change
    AFTER INSERT OR UPDATE ON candidate_profiles
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_user();

CREATE OR REPLACE FUNCTION queue_matches_for_resume_skill()
RETURNS TRIGGER AS $$
DECLARE
    target_resume_id UUID;
    target_user_id UUID;
BEGIN
    target_resume_id := COALESCE(NEW.resume_id, OLD.resume_id);
    SELECT user_id INTO target_user_id FROM resumes WHERE id = target_resume_id;
    IF target_user_id IS NOT NULL THEN
        INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
        SELECT target_user_id, target_resume_id, m.job_id
        FROM job_matches m
        WHERE m.resume_id = target_resume_id
        ON CONFLICT (user_id, resume_id, job_id)
        DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();
        UPDATE job_matches SET recompute_pending = TRUE WHERE resume_id = target_resume_id;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_resume_skill_matches_after_change
    AFTER INSERT OR UPDATE OR DELETE ON resume_skills
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_resume_skill();

CREATE OR REPLACE FUNCTION queue_matches_for_job_skill()
RETURNS TRIGGER AS $$
DECLARE
    target_job_id UUID;
BEGIN
    target_job_id := COALESCE(NEW.job_id, OLD.job_id);
    INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
    SELECT m.user_id, m.resume_id, target_job_id
    FROM job_matches m
    WHERE m.job_id = target_job_id
    ON CONFLICT (user_id, resume_id, job_id)
    DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();
    UPDATE job_matches SET recompute_pending = TRUE WHERE job_id = target_job_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_job_skill_matches_after_change
    AFTER INSERT OR UPDATE OR DELETE ON job_skills
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_job_skill();

CREATE OR REPLACE FUNCTION queue_matches_for_candidate_skill()
RETURNS TRIGGER AS $$
DECLARE
    target_user_id UUID;
BEGIN
    target_user_id := COALESCE(NEW.user_id, OLD.user_id);
    INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
    SELECT m.user_id, m.resume_id, m.job_id
    FROM job_matches m
    WHERE m.user_id = target_user_id
    ON CONFLICT (user_id, resume_id, job_id)
    DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();
    UPDATE job_matches SET recompute_pending = TRUE WHERE user_id = target_user_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_candidate_skill_matches_after_change
    AFTER INSERT OR UPDATE OR DELETE ON candidate_skills
    FOR EACH ROW
    EXECUTE FUNCTION queue_matches_for_candidate_skill();

UPDATE job_matches SET recompute_pending = TRUE;
INSERT INTO match_recompute_queue (user_id, resume_id, job_id)
SELECT user_id, resume_id, job_id FROM job_matches
ON CONFLICT (user_id, resume_id, job_id)
DO UPDATE SET status = 'PENDING', attempts = 0, last_error = NULL, queued_at = NOW();
