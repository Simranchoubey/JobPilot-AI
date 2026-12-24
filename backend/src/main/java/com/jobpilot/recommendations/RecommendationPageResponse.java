package com.jobpilot.recommendations;

import java.time.Instant;
import java.util.List;

public record RecommendationPageResponse(
        List<RecommendedJobResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        Instant generatedAt) {

    public RecommendationPageResponse {
        content = List.copyOf(content);
    }
}
