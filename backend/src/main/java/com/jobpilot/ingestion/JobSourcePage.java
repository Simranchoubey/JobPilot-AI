package com.jobpilot.ingestion;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public record JobSourcePage(List<JsonNode> records, String nextCursor) {
    public JobSourcePage {
        records = List.copyOf(records);
    }
}