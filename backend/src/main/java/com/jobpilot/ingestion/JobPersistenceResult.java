package com.jobpilot.ingestion;

public record JobPersistenceResult(Kind kind) {
    public enum Kind {
        CREATED,
        UPDATED,
        DUPLICATE,
        NEEDS_REVIEW
    }
}