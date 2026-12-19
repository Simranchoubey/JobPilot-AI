package com.jobpilot.auth.dto;

public record CsrfResponse(
        String headerName,
        String token
) {
}
