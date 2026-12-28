package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class SmartRecruitersJobSourceConnector extends AbstractJobSourceConnector {

    private static final int PAGE_SIZE = 100;

    public SmartRecruitersJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "SMARTRECRUITERS";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        int offset = cursor == null ? 0 : Integer.parseInt(cursor);
        String url = UriComponentsBuilder
                .fromUriString("https://api.smartrecruiters.com/v1/companies/{company}/postings")
                .queryParam("offset", offset)
                .queryParam("limit", PAGE_SIZE)
                .buildAndExpand(source.boardIdentifier())
                .encode()
                .toUriString();
        JsonNode response = getJson(url);
        JsonNode content = response.path("content");
        if (!content.isArray()) {
            throw new SourceApiException("SmartRecruiters response did not contain a content array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        content.forEach(records::add);
        int totalFound = response.path("totalFound").asInt(records.size());
        String nextCursor = (offset + records.size() < totalFound && !records.isEmpty())
                ? Integer.toString(offset + records.size())
                : null;
        return new JobSourcePage(records, nextCursor);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String title = required(text(record, "name"), "name");
        String company = firstNestedText(record, new String[]{"company", "name"});
        if (company == null || company.isBlank()) {
            company = source.companyName();
        }
        String location = firstNestedText(
                record,
                new String[]{"location", "fullLocation"},
                new String[]{"location", "city"},
                new String[]{"location", "country"});
        String workplace = resolveWorkplace(record.path("location"));
        String employment = normalizeEmployment(nestedText(record, "typeOfEmployment", "label"));
        String department = firstNestedText(
                record,
                new String[]{"department", "label"},
                new String[]{"function", "label"});
        String companyIdentifier = firstNestedText(record, new String[]{"company", "identifier"});
        if (companyIdentifier == null || companyIdentifier.isBlank()) {
            companyIdentifier = source.boardIdentifier();
        }
        String postingUrl = firstText(record, "postingUrl", "applyUrl");
        if (postingUrl == null || postingUrl.isBlank()) {
            postingUrl = "https://jobs.smartrecruiters.com/" + companyIdentifier + "/" + id;
        }
        String applyUrl = firstText(record, "applyUrl");
        if (applyUrl == null || applyUrl.isBlank()) {
            applyUrl = postingUrl;
        }
        String description = firstNestedText(
                record,
                new String[]{"jobAd", "sections", "jobDescription", "text"},
                new String[]{"jobAd", "sections", "qualifications", "text"});
        if (description == null || description.isBlank()) {
            description = title + (department == null ? "" : " - " + department)
                    + (location == null ? "" : " (" + location + ")");
        }

        return new JobListing(
                id,
                title,
                company,
                location,
                plainText(description),
                workplace,
                employment,
                postingUrl,
                applyUrl,
                parseInstant(text(record, "releasedDate")),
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

    private static String resolveWorkplace(JsonNode location) {
        if (location == null || location.isMissingNode()) {
            return "UNKNOWN";
        }
        if (location.path("remote").asBoolean(false)) {
            return "REMOTE";
        }
        if (location.path("hybrid").asBoolean(false)) {
            return "HYBRID";
        }
        return "ONSITE";
    }
}
