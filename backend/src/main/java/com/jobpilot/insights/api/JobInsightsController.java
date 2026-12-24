package com.jobpilot.insights.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.common.error.AuthenticationFailedException;
import com.jobpilot.insights.dto.CandidateInsightsRequest;
import com.jobpilot.insights.service.JobInsightsService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs/{jobId}")
public class JobInsightsController {

    private final JobInsightsService service;

    public JobInsightsController(JobInsightsService service) {
        this.service = service;
    }

    @PostMapping("/skill-gaps/analyze")
    public JsonNode analyzeSkillGaps(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateInsightsRequest request) {
        return service.analyzeSkillGaps(jobId, requireUserId(principal), request);
    }

    @PostMapping("/internship-eligibility/evaluate")
    public JsonNode evaluateInternshipEligibility(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateInsightsRequest request) {
        return service.checkInternshipEligibility(jobId, requireUserId(principal), request);
    }

    private static UUID requireUserId(AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return principal.userId();
    }
}
