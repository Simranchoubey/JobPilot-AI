package com.jobpilot.insights.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

public record CandidateInsightsRequest(
        @Size(max = 200000) String resumeText,
        @Size(max = 100) List<@Size(max = 120) String> confirmedMissingSkills,
        boolean skillInventoryComplete) {
}
