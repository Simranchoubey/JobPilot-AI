package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Workable connector supporting:
 * 1) Official Workable v3 API (https://{subdomain}.workable.com/spi/v3/jobs) when WORKABLE_API_TOKEN is set.
 * 2) Public Workable careers widget API (https://apply.workable.com/api/v1/widget/accounts/{subdomain}?details=true).
 */
@Component
public class WorkableJobSourceConnector extends AbstractJobSourceConnector {

    private final String apiToken;

    @Autowired
    public WorkableJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval,
            @Value("${WORKABLE_API_TOKEN:}") String apiToken) {
        super(jobSourceRestTemplate, minimumRequestInterval);
        this.apiToken = apiToken == null ? "" : apiToken.trim();
    }

    public WorkableJobSourceConnector(RestTemplate jobSourceRestTemplate, Duration minimumRequestInterval) {
        this(jobSourceRestTemplate, minimumRequestInterval, "");
    }

    @Override
    public String sourceType() {
        return "WORKABLE";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String subdomain = required(source.boardIdentifier(), "boardIdentifier");
        if (!apiToken.isBlank()) {
            String url = cursor != null
                    ? cursor
                    : UriComponentsBuilder
                            .fromUriString("https://{subdomain}.workable.com/spi/v3/jobs")
                            .queryParam("state", "published")
                            .queryParam("limit", 100)
                            .buildAndExpand(subdomain)
                            .encode()
                            .toUriString();
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(apiToken);
            JsonNode response = getJson(url, headers);
            JsonNode jobs = response.path("jobs");
            if (!jobs.isArray()) {
                throw new SourceApiException("Workable v3 API response did not contain a jobs array");
            }
            ArrayList<JsonNode> records = new ArrayList<>();
            jobs.forEach(records::add);
            String nextUrl = nestedText(response, "paging", "next");
            return new JobSourcePage(records, nextUrl != null && !nextUrl.isBlank() ? nextUrl : null);
        }

        String widgetUrl = UriComponentsBuilder
                .fromUriString("https://apply.workable.com/api/v1/widget/accounts/{subdomain}")
                .queryParam("details", "true")
                .buildAndExpand(subdomain)
                .encode()
                .toUriString();
        JsonNode response = getJson(widgetUrl);
        JsonNode jobs = response.path("jobs");
        if (!jobs.isArray()) {
            throw new SourceApiException("Workable public widget response did not contain a jobs array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        jobs.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(firstText(record, "shortcode", "id"), "shortcode");
        String title = required(text(record, "title"), "title");
        String url = firstText(record, "url", "shortlink");
        if (url == null || url.isBlank()) {
            url = "https://apply.workable.com/" + source.boardIdentifier() + "/j/" + id + "/";
        }
        String applyUrl = firstText(record, "application_url", "url", "shortlink");
        if (applyUrl == null || applyUrl.isBlank()) {
            applyUrl = url;
        }
        String location = firstNestedText(
                record,
                new String[]{"location", "location_str"},
                new String[]{"location", "city"},
                new String[]{"city"},
                new String[]{"country"});
        String workplace = record.path("telecommuting").asBoolean(false)
                || record.path("remote").asBoolean(false)
                ? "REMOTE"
                : normalizeWorkplace(firstNestedText(record, new String[]{"location", "workplace_type"}));
        String department = firstText(record, "department");
        String description = firstText(record, "description", "full_description");
        if (description == null || description.isBlank()) {
            description = title;
        }

        return new JobListing(
                id,
                title,
                source.companyName(),
                location,
                plainText(description),
                workplace,
                normalizeEmployment(firstText(record, "employment_type")),
                url,
                applyUrl,
                parseInstant(firstText(record, "published_on", "created_at")),
                rawRecord(record),
                department,
                null,
                null,
                null,
                null);
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return page.nextCursor();
    }
}
