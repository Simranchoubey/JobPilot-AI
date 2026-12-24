package com.jobpilot.jobs.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JobSummaryResponse(
        UUID id,
        String title,
        String companyName,
        String location,
        String workMode,
        String employmentType,
        String experienceLevel,
        BigDecimal minExperienceYears,
        BigDecimal maxExperienceYears,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String salaryCurrency,
        String salaryPeriod,
        String description,
        String status,
        Instant postedAt,
        Instant firstSeenAt,
        Instant lastSeenAt,
        String sourceName,
        String applicationUrl,
        int sourceCount,
        boolean saved,
        List<String> skills) {
}
