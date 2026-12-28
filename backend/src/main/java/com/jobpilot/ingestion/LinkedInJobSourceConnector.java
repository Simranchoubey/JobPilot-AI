package com.jobpilot.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

/**
 * LinkedIn integration strategy.
 * <p>
 * JobPilot AI never scrapes authenticated LinkedIn pages, bypasses login/CAPTCHA,
 * or calls unofficial private LinkedIn endpoints. Automated ingestion requires
 * authorized LinkedIn Jobs API credentials; otherwise, users/admins should submit
 * permitted individual job URLs via /api/jobs/submit-link.
 */
@Component
public class LinkedInJobSourceConnector implements JobSourceConnector {

    private final Duration minimumRequestInterval;

    public LinkedInJobSourceConnector(
            @Value("${jobpilot.ingestion.minimum-request-interval:PT0.25S}") Duration minimumRequestInterval) {
        this.minimumRequestInterval = minimumRequestInterval;
    }

    @Override
    public String sourceType() {
        return "LINKEDIN";
    }

    @Override
    public Duration minimumRequestInterval() {
        return minimumRequestInterval;
    }

    @Override
    public JobSourcePage fetchPage(ConfiguredJobSource source, String cursor) {
        throw new SourceApiException(
                "Automated LinkedIn ingestion is unavailable without official LinkedIn Partner API "
                        + "credentials. Scraping or bypassing access controls is disabled; submit "
                        + "permitted individual LinkedIn job URLs via /api/jobs/submit-link instead.");
    }

    @Override
    public JobListing mapRecord(JsonNode record, ConfiguredJobSource source) {
        throw new UnsupportedOperationException("Automated LinkedIn ingestion requires official API credentials.");
    }

    @Override
    public String nextPageCursor(JobSourcePage page, String currentCursor) {
        return null;
    }

    @Override
    public void handleApiError(HttpStatusCode status, HttpHeaders headers) {
        throw new SourceApiException("LinkedIn API returned HTTP " + status.value());
    }
}
