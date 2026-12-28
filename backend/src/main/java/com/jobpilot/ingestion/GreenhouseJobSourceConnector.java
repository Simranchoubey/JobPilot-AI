package com.jobpilot.ingestion;

import java.time.Duration;
import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

@Component
public class GreenhouseJobSourceConnector extends AbstractJobSourceConnector {

    public GreenhouseJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "GREENHOUSE";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String url = UriComponentsBuilder
                .fromUriString("https://boards-api.greenhouse.io/v1/boards/{board}/jobs")
                .queryParam("content", "true")
                .buildAndExpand(source.boardIdentifier())
                .encode()
                .toUriString();
        JsonNode response = getJson(url);
        JsonNode jobs = response.path("jobs");
        if (!jobs.isArray()) {
            throw new SourceApiException("Greenhouse response did not contain a jobs array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        jobs.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String postingUrl = required(text(record, "absolute_url"), "absolute_url");
        String description = firstText(record, "content", "description");
        String department = firstArrayElementText(record, "departments", "name");
        return new JobListing(
                id,
                required(text(record, "title"), "title"),
                source.companyName(),
                nestedText(record, "location", "name"),
                plainText(description),
                normalizeWorkplace(firstText(record, "workplace_type", "workplaceType")),
                normalizeEmployment(firstText(record, "employment_type", "employmentType")),
                postingUrl,
                postingUrl,
                parseInstant(firstText(record, "first_published", "updated_at")),
                rawRecord(record),
                department,
                null,
                null,
                null,
                null);
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return null;
    }
}