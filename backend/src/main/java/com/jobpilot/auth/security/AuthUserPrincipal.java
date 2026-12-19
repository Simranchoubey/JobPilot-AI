package com.jobpilot.auth.security;

import com.jobpilot.auth.domain.UserRole;
import java.util.UUID;

public record AuthUserPrincipal(
        UUID userId,
        String email,
        UserRole role
) {
}
