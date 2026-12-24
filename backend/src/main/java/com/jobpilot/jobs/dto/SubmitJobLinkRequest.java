package com.jobpilot.jobs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitJobLinkRequest(
        @NotBlank @Size(max = 2048) String url,
        @Size(max = 300) String title,
        @Size(max = 200) String companyName,
        @Size(max = 250) String location,
        @Size(max = 30000) String description) {
}
