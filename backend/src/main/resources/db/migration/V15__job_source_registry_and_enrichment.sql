-- Extend job_sources registry, add job department & lifecycle tracking,
-- and seed verified public Greenhouse, Lever, and Ashby company boards.

ALTER TABLE job_sources
    DROP CONSTRAINT chk_job_sources_type;

ALTER TABLE job_sources
    ADD CONSTRAINT chk_job_sources_type
        CHECK (source_type IN (
            'GREENHOUSE', 'LEVER', 'ASHBY', 'WORKDAY', 'LINKEDIN',
            'RSS', 'CAREER_PAGE', 'PUBLIC_API', 'USER_SUBMITTED', 'MANUAL'
        ));

ALTER TABLE job_sources
    ADD COLUMN country VARCHAR(120),
    ADD COLUMN last_success_at TIMESTAMPTZ,
    ADD COLUMN last_sync_status VARCHAR(32),
    ADD COLUMN last_error TEXT,
    ADD COLUMN jobs_imported INTEGER NOT NULL DEFAULT 0;

ALTER TABLE jobs
    ADD COLUMN department VARCHAR(200),
    ADD COLUMN missed_sync_count INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_jobs_missed_sync_count CHECK (missed_sync_count >= 0);

INSERT INTO job_sources (code, name, source_type, board_identifier, base_url, country, is_enabled, sync_interval_minutes)
VALUES
    ('greenhouse-stripe', 'Stripe', 'GREENHOUSE', 'stripe', 'https://boards.greenhouse.io/stripe', 'United States', TRUE, 60),
    ('greenhouse-airbnb', 'Airbnb', 'GREENHOUSE', 'airbnb', 'https://boards.greenhouse.io/airbnb', 'United States', TRUE, 60),
    ('greenhouse-figma', 'Figma', 'GREENHOUSE', 'figma', 'https://boards.greenhouse.io/figma', 'United States', TRUE, 60),
    ('lever-palantir', 'Palantir', 'LEVER', 'palantir', 'https://jobs.lever.co/palantir', 'United States', TRUE, 60),
    ('lever-spotify', 'Spotify', 'LEVER', 'spotify', 'https://jobs.lever.co/spotify', 'Sweden', TRUE, 60),
    ('ashby-linear', 'Linear', 'ASHBY', 'linear', 'https://jobs.ashbyhq.com/linear', 'United States', TRUE, 60),
    ('ashby-openai', 'OpenAI', 'ASHBY', 'openai', 'https://jobs.ashbyhq.com/openai', 'United States', TRUE, 60),
    ('ashby-ramp', 'Ramp', 'ASHBY', 'ramp', 'https://jobs.ashbyhq.com/ramp', 'United States', TRUE, 60)
ON CONFLICT (code) DO NOTHING;
