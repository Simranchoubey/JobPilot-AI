package com.jobpilot.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "jobpilot.ingestion.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class JobIngestionScheduler {

    private static final Logger logger = LoggerFactory.getLogger(JobIngestionScheduler.class);
    private final JobIngestionService ingestionService;

    public JobIngestionScheduler(JobIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Scheduled(
            fixedDelayString = "${jobpilot.ingestion.fixed-delay:PT15M}",
            initialDelayString = "${jobpilot.ingestion.initial-delay:PT1M}")
    public void ingestConfiguredSources() {
        logger.debug("Starting scheduled job source ingestion");
        ingestionService.ingestEnabledSources("SCHEDULED");
    }
}