CREATE INDEX idx_jobs_title_lower
    ON jobs (LOWER(title), id);
CREATE INDEX idx_jobs_active_recent
    ON jobs ((COALESCE(posted_at, created_at)) DESC, id DESC)
    WHERE status = 'ACTIVE';
CREATE INDEX idx_job_sources_code_lower
    ON job_sources (LOWER(code));
CREATE INDEX idx_source_job_links_source_job
    ON source_job_links (job_source_id, job_id);
CREATE INDEX idx_job_skills_skill_job
    ON job_skills (skill_id, job_id);
