package com.jobpilot.ingestion;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.scheduling.annotation.Async;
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
        UUID logId = repository.startIngestionLog(source.id(), triggerType, null);
        runIngestion(source, logId);
    }

    public boolean supportsSourceType(String sourceType) {
        return connectors.containsKey(sourceType);
    }

    public UUID createAdminIngestionLog(ConfiguredJobSource source, UUID adminId) {
        return repository.startIngestionLog(source.id(), "MANUAL_ADMIN", adminId);
    }

    @Async("jobIngestionExecutor")
    public void runAdminIngestion(ConfiguredJobSource source, UUID logId) {
        runIngestion(source, logId);
    }

    private void runIngestion(ConfiguredJobSource source, UUID logId) {
        JobSourceConnector connector = connectors.get(source.sourceType());
        if (connector == null) {
            repository.finishIngestionLog(
                    logId, "FAILED", 0, 0, 0, 0, 0, 1, "No connector is registered for this source type.");
            logger.warn("Could not run ingestion for source {} because no connector is registered",
                    source.sourceType());
            return;
        }

        Instant syncStartedAt = Instant.now();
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
            if (errors == 0 && fetched > 0) {
                int expiredCount = repository.reconcileMissingJobs(source.id(), syncStartedAt);
                if (expiredCount > 0) {
                    logger.info("Marked {} repeatedly missing jobs as EXPIRED for source {}",
                            expiredCount, source.companyName());
                }
            }
            status = errors == 0 ? "SUCCEEDED" : "PARTIAL";
            repository.recordSourceSyncOutcome(source.id(), status, created + updated, errorSummary);
        } catch (RuntimeException exception) {
            errors++;
            errorSummary = summarize(exception);
            status = "FAILED";
            repository.recordSourceSyncOutcome(source.id(), status, 0, errorSummary);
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