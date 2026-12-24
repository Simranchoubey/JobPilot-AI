package com.jobpilot.jobs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitJobDetailsRequest(
        @NotBlank @Size(max = 300) String title,
        @NotBlank @Size(max = 200) String companyName,
        @Size(max = 250) String location,
        @NotBlank @Size(max = 30000) String description) {
}
