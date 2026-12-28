-- Expand allowed job_sources.source_type values for SmartRecruiters, Personio,
-- Pinpoint, Recruitee, Workable, and Teamtailor, and seed verified public boards.

ALTER TABLE job_sources
    DROP CONSTRAINT chk_job_sources_type;

ALTER TABLE job_sources
    ADD CONSTRAINT chk_job_sources_type
        CHECK (source_type IN (
            'GREENHOUSE', 'LEVER', 'ASHBY', 'WORKDAY', 'LINKEDIN',
            'SMARTRECRUITERS', 'PERSONIO', 'PINPOINT', 'RECRUITEE', 'WORKABLE', 'TEAMTAILOR',
            'RSS', 'CAREER_PAGE', 'PUBLIC_API', 'USER_SUBMITTED', 'MANUAL'
        ));

INSERT INTO job_sources (code, name, source_type, board_identifier, base_url, country, is_enabled, sync_interval_minutes)
VALUES
    ('smartrecruiters-smartrecruiters', 'SmartRecruiters', 'SMARTRECRUITERS', 'SmartRecruiters', 'https://careers.smartrecruiters.com/SmartRecruiters', 'United States', TRUE, 60),
    ('personio-personio', 'Personio', 'PERSONIO', 'personio', 'https://personio.jobs.personio.de', 'Germany', TRUE, 60)
ON CONFLICT (code) DO NOTHING;
