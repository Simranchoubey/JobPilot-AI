package com.jobpilot.ingestion;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.HtmlUtils;

import com.fasterxml.jackson.databind.JsonNode;

public abstract class AbstractJobSourceConnector implements JobSourceConnector {

    private static final int MAX_ATTEMPTS = 3;
    private final RestTemplate restTemplate;
    private final Duration minimumRequestInterval;
    private long nextRequestAtNanos;

    protected AbstractJobSourceConnector(RestTemplate restTemplate, Duration minimumRequestInterval) {
        this.restTemplate = restTemplate;
        this.minimumRequestInterval = minimumRequestInterval;
    }

    @Override
    public final Duration minimumRequestInterval() {
        return minimumRequestInterval;
    }

    @Override
    public void handleApiError(HttpStatusCode status, HttpHeaders headers) {
        if (status.value() == 429 || status.is5xxServerError()) {
            throw new RetryableSourceException(status, headers);
        }
        throw new SourceApiException("Job source returned HTTP " + status.value());
    }

    protected JsonNode getJson(String url) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            waitForRateLimit();
            try {
                JsonNode response = restTemplate.getForObject(url, JsonNode.class);
                if (response == null) {
                    throw new SourceApiException("Job source returned an empty response");
                }
                return response;
            } catch (HttpStatusCodeException exception) {
                try {
                    handleApiError(exception.getStatusCode(), exception.getResponseHeaders());
                } catch (RetryableSourceException retryable) {
                    if (attempt == MAX_ATTEMPTS) {
                        throw new SourceApiException("Job source request failed after retries", exception);
                    }
                    waitBeforeRetry(retryable.retryDelay(attempt));
                }
            } catch (ResourceAccessException exception) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new SourceApiException("Job source request failed after retries", exception);
                }
                waitBeforeRetry(Duration.ofMillis(200L * attempt));
            }
        }
        throw new SourceApiException("Job source request failed");
    }

    private synchronized void waitForRateLimit() {
        long now = System.nanoTime();
        long waitNanos = nextRequestAtNanos - now;
        if (waitNanos > 0) {
            waitFor(Duration.ofNanos(waitNanos));
        }
        nextRequestAtNanos = System.nanoTime() + minimumRequestInterval.toNanos();
    }

    private void waitBeforeRetry(Duration delay) {
        waitFor(delay);
    }

    private static void waitFor(Duration duration) {
        try {
            Thread.sleep(duration.toMillis(), duration.toNanosPart() % 1_000_000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SourceApiException("Interrupted while waiting to retry a job source request", exception);
        }
    }

    protected static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    protected static String nestedText(JsonNode node, String... path) {
        JsonNode current = node;
        for (String segment : path) {
            current = current == null ? null : current.get(segment);
        }
        return current == null || current.isNull() ? null : current.asText();
    }

    protected static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    protected static String firstNestedText(JsonNode node, String[]... paths) {
        for (String[] path : paths) {
            String value = nestedText(node, path);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    protected static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                return OffsetDateTime.parse(value).toInstant();
            } catch (DateTimeParseException ignoredAgain) {
                return null;
            }
        }
    }

    protected static Map<String, Object> rawRecord(JsonNode record) {
        Map<String, Object> result = new LinkedHashMap<>();
        record.properties().forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    protected static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Job source record is missing " + field);
        }
        return value.trim();
    }

    protected static String plainText(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String unescaped = HtmlUtils.htmlUnescape(HtmlUtils.htmlUnescape(value));
        return unescaped
            .replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>", " ")
            .replaceAll("(?s)<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    protected static String normalizeWorkplace(String value) {
        if (value == null) return "UNKNOWN";
        return switch (value.replaceAll("[\\s_-]", "").toLowerCase()) {
            case "onsite", "on-site" -> "ONSITE";
            case "hybrid" -> "HYBRID";
            case "remote" -> "REMOTE";
            default -> "UNKNOWN";
        };
    }

    protected static String normalizeEmployment(String value) {
        if (value == null) return "UNKNOWN";
        return switch (value.replaceAll("[\\s_-]", "").toLowerCase()) {
            case "fulltime" -> "FULL_TIME";
            case "parttime" -> "PART_TIME";
            case "intern", "internship" -> "INTERNSHIP";
            case "contract", "temporary" -> "CONTRACT";
            case "fellowship" -> "FELLOWSHIP";
            default -> "UNKNOWN";
        };
    }

    private static final class RetryableSourceException extends RuntimeException {
        private final HttpStatusCode status;
        private final HttpHeaders headers;

        private RetryableSourceException(HttpStatusCode status, HttpHeaders headers) {
            this.status = status;
            this.headers = headers == null ? HttpHeaders.EMPTY : headers;
        }

        private Duration retryDelay(int attempt) {
            if (status.value() == 429) {
                String retryAfter = headers.getFirst("Retry-After");
                if (retryAfter != null) {
                    try {
                        return Duration.ofSeconds(Math.min(30, Math.max(0, Long.parseLong(retryAfter))));
                    } catch (NumberFormatException ignored) {
                        try {
                            Instant retryAt;
                            try {
                                retryAt = OffsetDateTime.parse(retryAfter).toInstant();
                            } catch (DateTimeParseException ignoredDateTime) {
                                retryAt = ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                            }
                            Duration untilDate = Duration.between(Instant.now(), retryAt);
                            return untilDate.isNegative() ? Duration.ZERO : untilDate.compareTo(Duration.ofSeconds(30)) > 0
                                    ? Duration.ofSeconds(30) : untilDate;
                        } catch (DateTimeParseException ignoredAgain) {
                            return Duration.ofMillis(250L * attempt);
                        }
                    }
                }
            }
            return Duration.ofMillis(200L * attempt);
        }
    }
}