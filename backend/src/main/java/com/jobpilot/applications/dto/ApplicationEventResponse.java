package com.jobpilot.applications.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public record ApplicationEventResponse(
        UUID id,
        String eventType,
        String fromStatus,
        String toStatus,
        Instant occurredAt,
        JsonNode details) {
}
