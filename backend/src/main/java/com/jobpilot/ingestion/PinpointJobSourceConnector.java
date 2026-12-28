package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Pinpoint public postings feed connector.
 * Uses https://{subdomain}.pinpointhq.com/postings.json.
 */
@Component
public class PinpointJobSourceConnector extends AbstractJobSourceConnector {

    public PinpointJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "PINPOINT";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String baseUrl = source.baseUrl() != null && !source.baseUrl().isBlank()
                ? source.baseUrl().trim().replaceAll("/+$", "")
                : "https://" + required(source.boardIdentifier(), "boardIdentifier") + ".pinpointhq.com";
        String url = baseUrl + "/postings.json";
        JsonNode response = getJson(url);
        JsonNode data = response.path("data");
        if (!data.isArray()) {
            throw new SourceApiException("Pinpoint response did not contain a data array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        data.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String title = required(text(record, "title"), "title");
        String postingUrl = required(firstText(record, "url", "application_url"), "url");
        String applyUrl = firstText(record, "application_url", "url");
        String location = firstNestedText(
                record,
                new String[]{"location", "name"},
                new String[]{"location", "city"},
                new String[]{"location_name"});
        String department = firstNestedText(
                record,
                new String[]{"department", "name"},
                new String[]{"job", "department", "name"});
        String description = firstText(record, "description", "summary");
        if (description == null || description.isBlank()) {
            description = title;
        }

        return new JobListing(
                id,
                title,
                source.companyName(),
                location,
                plainText(description),
                normalizeWorkplace(firstText(record, "workplace_type", "remote_status")),
                normalizeEmployment(firstText(record, "employment_type")),
                postingUrl,
                applyUrl,
                parseInstant(firstText(record, "published_at", "created_at")),
                rawRecord(record),
                department,
                decimal(record, "compensation_minimum"),
                decimal(record, "compensation_maximum"),
                normalizeCurrency(text(record, "compensation_currency")),
                normalizeSalaryPeriod(text(record, "compensation_frequency")));
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return null;
    }
}
