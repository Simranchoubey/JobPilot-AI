package com.jobpilot.applications.api;

import com.jobpilot.applications.dto.ApplicationAnalyticsResponse;
import com.jobpilot.applications.dto.ApplicationEventResponse;
import com.jobpilot.applications.dto.ApplicationResponse;
import com.jobpilot.applications.dto.CreateApplicationRequest;
import com.jobpilot.applications.dto.UpdateApplicationRequest;
import com.jobpilot.applications.service.ApplicationService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.common.error.AuthenticationFailedException;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<ApplicationResponse> list(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.list(requireUserId(principal));
    }

    @GetMapping("/analytics")
    public ApplicationAnalyticsResponse analytics(
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.analytics(requireUserId(principal));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse create(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CreateApplicationRequest request) {
        return service.create(requireUserId(principal), request);
    }

    @GetMapping("/{applicationId}")
    public ApplicationResponse get(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable UUID applicationId) {
        return service.get(requireUserId(principal), applicationId);
    }

    @GetMapping("/{applicationId}/history")
    public List<ApplicationEventResponse> history(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable UUID applicationId) {
        return service.history(requireUserId(principal), applicationId);
    }

    @PatchMapping("/{applicationId}")
    public ApplicationResponse update(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable UUID applicationId,
            @Valid @RequestBody UpdateApplicationRequest request) {
        return service.update(requireUserId(principal), applicationId, request);
    }

    private static UUID requireUserId(AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return principal.userId();
    }
}
