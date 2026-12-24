package com.jobpilot.recommendations;

import java.math.BigDecimal;

public record RecommendationScoreComponent(
        String code,
        String label,
        BigDecimal score,
        BigDecimal weight,
        BigDecimal weightedPoints,
        String explanation) {
}
