WITH legacy_screening AS (
    UPDATE applications
    SET status = 'APPLIED'
    WHERE status = 'SCREENING'
    RETURNING id, user_id, updated_at
)
INSERT INTO application_events (
    application_id, user_id, event_type, from_status, to_status, occurred_at, details
)
SELECT id, user_id, 'STATUS_CHANGED', NULL, 'APPLIED', updated_at,
       jsonb_build_object('legacyStatus', 'SCREENING', 'migration', 'V13')
FROM legacy_screening;

ALTER TABLE applications
    DROP CONSTRAINT chk_applications_status,
    ADD COLUMN assessment_deadline DATE,
    ADD COLUMN interview_at TIMESTAMPTZ,
    ADD COLUMN outcome_notes TEXT,
    ADD COLUMN outcome_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_applications_status
        CHECK (status IN (
            'SAVED', 'APPLIED', 'ASSESSMENT', 'INTERVIEW',
            'OFFER', 'REJECTED', 'WITHDRAWN', 'EXPIRED'
        ));

ALTER TABLE application_events
    DROP CONSTRAINT chk_application_events_type,
    ADD CONSTRAINT chk_application_events_type
        CHECK (event_type IN (
            'CREATED', 'STATUS_CHANGED', 'INTERVIEW_SCHEDULED',
            'ASSESSMENT_DEADLINE_SET', 'OUTCOME_RECORDED',
            'DETAILS_UPDATED', 'NOTE_ADDED', 'FOLLOW_UP_SET',
            'REMINDER_SENT', 'RESUME_UPDATED'
        ));

CREATE INDEX idx_applications_assessment_deadline
    ON applications (user_id, assessment_deadline)
    WHERE assessment_deadline IS NOT NULL;
CREATE INDEX idx_applications_interview_at
    ON applications (user_id, interview_at)
    WHERE interview_at IS NOT NULL;
