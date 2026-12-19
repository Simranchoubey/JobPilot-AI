package com.jobpilot.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CandidateSkillsUpdateRequest(
        @NotNull(message = "Skills list is required.")
        @Size(max = 100, message = "You can list at most 100 skills.")
        List<@Valid CandidateSkillItemRequest> skills
) {
}
