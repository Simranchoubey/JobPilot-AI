package com.jobpilot.admin.api;

import com.jobpilot.auth.security.AuthUserPrincipal;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminAccessController {

    @GetMapping("/access-check")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> accessCheck(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return Map.of(
                "status", "ok",
                "role", principal.role().name(),
                "email", principal.email()
        );
    }
}
