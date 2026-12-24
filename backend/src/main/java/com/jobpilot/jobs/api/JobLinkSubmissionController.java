package com.jobpilot.jobs.api;

import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.common.error.AuthenticationFailedException;
import com.jobpilot.jobs.dto.JobLinkSubmissionResponse;
import com.jobpilot.jobs.dto.SubmitJobDetailsRequest;
import com.jobpilot.jobs.dto.SubmitJobLinkRequest;
import com.jobpilot.jobs.service.JobLinkSubmissionService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/jobs/submit-link")
public class JobLinkSubmissionController {

    private final JobLinkSubmissionService service;

    public JobLinkSubmissionController(JobLinkSubmissionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobLinkSubmissionResponse submit(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody SubmitJobLinkRequest request) {
        return service.submit(requireUserId(principal), request);
    }

    @GetMapping("/{submissionId}")
    public JobLinkSubmissionResponse getStatus(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable UUID submissionId) {
        return service.get(requireUserId(principal), submissionId);
    }

    @PostMapping("/{submissionId}/details")
    public JobLinkSubmissionResponse addDetails(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody SubmitJobDetailsRequest request) {
        return service.addDetails(requireUserId(principal), submissionId, request);
    }

    private static UUID requireUserId(AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return principal.userId();
    }
}
