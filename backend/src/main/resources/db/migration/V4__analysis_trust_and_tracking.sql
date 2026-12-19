-- Matching, skill gaps, eligibility, resume suggestions, trust assessments,
-- saved jobs, application tracking, and notifications.

CREATE TABLE job_matches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_id UUID NOT NULL,
    job_id UUID NOT NULL,
    overall_score NUMERIC(5, 2) NOT NULL,
    semantic_score NUMERIC(5, 2),
    skill_score NUMERIC(5, 2),
    experience_score NUMERIC(5, 2),
    score_breakdown JSONB NOT NULL DEFAULT '{}'::jsonb,
    model_version VARCHAR(100),
    computed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_matches_user_resume_job UNIQUE (user_id, resume_id, job_id),
    CONSTRAINT fk_job_matches_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_matches_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_job_matches_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT chk_job_matches_overall_score
        CHECK (overall_score >= 0 AND overall_score <= 100),
    CONSTRAINT chk_job_matches_semantic_score
        CHECK (semantic_score IS NULL OR (semantic_score >= 0 AND semantic_score <= 100)),
    CONSTRAINT chk_job_matches_skill_score
        CHECK (skill_score IS NULL OR (skill_score >= 0 AND skill_score <= 100)),
    CONSTRAINT chk_job_matches_experience_score
        CHECK (experience_score IS NULL OR (experience_score >= 0 AND experience_score <= 100))
);

CREATE INDEX idx_job_matches_user_score ON job_matches (user_id, overall_score DESC);
CREATE INDEX idx_job_matches_job ON job_matches (job_id);

CREATE TRIGGER trg_job_matches_updated_at
    BEFORE UPDATE ON job_matches
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE skill_gap_analyses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_id UUID NOT NULL,
    job_id UUID NOT NULL,
    match_id UUID,
    matched_skills JSONB NOT NULL DEFAULT '[]'::jsonb,
    missing_required_skills JSONB NOT NULL DEFAULT '[]'::jsonb,
    missing_preferred_skills JSONB NOT NULL DEFAULT '[]'::jsonb,
    learning_recommendations JSONB NOT NULL DEFAULT '[]'::jsonb,
    summary TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_skill_gap_user_resume_job UNIQUE (user_id, resume_id, job_id),
    CONSTRAINT fk_skill_gap_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_gap_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_gap_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_gap_match
        FOREIGN KEY (match_id) REFERENCES job_matches (id) ON DELETE SET NULL
);

CREATE INDEX idx_skill_gap_user_job ON skill_gap_analyses (user_id, job_id);

CREATE TRIGGER trg_skill_gap_analyses_updated_at
    BEFORE UPDATE ON skill_gap_analyses
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE eligibility_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    job_id UUID NOT NULL,
    resume_id UUID,
    verdict VARCHAR(32) NOT NULL,
    confidence NUMERIC(4, 3),
    criteria_checks JSONB NOT NULL DEFAULT '[]'::jsonb,
    summary TEXT,
    evaluated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_eligibility_user_job UNIQUE (user_id, job_id),
    CONSTRAINT fk_eligibility_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_eligibility_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_eligibility_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE SET NULL (resume_id),
    CONSTRAINT chk_eligibility_verdict
        CHECK (verdict IN ('ELIGIBLE', 'PARTIALLY_ELIGIBLE', 'INELIGIBLE', 'NEEDS_REVIEW')),
    CONSTRAINT chk_eligibility_confidence
        CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
);

CREATE INDEX idx_eligibility_user_verdict ON eligibility_results (user_id, verdict);
CREATE INDEX idx_eligibility_job ON eligibility_results (job_id);

CREATE TRIGGER trg_eligibility_results_updated_at
    BEFORE UPDATE ON eligibility_results
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE resume_suggestions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_id UUID NOT NULL,
    job_id UUID,
    suggestion_type VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    target_section VARCHAR(120),
    original_text TEXT,
    suggested_text TEXT NOT NULL,
    rationale TEXT,
    provider_name VARCHAR(64),
    model_name VARCHAR(120),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_resume_suggestions_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_suggestions_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_suggestions_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE SET NULL,
    CONSTRAINT chk_resume_suggestions_type
        CHECK (suggestion_type IN ('BULLET_REWRITE', 'SUMMARY', 'KEYWORD_ADDITION', 'FORMATTING', 'ATS_CHECK', 'SECTION_ORDER')),
    CONSTRAINT chk_resume_suggestions_status
        CHECK (status IN ('OPEN', 'ACCEPTED', 'DISMISSED', 'APPLIED'))
);

CREATE INDEX idx_resume_suggestions_user_resume ON resume_suggestions (user_id, resume_id, status);
CREATE INDEX idx_resume_suggestions_job ON resume_suggestions (job_id) WHERE job_id IS NOT NULL;

CREATE TRIGGER trg_resume_suggestions_updated_at
    BEFORE UPDATE ON resume_suggestions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE job_risk_assessments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL,
    risk_level VARCHAR(32) NOT NULL,
    risk_score NUMERIC(5, 2) NOT NULL,
    assessment_source VARCHAR(32) NOT NULL DEFAULT 'RULE_ENGINE',
    signals JSONB NOT NULL DEFAULT '[]'::jsonb,
    review_status VARCHAR(32) NOT NULL DEFAULT 'UNREVIEWED',
    reviewed_by_user_id UUID,
    reviewed_at TIMESTAMPTZ,
    notes TEXT,
    assessed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_risk_job UNIQUE (job_id),
    CONSTRAINT fk_job_risk_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_risk_reviewed_by
        FOREIGN KEY (reviewed_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_job_risk_level
        CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_job_risk_score
        CHECK (risk_score >= 0 AND risk_score <= 100),
    CONSTRAINT chk_job_risk_source
        CHECK (assessment_source IN ('RULE_ENGINE', 'HYBRID', 'ADMIN_MANUAL')),
    CONSTRAINT chk_job_risk_review_status
        CHECK (review_status IN ('UNREVIEWED', 'CONFIRMED_SAFE', 'CONFIRMED_SUSPICIOUS', 'DISMISSED'))
);

CREATE INDEX idx_job_risk_level_review ON job_risk_assessments (risk_level, review_status);

CREATE TRIGGER trg_job_risk_assessments_updated_at
    BEFORE UPDATE ON job_risk_assessments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE saved_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    job_id UUID NOT NULL,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_saved_jobs_user_job UNIQUE (user_id, job_id),
    CONSTRAINT fk_saved_jobs_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_saved_jobs_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
);

CREATE INDEX idx_saved_jobs_user_created ON saved_jobs (user_id, created_at DESC);

CREATE TABLE applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    job_id UUID NOT NULL,
    resume_id UUID,
    source_job_link_id UUID,
    status VARCHAR(32) NOT NULL DEFAULT 'SAVED',
    applied_at TIMESTAMPTZ,
    follow_up_at TIMESTAMPTZ,
    external_apply_url TEXT,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_applications_user_job UNIQUE (user_id, job_id),
    -- Supports composite ownership foreign key from application_events.
    CONSTRAINT uq_applications_id_user UNIQUE (id, user_id),
    CONSTRAINT fk_applications_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_applications_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE RESTRICT,
    CONSTRAINT fk_applications_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE SET NULL (resume_id),
    CONSTRAINT fk_applications_source_link
        FOREIGN KEY (source_job_link_id) REFERENCES source_job_links (id) ON DELETE SET NULL,
    CONSTRAINT chk_applications_status
        CHECK (status IN ('SAVED', 'APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN'))
);

CREATE INDEX idx_applications_user_status ON applications (user_id, status, updated_at DESC);
CREATE INDEX idx_applications_follow_up ON applications (follow_up_at) WHERE follow_up_at IS NOT NULL;
CREATE INDEX idx_applications_job ON applications (job_id);

CREATE TRIGGER trg_applications_updated_at
    BEFORE UPDATE ON applications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE application_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    user_id UUID NOT NULL,
    actor_user_id UUID,
    event_type VARCHAR(40) NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_application_events_app_owner
        FOREIGN KEY (application_id, user_id) REFERENCES applications (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_application_events_actor
        FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_application_events_type
        CHECK (event_type IN ('CREATED', 'STATUS_CHANGED', 'INTERVIEW_SCHEDULED', 'NOTE_ADDED', 'FOLLOW_UP_SET', 'REMINDER_SENT', 'RESUME_UPDATED'))
);

CREATE INDEX idx_application_events_app_occurred ON application_events (application_id, occurred_at DESC);
CREATE INDEX idx_application_events_user ON application_events (user_id);

CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    type VARCHAR(40) NOT NULL,
    channel VARCHAR(24) NOT NULL DEFAULT 'IN_APP',
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    related_entity_type VARCHAR(64),
    related_entity_id UUID,
    read_at TIMESTAMPTZ,
    sent_at TIMESTAMPTZ,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_notifications_type
        CHECK (type IN ('JOB_MATCH', 'FOLLOW_UP_REMINDER', 'APPLICATION_UPDATE', 'INGESTION_ALERT', 'RISK_ALERT', 'SYSTEM')),
    CONSTRAINT chk_notifications_channel
        CHECK (channel IN ('IN_APP', 'EMAIL'))
);

CREATE INDEX idx_notifications_user_unread
    ON notifications (user_id, created_at DESC)
    WHERE read_at IS NULL;
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);

CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON notifications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
