package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.SkillCategory;
import com.jobpilot.candidate.domain.SkillProficiency;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CandidateSkillItemRequest(
        @NotBlank(message = "Skill name is required.")
        @Size(min = 1, max = 120, message = "Skill name must be at most 120 characters.")
        String name,

        SkillCategory category,

        SkillProficiency proficiency,

        @DecimalMin(value = "0.0", message = "Years of experience cannot be negative.")
        @DecimalMax(value = "80.0", message = "Years of experience must be at most 80.0.")
        BigDecimal yearsExperience
) {
}
