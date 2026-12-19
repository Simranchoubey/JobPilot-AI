-- Extend candidate_profiles with academic year and internship availability/duration,
-- and add candidate_skills for profile-level technical skills independent of resumes.

ALTER TABLE candidate_profiles
    ADD COLUMN current_academic_year VARCHAR(32),
    ADD COLUMN internship_available BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN internship_min_duration_months SMALLINT,
    ADD COLUMN internship_max_duration_months SMALLINT;

ALTER TABLE candidate_profiles
    ADD CONSTRAINT chk_candidate_profiles_academic_year
        CHECK (
            current_academic_year IS NULL OR
            current_academic_year IN ('YEAR_1', 'YEAR_2', 'YEAR_3', 'YEAR_4', 'YEAR_5', 'GRADUATED', 'OTHER')
        ),
    ADD CONSTRAINT chk_candidate_profiles_internship_duration
        CHECK (
            (internship_min_duration_months IS NULL OR internship_min_duration_months BETWEEN 1 AND 24) AND
            (internship_max_duration_months IS NULL OR internship_max_duration_months BETWEEN 1 AND 24) AND
            (
                internship_min_duration_months IS NULL OR
                internship_max_duration_months IS NULL OR
                internship_max_duration_months >= internship_min_duration_months
            )
        );

CREATE TABLE candidate_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    skill_id UUID NOT NULL,
    proficiency VARCHAR(32) NOT NULL DEFAULT 'INTERMEDIATE',
    years_experience NUMERIC(4, 1),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_candidate_skills_user_skill UNIQUE (user_id, skill_id),
    CONSTRAINT fk_candidate_skills_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_candidate_skills_skill
        FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE RESTRICT,
    CONSTRAINT chk_candidate_skills_proficiency
        CHECK (proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    CONSTRAINT chk_candidate_skills_years
        CHECK (years_experience IS NULL OR (years_experience >= 0 AND years_experience <= 80))
);

CREATE INDEX idx_candidate_skills_user ON candidate_skills (user_id);
CREATE INDEX idx_candidate_skills_skill ON candidate_skills (skill_id);

CREATE TRIGGER trg_candidate_skills_updated_at
    BEFORE UPDATE ON candidate_skills
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
