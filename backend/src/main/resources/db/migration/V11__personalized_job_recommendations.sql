CREATE TABLE recommendation_catalog_revision (
    id UUID PRIMARY KEY,
    revision BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_recommendation_catalog_revision_id
        CHECK (id = '00000000-0000-4000-8000-000000000001'),
    CONSTRAINT chk_recommendation_catalog_revision_value CHECK (revision >= 0)
);

INSERT INTO recommendation_catalog_revision (id, revision)
VALUES ('00000000-0000-4000-8000-000000000001', 0);

CREATE TABLE recommendation_cache_state (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT 'epoch'::timestamptz,
    catalog_revision BIGINT NOT NULL DEFAULT -1,
    item_count INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT fk_recommendation_cache_state_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_recommendation_cache_item_count CHECK (item_count >= 0)
);

CREATE TABLE job_recommendation_cache_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    job_id UUID NOT NULL,
    ranking_position INTEGER NOT NULL,
    score NUMERIC(5, 2) NOT NULL,
    explanation TEXT NOT NULL,
    score_breakdown JSONB NOT NULL DEFAULT '[]'::jsonb,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_recommendation_cache_job UNIQUE (user_id, job_id),
    CONSTRAINT uq_job_recommendation_cache_position UNIQUE (user_id, ranking_position),
    CONSTRAINT fk_job_recommendation_cache_state
        FOREIGN KEY (user_id) REFERENCES recommendation_cache_state (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_job_recommendation_cache_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT chk_job_recommendation_cache_position CHECK (ranking_position > 0),
    CONSTRAINT chk_job_recommendation_cache_score CHECK (score >= 0 AND score <= 100)
);

CREATE INDEX idx_job_recommendation_cache_rank
    ON job_recommendation_cache_entries (user_id, ranking_position);

CREATE OR REPLACE FUNCTION invalidate_user_recommendation_cache()
RETURNS TRIGGER AS $$
DECLARE
    target_user_id UUID;
BEGIN
    target_user_id := COALESCE(NEW.user_id, OLD.user_id);
    UPDATE recommendation_cache_state
    SET generated_at = 'epoch'::timestamptz
    WHERE user_id = target_user_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION invalidate_recommendation_catalog()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE recommendation_catalog_revision
    SET revision = revision + 1
    WHERE id = '00000000-0000-4000-8000-000000000001';
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_recommendations_after_profile_change
    AFTER INSERT OR UPDATE OR DELETE ON candidate_profiles
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_preferences_change
    AFTER INSERT OR UPDATE OR DELETE ON job_preferences
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_candidate_skill_change
    AFTER INSERT OR UPDATE OR DELETE ON candidate_skills
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_resume_change
    AFTER INSERT OR UPDATE OR DELETE ON resumes
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_resume_skill_change
    AFTER INSERT OR UPDATE OR DELETE ON resume_skills
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_saved_job_change
    AFTER INSERT OR UPDATE OR DELETE ON saved_jobs
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_application_change
    AFTER INSERT OR UPDATE OR DELETE ON applications
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_match_change
    AFTER INSERT OR UPDATE OR DELETE ON job_matches
    FOR EACH ROW EXECUTE FUNCTION invalidate_user_recommendation_cache();

CREATE TRIGGER trg_recommendations_after_job_change
    AFTER INSERT OR UPDATE OR DELETE ON jobs
    FOR EACH ROW EXECUTE FUNCTION invalidate_recommendation_catalog();

CREATE TRIGGER trg_recommendations_after_job_skill_change
    AFTER INSERT OR UPDATE OR DELETE ON job_skills
    FOR EACH ROW EXECUTE FUNCTION invalidate_recommendation_catalog();

CREATE TRIGGER trg_recommendations_after_skill_change
    AFTER INSERT OR UPDATE OR DELETE ON skills
    FOR EACH ROW EXECUTE FUNCTION invalidate_recommendation_catalog();
