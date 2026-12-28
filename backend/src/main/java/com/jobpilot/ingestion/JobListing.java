package com.jobpilot.ingestion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record JobListing(
        String externalId,
        String title,
        String companyName,
        String location,
        String description,
        String workplaceType,
        String employmentType,
        String externalUrl,
        String applicationUrl,
        Instant postedAt,
        Map<String, Object> rawRecord,
        String department,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String salaryCurrency,
        String salaryPeriod) {

    public JobListing(
            String externalId,
            String title,
            String companyName,
            String location,
            String description,
            String workplaceType,
            String employmentType,
            String externalUrl,
            String applicationUrl,
            Instant postedAt,
            Map<String, Object> rawRecord) {
        this(
                externalId,
                title,
                companyName,
                location,
                description,
                workplaceType,
                employmentType,
                externalUrl,
                applicationUrl,
                postedAt,
                rawRecord,
                null,
                null,
                null,
                null,
                null);
    }
}
