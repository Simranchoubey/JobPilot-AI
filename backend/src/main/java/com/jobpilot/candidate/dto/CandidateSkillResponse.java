package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.SkillCategory;
import com.jobpilot.candidate.domain.SkillProficiency;
import java.math.BigDecimal;
import java.util.UUID;

public record CandidateSkillResponse(
        UUID id,
        UUID skillId,
        String name,
        String slug,
        SkillCategory category,
        SkillProficiency proficiency,
        BigDecimal yearsExperience
) {
}
