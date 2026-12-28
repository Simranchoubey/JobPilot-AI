package com.jobpilot.applications.dto;

import com.jobpilot.applications.domain.ApplicationStatus;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;

public record UpdateApplicationRequest(
        ApplicationStatus status,
        Boolean submissionConfirmed,
        Instant appliedAt,
        Instant followUpAt,
        Boolean clearFollowUpAt,
        LocalDate assessmentDeadline,
        Boolean clearAssessmentDeadline,
        Instant interviewAt,
        Boolean clearInterviewAt,
        @Size(max = 4000) String notes,
        @Size(max = 4000) String outcomeNotes,
        Boolean clearOutcomeNotes) {
}
