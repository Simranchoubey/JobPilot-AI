package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.AcademicYear;
import com.jobpilot.candidate.domain.DegreeLevel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CandidateProfileRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 200, message = "Full name must be between 2 and 200 characters.")
        String fullName,

        @Size(max = 300, message = "Headline must be at most 300 characters.")
        String headline,

        @Size(max = 40, message = "Phone number must be at most 40 characters.")
        @Pattern(
                regexp = "^$|^[+0-9()\\-\\s]{6,40}$",
                message = "Enter a valid phone number."
        )
        String phone,

        @Size(max = 120, message = "City must be at most 120 characters.")
        String locationCity,

        @Size(max = 120, message = "State must be at most 120 characters.")
        String locationState,

        @Size(max = 120, message = "Country must be at most 120 characters.")
        String locationCountry,

        DegreeLevel degreeLevel,

        @Size(max = 200, message = "Education / field of study must be at most 200 characters.")
        String educationField,

        @Size(max = 250, message = "College name must be at most 250 characters.")
        String college,

        @Min(value = 1950, message = "Graduation year must be 1950 or later.")
        @Max(value = 2100, message = "Graduation year must be 2100 or earlier.")
        Short graduationYear,

        AcademicYear currentAcademicYear,

        @DecimalMin(value = "0.00", message = "CGPA cannot be negative.")
        @DecimalMax(value = "10.00", message = "CGPA must be at most 10.00.")
        BigDecimal cgpa,

        @DecimalMin(value = "0.00", message = "Percentage cannot be negative.")
        @DecimalMax(value = "100.00", message = "Percentage must be at most 100.00.")
        BigDecimal percentage,

        @DecimalMin(value = "0.0", message = "Experience years cannot be negative.")
        @DecimalMax(value = "80.0", message = "Experience years must be at most 80.0.")
        BigDecimal experienceYears,

        @Size(max = 120, message = "Work authorization must be at most 120 characters.")
        String workAuthorization,

        @Size(max = 500, message = "Portfolio URL must be at most 500 characters.")
        @Pattern(regexp = "^$|^https?://.+$", message = "Portfolio URL must start with http:// or https://.")
        String portfolioUrl,

        @Size(max = 500, message = "GitHub URL must be at most 500 characters.")
        @Pattern(regexp = "^$|^https?://.+$", message = "GitHub URL must start with http:// or https://.")
        String githubUrl,

        @Size(max = 500, message = "LinkedIn URL must be at most 500 characters.")
        @Pattern(regexp = "^$|^https?://.+$", message = "LinkedIn URL must start with http:// or https://.")
        String linkedinUrl,

        @Size(max = 2000, message = "Bio must be at most 2000 characters.")
        String bio,

        boolean internshipAvailable,

        @Min(value = 1, message = "Minimum internship duration must be at least 1 month.")
        @Max(value = 24, message = "Minimum internship duration must be at most 24 months.")
        Short internshipMinDurationMonths,

        @Min(value = 1, message = "Maximum internship duration must be at least 1 month.")
        @Max(value = 24, message = "Maximum internship duration must be at most 24 months.")
        Short internshipMaxDurationMonths
) {
    @AssertTrue(message = "Maximum internship duration must be greater than or equal to minimum duration.")
    public boolean isInternshipDurationRangeValid() {
        if (internshipMinDurationMonths == null || internshipMaxDurationMonths == null) {
            return true;
        }
        return internshipMaxDurationMonths >= internshipMinDurationMonths;
    }
}
