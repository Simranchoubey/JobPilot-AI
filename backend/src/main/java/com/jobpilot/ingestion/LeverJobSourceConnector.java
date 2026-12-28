package com.jobpilot.ingestion;

import java.time.Duration;
import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

@Component
public class LeverJobSourceConnector extends AbstractJobSourceConnector {

    private static final int PAGE_SIZE = 100;

    public LeverJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "LEVER";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String host = "eu".equalsIgnoreCase(nestedConfigValue(source.configJson(), "region"))
                ? "https://api.eu.lever.co" : "https://api.lever.co";
        int skip = cursor == null ? 0 : Integer.parseInt(cursor);
        String url = UriComponentsBuilder
                .fromUriString(host + "/v0/postings/{site}")
                .queryParam("mode", "json")
                .queryParam("skip", skip)
                .queryParam("limit", PAGE_SIZE)
                .buildAndExpand(source.boardIdentifier())
                .encode()
                .toUriString();
        JsonNode response = getJson(url);
        if (!response.isArray()) {
            throw new SourceApiException("Lever response was not a postings array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        response.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String hostedUrl = firstText(record, "hostedUrl", "applyUrl");
        String applyUrl = firstText(record, "applyUrl", "hostedUrl");
        String description = firstText(record, "descriptionPlain", "description", "openingPlain", "opening");
        String department = firstNestedText(
                record, new String[]{"categories", "department"}, new String[]{"categories", "team"});
        return new JobListing(
                id,
                required(text(record, "text"), "text"),
                source.companyName(),
                firstNestedText(record, new String[]{"categories", "location"}, new String[]{"location"}),
                plainText(description),
                normalizeWorkplace(text(record, "workplaceType")),
                normalizeEmployment(firstNestedText(
                        record, new String[]{"categories", "commitment"}, new String[]{"commitment"})),
                required(hostedUrl, "hostedUrl"),
                required(applyUrl, "applyUrl"),
                parseEpochMillis(record, "createdAt"),
                rawRecord(record),
                department,
                decimal(record, "salaryRange", "min"),
                decimal(record, "salaryRange", "max"),
                normalizeCurrency(nestedText(record, "salaryRange", "currency")),
                normalizeSalaryPeriod(nestedText(record, "salaryRange", "interval")));
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        if (page.records().size() < PAGE_SIZE) {
            return null;
        }
        int currentSkip = currentCursor == null ? 0 : Integer.parseInt(currentCursor);
        return Integer.toString(currentSkip + page.records().size());
    }

    private static String nestedConfigValue(String configJson, String name) {
        if (configJson == null || configJson.isBlank()) return null;
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readTree(configJson).path(name).asText(null);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
            return null;
        }
    }
}