package com.jobpilot.applications.dto;

import com.jobpilot.applications.domain.ApplicationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ApplicationResponse(
        UUID id,
        UUID jobId,
        String jobTitle,
        String companyName,
        String applicationUrl,
        ApplicationStatus status,
        Instant appliedAt,
        Instant followUpAt,
        LocalDate assessmentDeadline,
        Instant interviewAt,
        String notes,
        String outcomeNotes,
        Instant outcomeAt,
        Instant createdAt,
        Instant updatedAt,
        List<ApplicationEventResponse> history) {
}
