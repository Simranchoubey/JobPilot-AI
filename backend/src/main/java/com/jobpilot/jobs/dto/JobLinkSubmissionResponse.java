package com.jobpilot.jobs.dto;

import java.time.Instant;
import java.util.UUID;

public record JobLinkSubmissionResponse(
        UUID submissionId,
        String status,
        String platform,
        String originalUrl,
        String message,
        UUID jobId,
        Instant createdAt) {
}
