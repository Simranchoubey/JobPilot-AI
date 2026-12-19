package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.EmploymentType;
import com.jobpilot.candidate.domain.ExperienceLevel;
import com.jobpilot.candidate.domain.WorkMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record JobPreferencesRequest(
        @Size(max = 30, message = "You can specify at most 30 preferred roles.")
        List<@NotBlank(message = "Role name cannot be blank.") @Size(max = 120) String> desiredRoles,

        @Size(max = 30, message = "You can specify at most 30 preferred locations.")
        List<@NotBlank(message = "Location cannot be blank.") @Size(max = 120) String> preferredLocations,

        @Size(max = 3, message = "At most 3 work modes are supported.")
        List<WorkMode> workModes,

        @Size(max = 5, message = "At most 5 employment types are supported.")
        List<EmploymentType> employmentTypes,

        @Size(max = 5, message = "At most 5 experience levels are supported.")
        List<ExperienceLevel> experienceLevels,

        @DecimalMin(value = "0.00", message = "Expected salary or stipend cannot be negative.")
        BigDecimal minSalary,

        @Pattern(regexp = "^$|^[A-Za-z]{3}$", message = "Currency must be a 3-letter ISO code (e.g. INR, USD).")
        String salaryCurrency,

        boolean openToRelocation,

        @Size(max = 50, message = "You can exclude at most 50 companies.")
        List<@NotBlank(message = "Company name cannot be blank.") @Size(max = 150) String> excludedCompanies
) {
}
