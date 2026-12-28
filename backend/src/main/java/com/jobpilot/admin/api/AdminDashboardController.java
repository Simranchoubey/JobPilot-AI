package com.jobpilot.admin.api;

import com.jobpilot.admin.service.AdminDashboardService;
import com.jobpilot.admin.service.AdminDashboardService.AdminAction;
import com.jobpilot.admin.service.AdminDashboardService.ApiError;
import com.jobpilot.admin.service.AdminDashboardService.DashboardResponse;
import com.jobpilot.admin.service.AdminDashboardService.IngestionLog;
import com.jobpilot.admin.service.AdminDashboardService.IngestionTriggered;
import com.jobpilot.admin.service.AdminDashboardService.JobReviewUpdate;
import com.jobpilot.admin.service.AdminDashboardService.SourceHealth;
import com.jobpilot.admin.service.AdminDashboardService.SourceUpdate;
import com.jobpilot.auth.security.AuthUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final AdminDashboardService service;

    public AdminDashboardController(AdminDashboardService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return service.dashboard();
    }

    @GetMapping("/ingestion-logs")
    public List<IngestionLog> ingestionLogs(@RequestParam(defaultValue = "50") int limit) {
        return service.ingestionLogs(limit);
    }

    @GetMapping("/api-errors")
    public List<ApiError> apiErrors(@RequestParam(defaultValue = "50") int limit) {
        return service.apiErrors(limit);
    }

    @GetMapping("/audit-log")
    public List<AdminAction> auditLog() {
        return service.auditLog();
    }

    @GetMapping("/sources")
    public List<SourceHealth> sources() {
        return service.listSources();
    }

    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceHealth createSource(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody UpsertSourceRequest request) {
        return service.createSource(
                request.companyName(),
                request.sourceType(),
                request.boardIdentifier(),
                request.baseUrl(),
                request.country(),
                request.enabled(),
                request.syncIntervalMinutes(),
                principal.userId(),
                principal.email());
    }

    @PutMapping("/sources/{sourceId}")
    public SourceHealth updateSourceDetails(
            @PathVariable UUID sourceId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody UpsertSourceRequest request) {
        return service.updateSourceDetails(
                sourceId,
                request.companyName(),
                request.sourceType(),
                request.boardIdentifier(),
                request.baseUrl(),
                request.country(),
                request.enabled(),
                request.syncIntervalMinutes(),
                principal.userId(),
                principal.email());
    }

    @DeleteMapping("/sources/{sourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSource(
            @PathVariable UUID sourceId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        service.deleteSource(sourceId, principal.userId(), principal.email());
    }

    @PostMapping("/ingestions/trigger-all")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public List<IngestionTriggered> triggerAllIngestions(
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.triggerAllEnabledIngestions(principal.userId(), principal.email());
    }

    @PatchMapping("/sources/{sourceId}")
    public SourceUpdate updateSource(
            @PathVariable UUID sourceId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody SourceEnabledRequest request) {
        return service.updateSource(
                sourceId, request.enabled(), principal.userId(), principal.email());
    }

    @PostMapping("/sources/{sourceId}/ingestions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public IngestionTriggered triggerIngestion(
            @PathVariable UUID sourceId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.triggerIngestion(sourceId, principal.userId(), principal.email());
    }

    @PostMapping("/jobs/{jobId}/mark-for-review")
    public JobReviewUpdate markJobForReview(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody MarkForReviewRequest request) {
        return service.markJobForReview(
                jobId, request.notes(), principal.userId(), principal.email());
    }

    public record UpsertSourceRequest(
            @NotBlank @Size(max = 150) String companyName,
            @NotBlank @Size(max = 32) String sourceType,
            @Size(max = 200) String boardIdentifier,
            @Size(max = 1000) String baseUrl,
            @Size(max = 120) String country,
            Boolean enabled,
            @Min(15) Integer syncIntervalMinutes) {
    }

    public record SourceEnabledRequest(@NotNull Boolean enabled) {
    }

    public record MarkForReviewRequest(
            @NotBlank @Size(max = 4000) String notes) {
    }
}
