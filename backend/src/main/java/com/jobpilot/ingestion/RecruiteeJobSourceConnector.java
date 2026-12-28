package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Recruitee public Careers Site API connector.
 * Uses https://{company}.recruitee.com/api/offers/.
 */
@Component
public class RecruiteeJobSourceConnector extends AbstractJobSourceConnector {

    public RecruiteeJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "RECRUITEE";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        String baseUrl = source.baseUrl() != null && !source.baseUrl().isBlank()
                ? source.baseUrl().trim().replaceAll("/+$", "")
                : "https://" + required(source.boardIdentifier(), "boardIdentifier") + ".recruitee.com";
        String url = baseUrl + "/api/offers/";
        JsonNode response = getJson(url);
        JsonNode offers = response.path("offers");
        if (!offers.isArray()) {
            throw new SourceApiException("Recruitee response did not contain an offers array");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        offers.forEach(records::add);
        return new JobSourcePage(records, null);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        String id = required(text(record, "id"), "id");
        String title = required(text(record, "title"), "title");
        String careersUrl = required(firstText(record, "careers_url", "careers_apply_url"), "careers_url");
        String applyUrl = firstText(record, "careers_apply_url", "careers_url");
        String location = firstText(record, "location", "city", "country");
        String department = firstText(record, "department");
        String description = firstText(record, "description");
        String requirements = firstText(record, "requirements");
        if (requirements != null && !requirements.isBlank()) {
            description = (description == null ? "" : description + " ") + requirements;
        }
        if (description == null || description.isBlank()) {
            description = title;
        }
        String workplace = record.path("remote").asBoolean(false)
                ? "REMOTE"
                : record.path("hybrid").asBoolean(false) ? "HYBRID" : "ONSITE";
        String employment = normalizeEmployment(firstText(record, "employment_type_code", "employment_type"));

        return new JobListing(
                id,
                title,
                source.companyName(),
                location,
                plainText(description),
                workplace,
                employment,
                careersUrl,
                applyUrl,
                parseInstant(firstText(record, "published_at", "created_at")),
                rawRecord(record),
                department,
                decimal(record, "min_salary"),
                decimal(record, "max_salary"),
                normalizeCurrency(firstNestedText(record, new String[]{"salary", "currency"})),
                normalizeSalaryPeriod(firstNestedText(record, new String[]{"salary", "period"})));
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return null;
    }
}
