package com.jobpilot.ingestion;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;

import com.fasterxml.jackson.databind.JsonNode;

public interface JobSourceConnector {

    String sourceType();

    JobSourcePage fetchPage(ConfiguredJobSource source, String cursor);

    JobListing mapRecord(JsonNode record, ConfiguredJobSource source);

    String nextPageCursor(JobSourcePage page, String currentCursor);

    void handleApiError(HttpStatusCode status, HttpHeaders headers);

    Duration minimumRequestInterval();

    default List<JobListing> fetchListings(ConfiguredJobSource source) {
        List<JobListing> listings = new ArrayList<>();
        String cursor = null;
        int pageCount = 0;
        do {
            if (++pageCount > 1000) {
                throw new SourceApiException("Pagination exceeded 1000 pages for " + source.boardIdentifier());
            }
            JobSourcePage page = fetchPage(source, cursor);
            page.records().forEach(record -> listings.add(mapRecord(record, source)));
            cursor = nextPageCursor(page, cursor);
        } while (cursor != null);
        return listings;
    }
}