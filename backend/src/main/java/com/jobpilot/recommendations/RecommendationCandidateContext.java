package com.jobpilot.recommendations;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record RecommendationCandidateContext(
        Set<String> skills,
        BigDecimal experienceYears,
        List<String> desiredRoles,
        List<String> preferredLocations,
        List<String> employmentTypes,
        List<String> workModes,
        List<String> excludedCompanies,
        boolean openToRelocation,
        Integer internshipMinDurationMonths,
        Integer internshipMaxDurationMonths,
        List<SavedJobProfile> savedJobs,
        Set<UUID> appliedJobIds) {

    public RecommendationCandidateContext {
        skills = Set.copyOf(skills);
        desiredRoles = List.copyOf(desiredRoles);
        preferredLocations = List.copyOf(preferredLocations);
        employmentTypes = List.copyOf(employmentTypes);
        workModes = List.copyOf(workModes);
        excludedCompanies = List.copyOf(excludedCompanies);
        savedJobs = List.copyOf(savedJobs);
        appliedJobIds = Set.copyOf(appliedJobIds);
    }

    public record SavedJobProfile(String title, Set<String> skills) {
        public SavedJobProfile {
            skills = Set.copyOf(skills);
        }
    }
}
