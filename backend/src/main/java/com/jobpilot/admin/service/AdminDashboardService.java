package com.jobpilot.admin.service;

import com.jobpilot.admin.repository.AdminDashboardRepository;
import com.jobpilot.admin.repository.AdminDashboardRepository.ApiErrorRow;
import com.jobpilot.admin.repository.AdminDashboardRepository.AuditRow;
import com.jobpilot.admin.repository.AdminDashboardRepository.DailyIngestionRow;
import com.jobpilot.admin.repository.AdminDashboardRepository.IngestionLogRow;
import com.jobpilot.admin.repository.AdminDashboardRepository.SourceRow;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.ConflictException;
import com.jobpilot.common.error.NotFoundException;
import com.jobpilot.ingestion.ConfiguredJobSource;
import com.jobpilot.ingestion.JobIngestionRepository;
import com.jobpilot.ingestion.JobIngestionService;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminDashboardService {

    private static final int DEFAULT_LOG_LIMIT = 25;
    private static final int MAX_LOG_LIMIT = 200;
    private static final Set<String> ALLOWED_SOURCE_TYPES = Set.of(
            "GREENHOUSE", "LEVER", "ASHBY", "WORKDAY", "LINKEDIN",
            "SMARTRECRUITERS", "PERSONIO", "PINPOINT", "RECRUITEE", "WORKABLE", "TEAMTAILOR",
            "RSS", "CAREER_PAGE", "PUBLIC_API");
    private static final Set<String> CREDENTIAL_REQUIRED_TYPES = Set.of("TEAMTAILOR", "LINKEDIN");

    private final AdminDashboardRepository repository;
    private final JobIngestionRepository ingestionRepository;
    private final JobIngestionService ingestionService;
    private final AdminAuditLogService auditLogService;

    public AdminDashboardService(
            AdminDashboardRepository repository,
            JobIngestionRepository ingestionRepository,
            JobIngestionService ingestionService,
            AdminAuditLogService auditLogService) {
        this.repository = repository;
        this.ingestionRepository = ingestionRepository;
        this.ingestionService = ingestionService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        var counts = repository.dashboardCounts();
        return new DashboardResponse(
                new Metrics(
                        counts.registeredUsers(),
                        counts.activeJobs(),
                        counts.newJobs24Hours(),
                        counts.duplicateRecords(),
                        counts.expiredJobs(),
                        counts.failedIngestionRuns30Days(),
                        counts.suspiciousReports(),
                        counts.pendingRiskReviews(),
                        counts.apiErrors24Hours(),
                        counts.jobsMarkedForReview()),
                new PlatformUsage(
                        counts.activeUsers(),
                        counts.trackedApplications(),
                        counts.savedJobs(),
                        counts.resumes(),
                        counts.newUsers30Days()),
                repository.findSources().stream().map(this::sourceResponse).toList(),
                dailyIngestion(),
                repository.findIngestionLogs(DEFAULT_LOG_LIMIT).stream()
                        .map(AdminDashboardService::ingestionResponse).toList(),
                repository.findApiErrors(DEFAULT_LOG_LIMIT).stream()
                        .map(AdminDashboardService::apiErrorResponse).toList(),
                repository.findRecentAdminActions(10).stream()
                        .map(AdminDashboardService::auditResponse).toList());
    }

    @Transactional(readOnly = true)
    public List<IngestionLog> ingestionLogs(int requestedLimit) {
        return repository.findIngestionLogs(boundedLimit(requestedLimit)).stream()
                .map(AdminDashboardService::ingestionResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ApiError> apiErrors(int requestedLimit) {
        return repository.findApiErrors(boundedLimit(requestedLimit)).stream()
                .map(AdminDashboardService::apiErrorResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminAction> auditLog() {
        return repository.findRecentAdminActions(100).stream()
                .map(AdminDashboardService::auditResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SourceHealth> listSources() {
        return repository.findSources().stream().map(this::sourceResponse).toList();
    }

    @Transactional
    public SourceHealth createSource(
            String companyName,
            String sourceType,
            String boardIdentifier,
            String baseUrl,
            String country,
            Boolean enabled,
            Integer syncIntervalMinutes,
            UUID adminId,
            String adminEmail) {
        String normalizedType = normalizeSourceType(sourceType);
        String trimmedName = companyName.trim();
        String trimmedBoard = trimToNull(boardIdentifier);
        String trimmedBaseUrl = trimToNull(baseUrl);
        String trimmedCountry = trimToNull(country);
        boolean isEnabled = enabled == null || enabled;
        Integer interval = validateSyncInterval(syncIntervalMinutes);
        String code = buildSourceCode(normalizedType, trimmedName, trimmedBoard);

        UUID sourceId;
        try {
            sourceId = repository.createSource(
                    code, trimmedName, normalizedType, trimmedBoard, trimmedBaseUrl,
                    trimmedCountry, isEnabled, interval);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("A job source with this code or board identifier already exists.");
        }

        auditLogService.record(
                adminId,
                adminEmail,
                "SOURCE_CREATED",
                "JOB_SOURCE",
                sourceId,
                Map.of("sourceCode", code, "sourceType", normalizedType, "companyName", trimmedName));
        return sourceResponse(findSource(sourceId));
    }

    @Transactional
    public SourceHealth updateSourceDetails(
            UUID sourceId,
            String companyName,
            String sourceType,
            String boardIdentifier,
            String baseUrl,
            String country,
            Boolean enabled,
            Integer syncIntervalMinutes,
            UUID adminId,
            String adminEmail) {
        SourceRow existing = findSource(sourceId);
        String normalizedType = normalizeSourceType(sourceType);
        String trimmedName = companyName.trim();
        String trimmedBoard = trimToNull(boardIdentifier);
        String trimmedBaseUrl = trimToNull(baseUrl);
        String trimmedCountry = trimToNull(country);
        boolean isEnabled = enabled == null ? existing.enabled() : enabled;
        Integer interval = validateSyncInterval(syncIntervalMinutes);

        try {
            repository.updateSourceDetails(
                    sourceId, trimmedName, normalizedType, trimmedBoard, trimmedBaseUrl,
                    trimmedCountry, isEnabled, interval);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("Another job source already uses this board identifier.");
        }

        auditLogService.record(
                adminId,
                adminEmail,
                "SOURCE_UPDATED",
                "JOB_SOURCE",
                sourceId,
                Map.of("sourceCode", existing.code(), "sourceType", normalizedType, "enabled", isEnabled));
        return sourceResponse(findSource(sourceId));
    }

    @Transactional
    public void deleteSource(UUID sourceId, UUID adminId, String adminEmail) {
        SourceRow existing = findSource(sourceId);
        try {
            if (repository.deleteSource(sourceId) == 0) {
                throw new NotFoundException("Job source not found.");
            }
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(
                    "This source has linked jobs and cannot be deleted; disable it instead.");
        }
        auditLogService.record(
                adminId,
                adminEmail,
                "SOURCE_DELETED",
                "JOB_SOURCE",
                sourceId,
                Map.of("sourceCode", existing.code()));
    }

    public List<IngestionTriggered> triggerAllEnabledIngestions(UUID adminId, String adminEmail) {
        List<ConfiguredJobSource> enabledSources = ingestionRepository.findAllEnabledSourcesForManualSync();
        List<IngestionTriggered> triggered = new ArrayList<>();
        for (ConfiguredJobSource configuredSource : enabledSources) {
            if (!ingestionService.supportsSourceType(configuredSource.sourceType())) {
                continue;
            }
            auditLogService.record(
                    adminId,
                    adminEmail,
                    "INGESTION_TRIGGERED",
                    "JOB_SOURCE",
                    configuredSource.id(),
                    Map.of("sourceType", configuredSource.sourceType(), "triggerType", "MANUAL_ADMIN_ALL"));
            UUID logId = ingestionService.createAdminIngestionLog(configuredSource, adminId);
            try {
                ingestionService.runAdminIngestion(configuredSource, logId);
                triggered.add(new IngestionTriggered(logId, "STARTED"));
            } catch (TaskRejectedException exception) {
                ingestionRepository.finishIngestionLog(
                        logId, "FAILED", 0, 0, 0, 0, 0, 1, "The ingestion queue is full.");
                break;
            }
        }
        return triggered;
    }

    @Transactional
    public SourceUpdate updateSource(
            UUID sourceId,
            boolean enabled,
            UUID adminId,
            String adminEmail) {
        SourceRow source = findSource(sourceId);
        if (source.enabled() != enabled) {
            repository.updateSourceEnabled(sourceId, enabled);
            auditLogService.record(
                    adminId,
                    adminEmail,
                    enabled ? "SOURCE_ENABLED" : "SOURCE_DISABLED",
                    "JOB_SOURCE",
                    sourceId,
                    Map.of("enabled", enabled, "sourceCode", source.code()));
        }
        return new SourceUpdate(sourceId, enabled);
    }

    public IngestionTriggered triggerIngestion(UUID sourceId, UUID adminId, String adminEmail) {
        SourceRow source = findSource(sourceId);
        if (!source.enabled()) {
            throw new BadRequestException("Disabled sources cannot be ingested.");
        }
        ConfiguredJobSource configuredSource = ingestionRepository.findSource(sourceId);
        if (configuredSource == null || !ingestionService.supportsSourceType(source.sourceType())) {
            throw new BadRequestException("No permitted ingestion connector is configured for this source.");
        }

        auditLogService.record(
                adminId,
                adminEmail,
                "INGESTION_TRIGGERED",
                "JOB_SOURCE",
                sourceId,
                Map.of("sourceCode", source.code(), "triggerType", "MANUAL_ADMIN"));
        UUID logId = ingestionService.createAdminIngestionLog(configuredSource, adminId);
        try {
            ingestionService.runAdminIngestion(configuredSource, logId);
        } catch (TaskRejectedException exception) {
            ingestionRepository.finishIngestionLog(
                    logId, "FAILED", 0, 0, 0, 0, 0, 1, "The ingestion queue is full.");
            throw new BadRequestException("The ingestion queue is full. Try again shortly.");
        }
        return new IngestionTriggered(logId, "STARTED");
    }

    @Transactional
    public JobReviewUpdate markJobForReview(
            UUID jobId,
            String notes,
            UUID adminId,
            String adminEmail) {
        var job = repository.findJob(jobId);
        if (job == null) {
            throw new NotFoundException("Job listing not found.");
        }
        if (!"NEEDS_REVIEW".equals(job.status())) {
            if (repository.markJobForReview(jobId) == 0) {
                throw new BadRequestException("This job cannot be marked for review in its current status.");
            }
        }
        auditLogService.record(
                adminId,
                adminEmail,
                "JOB_MARKED_FOR_REVIEW",
                "JOB",
                jobId,
                Map.of("notes", notes));
        return new JobReviewUpdate(job.id(), job.title(), job.companyName(), "NEEDS_REVIEW");
    }

    private SourceHealth sourceResponse(SourceRow row) {
        String health;
        if (!row.enabled()) {
            health = "PAUSED";
        } else if ("STARTED".equals(row.latestRunStatus())) {
            health = "RUNNING";
        } else if ("SUCCEEDED".equals(row.latestRunStatus())) {
            health = "HEALTHY";
        } else if (row.latestRunStatus() == null) {
            health = "UNKNOWN";
        } else {
            health = "DEGRADED";
        }
        return new SourceHealth(
                row.id(),
                row.code(),
                row.name(),
                row.sourceType(),
                row.boardIdentifier(),
                row.enabled(),
                ingestionService.supportsSourceType(row.sourceType()),
                row.jobCount(),
                row.activeJobCount(),
                row.newJobs24Hours(),
                row.lastSyncedAt(),
                row.latestRunAt(),
                row.latestRunStatus(),
                health,
                row.latestErrorSummary(),
                CREDENTIAL_REQUIRED_TYPES.contains(row.sourceType()));
    }

    private List<DailyActivity> dailyIngestion() {
        Map<LocalDate, DailyIngestionRow> byDay = new HashMap<>();
        repository.findDailyIngestion().forEach(row -> byDay.put(row.day(), row));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<DailyActivity> days = new ArrayList<>(14);
        for (int offset = 13; offset >= 0; offset--) {
            LocalDate day = today.minusDays(offset);
            DailyIngestionRow row = byDay.get(day);
            days.add(row == null
                    ? new DailyActivity(day, 0, 0, 0, 0)
                    : new DailyActivity(
                            row.day(), row.fetched(), row.created(), row.duplicates(), row.errors()));
        }
        return List.copyOf(days);
    }

    private static String normalizeSourceType(String sourceType) {
        if (sourceType == null || sourceType.isBlank()) {
            throw new BadRequestException("Source type is required.");
        }
        String normalized = sourceType.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SOURCE_TYPES.contains(normalized)) {
            throw new BadRequestException("Unsupported source type: " + sourceType);
        }
        return normalized;
    }

    private static Integer validateSyncInterval(Integer interval) {
        if (interval != null && interval < 15) {
            throw new BadRequestException("Sync interval must be at least 15 minutes.");
        }
        return interval;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String buildSourceCode(String sourceType, String companyName, String boardIdentifier) {
        String base = (boardIdentifier != null ? boardIdentifier : companyName)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = UUID.randomUUID().toString().substring(0, 8);
        }
        String prefix = sourceType.toLowerCase(Locale.ROOT) + "-";
        String code = prefix + base;
        return code.length() > 64 ? code.substring(0, 64) : code;
    }

    private SourceRow findSource(UUID sourceId) {
        SourceRow source = repository.findSource(sourceId);
        if (source == null) {
            throw new NotFoundException("Job source not found.");
        }
        return source;
    }

    private static int boundedLimit(int limit) {
        if (limit < 1 || limit > MAX_LOG_LIMIT) {
            throw new BadRequestException("Limit must be between 1 and 200.");
        }
        return limit;
    }

    private static IngestionLog ingestionResponse(IngestionLogRow row) {
        return new IngestionLog(
                row.id(), row.sourceName(), row.sourceType(), row.boardIdentifier(),
                row.triggerType(), row.status(), row.fetched(), row.created(), row.updated(),
                row.duplicates(), row.reviewRequired(), row.errors(), row.errorSummary(),
                row.startedAt(), row.finishedAt());
    }

    private static ApiError apiErrorResponse(ApiErrorRow row) {
        return new ApiError(
                row.id(), row.method(), row.path(), row.statusCode(), row.occurredAt(), row.userEmail());
    }

    private static AdminAction auditResponse(AuditRow row) {
        return new AdminAction(
                row.id(), row.actorEmail(), row.actionType(), row.entityType(),
                row.entityId(), row.occurredAt());
    }

    public record DashboardResponse(
            Metrics metrics,
            PlatformUsage usage,
            List<SourceHealth> sources,
            List<DailyActivity> dailyActivity,
            List<IngestionLog> recentIngestion,
            List<ApiError> recentApiErrors,
            List<AdminAction> recentAdminActions) {
    }

    public record Metrics(
            long registeredUsers,
            long activeJobs,
            long newJobs24Hours,
            long duplicateRecords,
            long expiredJobs,
            long failedIngestionRuns30Days,
            long suspiciousReports,
            long pendingRiskReviews,
            long apiErrors24Hours,
            long jobsMarkedForReview) {
    }

    public record PlatformUsage(
            long activeUsers,
            long trackedApplications,
            long savedJobs,
            long resumes,
            long newUsers30Days) {
    }

    public record SourceHealth(
            UUID id,
            String code,
            String name,
            String sourceType,
            String boardIdentifier,
            boolean enabled,
            boolean connectorAvailable,
            long jobCount,
            long activeJobCount,
            long newJobs24Hours,
            java.time.Instant lastSyncedAt,
            java.time.Instant latestRunAt,
            String latestRunStatus,
            String health,
            String latestErrorSummary,
            boolean requiresCredentials) {
    }

    public record DailyActivity(
            LocalDate day,
            long fetched,
            long created,
            long duplicates,
            long errors) {
    }

    public record IngestionLog(
            UUID id,
            String sourceName,
            String sourceType,
            String boardIdentifier,
            String triggerType,
            String status,
            long fetched,
            long created,
            long updated,
            long duplicates,
            long reviewRequired,
            long errors,
            String errorSummary,
            java.time.Instant startedAt,
            java.time.Instant finishedAt) {
    }

    public record ApiError(
            UUID id,
            String method,
            String path,
            int statusCode,
            java.time.Instant occurredAt,
            String userEmail) {
    }

    public record AdminAction(
            UUID id,
            String actorEmail,
            String actionType,
            String entityType,
            UUID entityId,
            java.time.Instant occurredAt) {
    }

    public record SourceUpdate(UUID sourceId, boolean enabled) {
    }

    public record IngestionTriggered(UUID logId, String status) {
    }

    public record JobReviewUpdate(UUID jobId, String title, String companyName, String status) {
    }
}
