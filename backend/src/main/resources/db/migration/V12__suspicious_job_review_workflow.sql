ALTER TABLE job_risk_assessments
    DROP CONSTRAINT chk_job_risk_level;

UPDATE job_risk_assessments
SET risk_level = 'HIGH'
WHERE risk_level = 'CRITICAL';

ALTER TABLE job_risk_assessments
    ADD CONSTRAINT chk_job_risk_level
        CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'NEEDS_REVIEW')),
    ADD COLUMN evidence JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN recommended_action TEXT NOT NULL DEFAULT '',
    ADD COLUMN verification_status VARCHAR(24) NOT NULL DEFAULT 'UNAVAILABLE',
    ADD CONSTRAINT chk_job_risk_verification_status
        CHECK (verification_status IN ('VERIFIED', 'NOT_VERIFIED', 'UNAVAILABLE'));
