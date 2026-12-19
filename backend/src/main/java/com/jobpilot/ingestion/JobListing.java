package com.jobpilot.ingestion;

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
        Map<String, Object> rawRecord) {
}