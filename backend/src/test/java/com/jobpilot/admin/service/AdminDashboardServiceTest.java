package com.jobpilot.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobpilot.admin.repository.AdminDashboardRepository;
import com.jobpilot.admin.repository.AdminDashboardRepository.SourceRow;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.ingestion.ConfiguredJobSource;
import com.jobpilot.ingestion.JobIngestionRepository;
import com.jobpilot.ingestion.JobIngestionService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock
    private AdminDashboardRepository repository;

    @Mock
    private JobIngestionRepository ingestionRepository;

    @Mock
    private JobIngestionService ingestionService;

    @Mock
    private AdminAuditLogService auditLogService;

    @InjectMocks
    private AdminDashboardService service;

    private UUID sourceId;
    private UUID adminId;
    private String adminEmail;

    @BeforeEach
    void setUp() {
        sourceId = UUID.randomUUID();
        adminId = UUID.randomUUID();
        adminEmail = "admin@example.test";
    }

    @Test
    void refusesToIngestDisabledSources() {
        when(repository.findSource(sourceId)).thenReturn(source(sourceId, false, "GREENHOUSE"));

        assertThatThrownBy(() -> service.triggerIngestion(sourceId, adminId, adminEmail))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Disabled sources");
        verify(ingestionService, never()).runAdminIngestion(any(), any());
        verify(auditLogService, never()).record(any(), any(), any(), any(), any(), anyMap());
    }

    @Test
    void refusesSourcesWithoutARegisteredConnector() {
        when(repository.findSource(sourceId)).thenReturn(source(sourceId, true, "MANUAL"));
        when(ingestionService.supportsSourceType("MANUAL")).thenReturn(false);
        when(ingestionRepository.findSource(sourceId))
                .thenReturn(new ConfiguredJobSource(sourceId, "MANUAL", "Manual", "board", "{}"));

        assertThatThrownBy(() -> service.triggerIngestion(sourceId, adminId, adminEmail))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("No permitted ingestion connector");
        verify(ingestionService, never()).createAdminIngestionLog(any(), any());
    }

    @Test
    void logsAndQueuesPermittedManualIngestion() {
        SourceRow source = source(sourceId, true, "GREENHOUSE");
        ConfiguredJobSource configured = new ConfiguredJobSource(
                sourceId, "GREENHOUSE", "Acme", "acme", "{}");
        UUID logId = UUID.randomUUID();
        when(repository.findSource(sourceId)).thenReturn(source);
        when(ingestionService.supportsSourceType("GREENHOUSE")).thenReturn(true);
        when(ingestionRepository.findSource(sourceId)).thenReturn(configured);
        when(ingestionService.createAdminIngestionLog(configured, adminId)).thenReturn(logId);

        var result = service.triggerIngestion(sourceId, adminId, adminEmail);

        assertThat(result.logId()).isEqualTo(logId);
        assertThat(result.status()).isEqualTo("STARTED");
        verify(auditLogService).record(
                eq(adminId), eq(adminEmail), eq("INGESTION_TRIGGERED"),
                eq("JOB_SOURCE"), eq(sourceId), anyMap());
        verify(ingestionService).runAdminIngestion(configured, logId);
    }

    @Test
    void marksJobsForReviewAndRecordsTheAdminAction() {
        UUID jobId = UUID.randomUUID();
        when(repository.findJob(jobId)).thenReturn(
                new AdminDashboardRepository.JobRow(jobId, "Backend Engineer", "Acme", "ACTIVE"));
        when(repository.markJobForReview(jobId)).thenReturn(1);

        var result = service.markJobForReview(
                jobId, "Verify employer identity.", adminId, adminEmail);

        assertThat(result.status()).isEqualTo("NEEDS_REVIEW");
        verify(auditLogService).record(
                eq(adminId), eq(adminEmail), eq("JOB_MARKED_FOR_REVIEW"),
                eq("JOB"), eq(jobId), anyMap());
    }

    private static SourceRow source(UUID id, boolean enabled, String sourceType) {
        return new SourceRow(
                id, sourceType.toLowerCase(), "Test source", sourceType, "test-board",
                enabled, Instant.parse("2026-12-01T00:00:00Z"),
                0, 0, 0, null, null, null);
    }
}
