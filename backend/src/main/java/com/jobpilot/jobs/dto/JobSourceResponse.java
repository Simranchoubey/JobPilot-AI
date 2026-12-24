package com.jobpilot.jobs.dto;

import java.util.UUID;

public record JobSourceResponse(
        UUID id,
        String sourceName,
        String sourceType,
        String url,
        String applicationUrl,
        String attribution,
        boolean primary) {
}
