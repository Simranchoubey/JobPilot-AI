package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.EmploymentType;
import com.jobpilot.candidate.domain.ExperienceLevel;
import com.jobpilot.candidate.domain.WorkMode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record JobPreferencesResponse(
        List<String> desiredRoles,
        List<String> preferredLocations,
        List<WorkMode> workModes,
        List<EmploymentType> employmentTypes,
        List<ExperienceLevel> experienceLevels,
        BigDecimal minSalary,
        String salaryCurrency,
        boolean openToRelocation,
        List<String> excludedCompanies,
        Instant updatedAt
) {
}
