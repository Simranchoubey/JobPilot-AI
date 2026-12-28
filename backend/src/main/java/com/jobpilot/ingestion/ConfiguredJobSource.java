package com.jobpilot.ingestion;

import java.util.UUID;

public record ConfiguredJobSource(
        UUID id,
        String sourceType,
        String companyName,
        String boardIdentifier,
        String baseUrl,
        String configJson) {

    public ConfiguredJobSource(
            UUID id,
            String sourceType,
            String companyName,
            String boardIdentifier,
            String configJson) {
        this(id, sourceType, companyName, boardIdentifier, null, configJson);
    }
}
