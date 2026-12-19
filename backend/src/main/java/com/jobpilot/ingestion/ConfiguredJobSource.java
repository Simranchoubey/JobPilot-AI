package com.jobpilot.ingestion;

import java.util.UUID;

public record ConfiguredJobSource(
        UUID id,
        String sourceType,
        String companyName,
        String boardIdentifier,
        String configJson) {
}