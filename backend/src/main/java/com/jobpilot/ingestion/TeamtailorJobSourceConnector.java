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
 * Official Teamtailor v1 API connector.
 * Requires employer-provided API credentials via TEAMTAILOR_API_TOKEN.
 * Never scrapes HTML or bypasses authentication.
 */
@Component
public class TeamtailorJobSourceConnector extends AbstractJobSourceConnector {

    private static final int PAGE_SIZE = 30;
    private static final String API_VERSION = "20240404";
    private final String apiToken;

    @Autowired
    public TeamtailorJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval,
            @Value("${TEAMTAILOR_API_TOKEN:}") String apiToken) {
        super(jobSourceRestTemplate, minimumRequestInterval);
        this.apiToken = apiToken == null ? "" : apiToken.trim();
    }

    public TeamtailorJobSourceConnector(RestTemplate jobSourceRestTemplate, Duration minimumRequestInterval) {
        this(jobSourceRestTemplate, minimumRequestInterval, "");
    }

    @Override
    public String sourceType() {
        return "TEAMTAILOR";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        if (apiToken.isBlank()) {
            throw new SourceApiException(
                    "Teamtailor requires an employer-provided API key in TEAMTAILOR_API_TOKEN. "
                            + "Unauthenticated scraping is disabled.");
        }
        int page = cursor == null ? 1 : Integer.parseInt(cursor);
        String url = UriComponentsBuilder
                .fromUriString("https://api.teamtailor.com/v1/jobs")
                .queryParam("page[size]", PAGE_SIZE)
                .queryParam("page[number]", page)
                .build()
                .toUriString();

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Token token=" + apiToken);
        headers.set("X-Api-Version", API_VERSION);

        JsonNode response = getJson(url, headers);
        JsonNode data = response.path("data");
        if (!data.isArray()) {
            throw new SourceApiException("Teamtailor API response did not contain a data array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        data.forEach(records::add);
        int pageCount = response.path("meta").path("page-count").asInt(page);
        String nextCursor = page < pageCount && !records.isEmpty() ? Integer.toString(page + 1) : null;
        return new JobSourcePage(records, nextCursor);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        JsonNode attributes = record.path("attributes");
        JsonNode links = record.path("links");
        String title = required(text(attributes, "title"), "attributes.title");
        String jobUrl = required(firstText(links, "careersite-job-url", "careersite-job-apply-url"), "links.careersite-job-url");
        String applyUrl = firstText(links, "careersite-job-apply-url", "careersite-job-url");
        String description = plainText(firstText(attributes, "body", "pitch"));
        if (description.isBlank()) {
            description = title;
        }

        return new JobListing(
                id,
                title,
                source.companyName(),
                text(attributes, "location"),
                description,
                normalizeWorkplace(text(attributes, "remote-status")),
                normalizeEmployment(text(attributes, "employment-type")),
                jobUrl,
                applyUrl,
                parseInstant(text(attributes, "created-at")),
                rawRecord(record),
                text(attributes, "department"),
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
