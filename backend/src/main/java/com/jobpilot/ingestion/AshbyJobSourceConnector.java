package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class AshbyJobSourceConnector extends AbstractJobSourceConnector {

    public AshbyJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "ASHBY";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String url = UriComponentsBuilder
                .fromUriString("https://api.ashbyhq.com/posting-api/job-board/{board}")
                .queryParam("includeCompensation", "true")
                .buildAndExpand(source.boardIdentifier())
                .encode()
                .toUriString();
        JsonNode jobs = getJson(url).path("jobs");
        if (!jobs.isArray()) {
            throw new SourceApiException("Ashby response did not contain a jobs array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        jobs.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String postingUrl = required(text(record, "jobUrl"), "jobUrl");
        String externalId = firstText(record, "id");
        if (externalId == null || externalId.isBlank()) {
            externalId = postingUrl;
        }
        String location = firstText(record, "location");
        if (location == null) {
            location = firstNestedText(record,
                    new String[]{"address", "postalAddress", "addressLocality"},
                    new String[]{"address", "postalAddress", "addressRegion"},
                    new String[]{"address", "postalAddress", "addressCountry"});
        }
        String description = firstText(record, "descriptionPlain", "descriptionHtml");
        String department = firstText(record, "department", "team");
        return new JobListing(
                externalId,
                required(text(record, "title"), "title"),
                source.companyName(),
                location,
                plainText(description),
                normalizeWorkplace(text(record, "workplaceType")),
                normalizeEmployment(text(record, "employmentType")),
                postingUrl,
                firstText(record, "applyUrl") == null ? postingUrl : text(record, "applyUrl"),
                parseInstant(text(record, "publishedAt")),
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