-- Identity, candidate profiles, preferences, skills, and resumes.

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(320) NOT NULL,
    password_hash TEXT NOT NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'CANDIDATE',
    account_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_role
        CHECK (role IN ('CANDIDATE', 'ADMIN')),
    CONSTRAINT chk_users_account_status
        CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'PENDING_VERIFICATION', 'DELETED'))
);

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));
CREATE INDEX idx_users_role_status ON users (role, account_status);

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE candidate_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    headline VARCHAR(300),
    phone VARCHAR(40),
    location_city VARCHAR(120),
    location_state VARCHAR(120),
    location_country VARCHAR(120),
    degree_level VARCHAR(64),
    field_of_study VARCHAR(200),
    university VARCHAR(250),
    graduation_year SMALLINT,
    cgpa NUMERIC(4, 2),
    percentage NUMERIC(5, 2),
    experience_years NUMERIC(4, 1) NOT NULL DEFAULT 0,
    work_authorization VARCHAR(120),
    portfolio_url TEXT,
    github_url TEXT,
    linkedin_url TEXT,
    bio TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_candidate_profiles_user UNIQUE (user_id),
    CONSTRAINT fk_candidate_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_candidate_profiles_degree
        CHECK (degree_level IS NULL OR degree_level IN ('HIGH_SCHOOL', 'DIPLOMA', 'BACHELORS', 'MASTERS', 'PHD', 'OTHER')),
    CONSTRAINT chk_candidate_profiles_grad_year
        CHECK (graduation_year IS NULL OR graduation_year BETWEEN 1950 AND 2100),
    CONSTRAINT chk_candidate_profiles_cgpa
        CHECK (cgpa IS NULL OR (cgpa >= 0 AND cgpa <= 10)),
    CONSTRAINT chk_candidate_profiles_percentage
        CHECK (percentage IS NULL OR (percentage >= 0 AND percentage <= 100)),
    CONSTRAINT chk_candidate_profiles_experience
        CHECK (experience_years >= 0 AND experience_years <= 80)
);

CREATE INDEX idx_candidate_profiles_grad_year ON candidate_profiles (graduation_year);
CREATE INDEX idx_candidate_profiles_location ON candidate_profiles (LOWER(location_country), LOWER(location_city));

CREATE TRIGGER trg_candidate_profiles_updated_at
    BEFORE UPDATE ON candidate_profiles
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE job_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    desired_roles TEXT[] NOT NULL DEFAULT '{}',
    preferred_locations TEXT[] NOT NULL DEFAULT '{}',
    work_modes TEXT[] NOT NULL DEFAULT '{}',
    employment_types TEXT[] NOT NULL DEFAULT '{}',
    experience_levels TEXT[] NOT NULL DEFAULT '{}',
    min_salary NUMERIC(14, 2),
    salary_currency CHAR(3) DEFAULT 'INR',
    open_to_relocation BOOLEAN NOT NULL DEFAULT FALSE,
    excluded_companies TEXT[] NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_job_preferences_user UNIQUE (user_id),
    CONSTRAINT fk_job_preferences_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_job_preferences_work_modes
        CHECK (work_modes <@ ARRAY['ONSITE', 'HYBRID', 'REMOTE']::TEXT[]),
    CONSTRAINT chk_job_preferences_employment_types
        CHECK (employment_types <@ ARRAY['FULL_TIME', 'PART_TIME', 'INTERNSHIP', 'CONTRACT', 'FELLOWSHIP']::TEXT[]),
    CONSTRAINT chk_job_preferences_experience_levels
        CHECK (experience_levels <@ ARRAY['INTERN', 'ENTRY', 'MID', 'SENIOR', 'LEAD']::TEXT[]),
    CONSTRAINT chk_job_preferences_min_salary
        CHECK (min_salary IS NULL OR min_salary >= 0)
);

CREATE TRIGGER trg_job_preferences_updated_at
    BEFORE UPDATE ON job_preferences
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(120) NOT NULL,
    slug VARCHAR(120) NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'OTHER',
    aliases TEXT[] NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_skills_slug UNIQUE (slug),
    CONSTRAINT chk_skills_category
        CHECK (category IN ('LANGUAGE', 'FRAMEWORK', 'DATABASE', 'CLOUD', 'TOOL', 'CONCEPT', 'SOFT_SKILL', 'OTHER'))
);

CREATE UNIQUE INDEX uq_skills_name_lower ON skills (LOWER(name));
CREATE INDEX idx_skills_category ON skills (category);
CREATE INDEX idx_skills_aliases_gin ON skills USING GIN (aliases);

CREATE TRIGGER trg_skills_updated_at
    BEFORE UPDATE ON skills
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE resumes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    storage_key TEXT NOT NULL,
    mime_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    sha256_checksum CHAR(64) NOT NULL,
    parse_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    extracted_text TEXT,
    parsed_data JSONB,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    parsed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_resumes_storage_key UNIQUE (storage_key),
    -- Supports composite ownership foreign keys from child tables.
    CONSTRAINT uq_resumes_id_user UNIQUE (id, user_id),
    CONSTRAINT fk_resumes_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_resumes_file_size
        CHECK (file_size_bytes > 0),
    CONSTRAINT chk_resumes_parse_status
        CHECK (parse_status IN ('PENDING', 'PROCESSING', 'PARSED', 'FAILED'))
);

CREATE UNIQUE INDEX uq_resumes_primary_per_user ON resumes (user_id) WHERE is_primary = TRUE;
CREATE INDEX idx_resumes_user_created ON resumes (user_id, created_at DESC);
CREATE INDEX idx_resumes_parse_status ON resumes (parse_status);

CREATE TRIGGER trg_resumes_updated_at
    BEFORE UPDATE ON resumes
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE resume_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    resume_id UUID NOT NULL,
    skill_id UUID NOT NULL,
    proficiency VARCHAR(32),
    years_experience NUMERIC(4, 1),
    source VARCHAR(32) NOT NULL DEFAULT 'PARSED',
    confidence NUMERIC(4, 3),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_resume_skills_pair UNIQUE (resume_id, skill_id),
    CONSTRAINT fk_resume_skills_resume_owner
        FOREIGN KEY (resume_id, user_id) REFERENCES resumes (id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_skills_skill
        FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE RESTRICT,
    CONSTRAINT chk_resume_skills_proficiency
        CHECK (proficiency IS NULL OR proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    CONSTRAINT chk_resume_skills_years
        CHECK (years_experience IS NULL OR (years_experience >= 0 AND years_experience <= 80)),
    CONSTRAINT chk_resume_skills_source
        CHECK (source IN ('PARSED', 'USER_ADDED', 'VERIFIED')),
    CONSTRAINT chk_resume_skills_confidence
        CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
);

CREATE INDEX idx_resume_skills_user ON resume_skills (user_id);
CREATE INDEX idx_resume_skills_skill ON resume_skills (skill_id);

CREATE TRIGGER trg_resume_skills_updated_at
    BEFORE UPDATE ON resume_skills
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
