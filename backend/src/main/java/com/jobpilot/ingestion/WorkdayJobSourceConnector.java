package com.jobpilot.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Workday public career-site (CXS) connector.
 * Uses only publicly accessible Workday CXS JSON endpoints when configured;
 * never scrapes HTML or bypasses authentication.
 */
@Component
public class WorkdayJobSourceConnector extends AbstractJobSourceConnector {

    private static final int PAGE_SIZE = 20;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public WorkdayJobSourceConnector(
            RestTemplate jobSourceRestTemplate,
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        super(jobSourceRestTemplate, minimumRequestInterval);
    }

    @Override
    public String sourceType() {
        return "WORKDAY";
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        WorkdayTarget target = resolveTarget(source);
        int offset = cursor == null ? 0 : Integer.parseInt(cursor);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appliedFacets", target.facets());
        body.put("limit", PAGE_SIZE);
        body.put("offset", offset);
        body.put("searchText", target.searchText());

        JsonNode response = postJson(target.cxsUrl(), body);
        JsonNode postings = response.path("jobPostings");
        if (!postings.isArray()) {
            throw new SourceApiException(
                    "Workday CXS endpoint did not return a jobPostings array; verify site configuration.");
        }
        ArrayList<JsonNode> records = new ArrayList<>();
        postings.forEach(records::add);
        int total = response.path("total").asInt(records.size());
        String nextOffset = (offset + records.size() < total && !records.isEmpty())
                ? Integer.toString(offset + records.size())
                : null;
        return new JobSourcePage(records, nextOffset);
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        WorkdayTarget target = resolveTarget(source);
        String externalPath = required(text(record, "externalPath"), "externalPath");
        String title = required(text(record, "title"), "title");
        String location = firstText(record, "locationsText", "location");
        String jobUrl = target.siteBaseUrl() + (externalPath.startsWith("/") ? externalPath : "/" + externalPath);
        String externalId = firstArrayText(record, "bulletFields");
        if (externalId == null || externalId.isBlank()) {
            externalId = externalPath;
        }
        String description = firstText(record, "description", "postedOn");
        if (description == null || description.isBlank()) {
            description = title + (location == null ? "" : " - " + location);
        }

        return new JobListing(
                externalId,
                title,
                source.companyName(),
                location,
                plainText(description),
                normalizeWorkplace(firstText(record, "remoteType", "workplaceType")),
                normalizeEmployment(firstText(record, "timeType", "employmentType")),
                jobUrl,
                jobUrl,
                parseInstant(text(record, "postedOn")),
                rawRecord(record));
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return page.nextCursor();
    }

    WorkdayTarget resolveTarget(ConfiguredJobSource source) {
        JsonNode config = parseConfig(source.configJson());
        String cxsUrl = text(config, "cxsUrl");
        String searchText = text(config, "searchText");
        if (searchText == null) {
            searchText = "";
        }
        Map<String, Object> facets = new LinkedHashMap<>();
        JsonNode locations = config.get("locations");
        if (locations != null && locations.isArray() && !locations.isEmpty()) {
            facets.put("locations", locations);
        }

        if (cxsUrl != null && !cxsUrl.isBlank()) {
            URI uri = parseUri(cxsUrl.trim());
            String siteBase = uri.getScheme() + "://" + uri.getAuthority();
            return new WorkdayTarget(cxsUrl.trim(), siteBase, searchText, facets);
        }

        String baseUrl = source.baseUrl();
        String board = source.boardIdentifier();
        if (baseUrl == null || baseUrl.isBlank() || board == null || board.isBlank()) {
            throw new SourceApiException(
                    "Workday source requires baseUrl (https://{tenant}.wdX.myworkdayjobs.com/{site}) "
                            + "and boardIdentifier ({tenant}/{site}) or config.cxsUrl.");
        }

        URI baseUri = parseUri(baseUrl.trim());
        String[] parts = board.trim().replaceAll("^/+|/+$", "").split("/");
        if (parts.length < 2) {
            throw new SourceApiException(
                    "Workday boardIdentifier must use '{tenant}/{site}' format.");
        }
        String tenant = parts[0];
        String site = parts[1];
        String authorityUrl = baseUri.getScheme() + "://" + baseUri.getAuthority();
        String derivedCxs = authorityUrl + "/wday/cxs/" + tenant + "/" + site + "/jobs";
        return new WorkdayTarget(derivedCxs, authorityUrl + "/" + site, searchText, facets);
    }

    private static URI parseUri(String value) {
        try {
            URI uri = new URI(value);
            if (!uri.isAbsolute() || uri.getAuthority() == null) {
                throw new SourceApiException("Invalid Workday URL: " + value);
            }
            return uri;
        } catch (URISyntaxException exception) {
            throw new SourceApiException("Invalid Workday URL: " + value, exception);
        }
    }

    private static JsonNode parseConfig(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return MAPPER.createObjectNode();
        }
        try {
            return MAPPER.readTree(configJson);
        } catch (JsonProcessingException ignored) {
            return MAPPER.createObjectNode();
        }
    }

    private static String firstArrayText(JsonNode record, String field) {
        JsonNode array = record.get(field);
        if (array != null && array.isArray() && !array.isEmpty()) {
            return array.get(0).asText(null);
        }
        return null;
    }

    record WorkdayTarget(
            String cxsUrl,
            String siteBaseUrl,
            String searchText,
            Map<String, Object> facets) {
    }
}
