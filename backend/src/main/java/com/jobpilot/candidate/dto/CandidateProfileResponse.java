package com.jobpilot.candidate.dto;

import com.jobpilot.candidate.domain.AcademicYear;
import com.jobpilot.candidate.domain.DegreeLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CandidateProfileResponse(
        UUID id,
        UUID userId,
        String email,
        String fullName,
        String headline,
        String phone,
        String locationCity,
        String locationState,
        String locationCountry,
        DegreeLevel degreeLevel,
        String educationField,
        String college,
        Short graduationYear,
        AcademicYear currentAcademicYear,
        BigDecimal cgpa,
        BigDecimal percentage,
        BigDecimal experienceYears,
        String workAuthorization,
        String portfolioUrl,
        String githubUrl,
        String linkedinUrl,
        String bio,
        boolean internshipAvailable,
        Short internshipMinDurationMonths,
        Short internshipMaxDurationMonths,
        Instant createdAt,
        Instant updatedAt
) {
}
