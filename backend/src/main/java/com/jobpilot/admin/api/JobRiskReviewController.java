package com.jobpilot.admin.api;

import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.admin.service.JobRiskReviewService;
import com.jobpilot.admin.service.JobRiskReviewService.JobRiskAssessmentResponse;
import com.jobpilot.admin.service.JobRiskReviewService.UnassessedJobResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/job-risk-assessments")
@PreAuthorize("hasRole('ADMIN')")
public class JobRiskReviewController {

    private final JobRiskReviewService service;

    public JobRiskReviewController(JobRiskReviewService service) {
        this.service = service;
    }

    @GetMapping
    public List<JobRiskAssessmentResponse> assessments(
            @RequestParam(defaultValue = "UNREVIEWED") String reviewStatus) {
        return service.findAssessments(reviewStatus);
    }

    @GetMapping("/unassessed-jobs")
    public List<UnassessedJobResponse> unassessedJobs() {
        return service.findUnassessedJobs();
    }

    @PostMapping("/{jobId}/assess")
    public JobRiskAssessmentResponse assess(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.assess(jobId, principal.userId(), principal.email());
    }

    @PatchMapping("/{assessmentId}/review")
    public JobRiskAssessmentResponse review(
            @PathVariable UUID assessmentId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody ReviewRequest request) {
        return service.review(
                assessmentId, principal.userId(), principal.email(),
                request.reviewStatus(), request.notes());
    }

    public record ReviewRequest(
            @NotBlank String reviewStatus,
            @Size(max = 4000)
            String notes) {
    }
}
