package com.jobpilot.applications.dto;

import com.jobpilot.applications.domain.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CreateApplicationRequest(
        @NotNull UUID jobId,
        ApplicationStatus status,
        Boolean submissionConfirmed,
        Instant appliedAt,
        Instant followUpAt,
        LocalDate assessmentDeadline,
        Instant interviewAt,
        @Size(max = 4000) String notes,
        @Size(max = 4000) String outcomeNotes) {
}
