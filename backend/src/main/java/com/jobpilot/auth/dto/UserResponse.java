package com.jobpilot.auth.dto;

import com.jobpilot.auth.domain.AccountStatus;
import com.jobpilot.auth.domain.UserRole;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        UserRole role,
        AccountStatus accountStatus,
        Instant createdAt
) {
}
