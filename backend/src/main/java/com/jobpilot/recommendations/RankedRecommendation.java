package com.jobpilot.recommendations;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RankedRecommendation(
        UUID jobId,
        BigDecimal score,
        String explanation,
        List<RecommendationScoreComponent> scoreBreakdown) {

    public RankedRecommendation {
        scoreBreakdown = List.copyOf(scoreBreakdown);
    }
}
