package com.jobpilot.ingestion;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class JobIngestionService {

    private static final Logger logger = LoggerFactory.getLogger(JobIngestionService.class);
    private final JobIngestionRepository repository;
    private final Map<String, JobSourceConnector> connectors;

    public JobIngestionService(JobIngestionRepository repository, List<JobSourceConnector> connectors) {
        this.repository = repository;
        this.connectors = new HashMap<>();
        connectors.forEach(connector -> this.connectors.put(connector.sourceType(), connector));
    }

    public void ingestEnabledSources(String triggerType) {
        repository.findEnabledSources().forEach(source -> ingestSource(source, triggerType));
    }

    public JobIngestionRepository.ListingStatusUpdate refreshListingStatuses(Duration staleAfter) {
        return repository.refreshListingStatuses(staleAfter);
    }

    public void ingestSource(ConfiguredJobSource source, String triggerType) {
        JobSourceConnector connector = connectors.get(source.sourceType());
        if (connector == null) {
            logger.warn("Skipping configured job source {} because no connector is registered", source.sourceType());
            return;
        }

        UUID logId = repository.startIngestionLog(source.id(), triggerType);
        int fetched = 0;
        int created = 0;
        int updated = 0;
        int duplicates = 0;
        int reviewRequired = 0;
        int errors = 0;
        String errorSummary = null;
        String status;
        try {
            List<JobListing> listings = connector.fetchListings(source);
            fetched = listings.size();
            for (JobListing listing : listings) {
                try {
                    switch (repository.persist(source, listing).kind()) {
                        case CREATED -> created++;
                        case UPDATED -> updated++;
                        case DUPLICATE -> duplicates++;
                        case NEEDS_REVIEW -> reviewRequired++;
                    }
                } catch (RuntimeException exception) {
                    errors++;
                    logger.warn("Could not persist job {} from {}: {}", listing.externalId(),
                            source.companyName(), exception.getMessage());
                }
            }
            repository.markSourceSynced(source.id());
            status = errors == 0 ? "SUCCEEDED" : "PARTIAL";
        } catch (RuntimeException exception) {
            errors++;
            errorSummary = summarize(exception);
            status = "FAILED";
            logger.error("Job ingestion failed for source {} ({})", source.companyName(), source.sourceType(), exception);
        }

        repository.finishIngestionLog(
                logId, status, fetched, created, updated, duplicates, reviewRequired, errors, errorSummary);
        logger.info("Job ingestion {} for {}: fetched={}, created={}, updated={}, duplicates={}, reviewRequired={}, errors={}",
                status, source.companyName(), fetched, created, updated, duplicates, reviewRequired, errors);
    }

    private static String summarize(RuntimeException exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) return exception.getClass().getSimpleName();
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }
}