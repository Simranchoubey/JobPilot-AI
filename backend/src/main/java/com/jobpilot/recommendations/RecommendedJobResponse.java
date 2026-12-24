package com.jobpilot.recommendations;

import com.jobpilot.jobs.dto.JobSummaryResponse;
import java.math.BigDecimal;
import java.util.List;

public record RecommendedJobResponse(
        JobSummaryResponse job,
        BigDecimal score,
        String explanation,
        List<RecommendationScoreComponent> scoreBreakdown) {

    public RecommendedJobResponse {
        scoreBreakdown = List.copyOf(scoreBreakdown);
    }
}
