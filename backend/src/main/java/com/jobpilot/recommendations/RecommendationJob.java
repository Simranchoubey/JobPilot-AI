package com.jobpilot.recommendations;

import com.jobpilot.jobs.dto.JobSummaryResponse;
import java.math.BigDecimal;

public record RecommendationJob(
        JobSummaryResponse job,
        String canonicalIdentifier,
        String contentFingerprint,
        BigDecimal semanticScore,
        Integer durationMinMonths,
        Integer durationMaxMonths) {
}
