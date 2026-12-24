package com.jobpilot.insights.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.candidate.dto.CandidateFullProfileResponse;
import com.jobpilot.candidate.dto.CandidateProfileResponse;
import com.jobpilot.candidate.dto.CandidateSkillResponse;
import com.jobpilot.candidate.dto.JobPreferencesResponse;
import com.jobpilot.candidate.service.CandidateProfileService;
import com.jobpilot.jobs.dto.JobDetailsResponse;
import com.jobpilot.jobs.dto.JobSkillRequirementResponse;
import com.jobpilot.jobs.service.JobDiscoveryService;
import com.jobpilot.insights.dto.CandidateInsightsRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class JobInsightsService {

    private final JobDiscoveryService jobService;
    private final CandidateProfileService profileService;
    private final JobPilotAiClient aiClient;
    private final ObjectMapper objectMapper;

    public JobInsightsService(
            JobDiscoveryService jobService,
            CandidateProfileService profileService,
            JobPilotAiClient aiClient,
            ObjectMapper objectMapper) {
        this.jobService = jobService;
        this.profileService = profileService;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    public JsonNode analyzeSkillGaps(
            UUID jobId, UUID userId, CandidateInsightsRequest request) {
        JobDetailsResponse job = jobService.getDetails(jobId, userId);
        CandidateFullProfileResponse candidate = profileService.getMyFullProfile(userId);
        List<JobSkillRequirementResponse> requirements = jobService.getSkillRequirements(jobId);

        List<String> required = namesFor(requirements, "required");
        List<String> preferred = namesFor(requirements, "preferred");
        List<String> optional = namesFor(requirements, "nice_to_have");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("resume_text", textOrEmpty(request.resumeText()));
        body.put("resume_skills", candidate.skills().stream().map(CandidateSkillResponse::name).toList());
        body.put("confirmed_missing_skills", request.confirmedMissingSkills() == null
                ? List.of() : request.confirmedMissingSkills());
        body.put("required_skills", required);
        body.put("preferred_skills", preferred);
        body.put("optional_skills", optional);
        body.put("job_description", job.description());
        return aiClient.post("/skill-gaps/analyze", body);
    }

    public JsonNode checkInternshipEligibility(
            UUID jobId, UUID userId, CandidateInsightsRequest request) {
        JobDetailsResponse job = jobService.getDetails(jobId, userId);
        CandidateFullProfileResponse fullProfile = profileService.getMyFullProfile(userId);
        CandidateProfileResponse profile = fullProfile.profile();
        JobPreferencesResponse preferences = fullProfile.preferences();

        Map<String, Object> candidate = new LinkedHashMap<>();
        candidate.put("graduation_year", profile.graduationYear());
        candidate.put("current_academic_year", enumName(profile.currentAcademicYear()));
        candidate.put("degree_level", enumName(profile.degreeLevel()));
        candidate.put("available_duration_min_months", profile.internshipMinDurationMonths());
        candidate.put("available_duration_max_months", profile.internshipMaxDurationMonths());
        candidate.put("internship_available", profile.internshipAvailable());
        candidate.put("experience_years", profile.experienceYears());
        candidate.put("location", candidateLocation(profile));
        candidate.put("preferred_work_modes", preferences.workModes().stream().map(Enum::name).toList());
        candidate.put("open_to_relocation", preferences.openToRelocation());
        candidate.put("skills", fullProfile.skills().stream().map(CandidateSkillResponse::name).toList());
        candidate.put("confirmed_missing_skills", request.confirmedMissingSkills() == null
                ? List.of() : request.confirmedMissingSkills());
        candidate.put("skill_inventory_complete", request.skillInventoryComplete());
        candidate.put("resume_text", textOrEmpty(request.resumeText()));

        List<JobSkillRequirementResponse> jobSkills = jobService.getSkillRequirements(jobId);
        JsonNode explicitRequirements = parseJson(jobService.getEligibilityRequirements(jobId));
        Map<String, Object> requirements = new LinkedHashMap<>();
        requirements.put("graduation_year_min", integerOrNull(explicitRequirements, "graduationYearMin"));
        requirements.put("graduation_year_max", integerOrNull(explicitRequirements, "graduationYearMax"));
        requirements.put("academic_years", stringList(explicitRequirements, "academicYears"));
        requirements.put("degree_levels", stringList(explicitRequirements, "requiredDegreeLevels"));
        requirements.put("duration_min_months", integerOrNull(explicitRequirements, "durationMinMonths"));
        requirements.put("duration_max_months", integerOrNull(explicitRequirements, "durationMaxMonths"));
        requirements.put("minimum_experience_years", job.minExperienceYears() != null
                ? job.minExperienceYears()
                : numberOrNull(explicitRequirements, "minimumExperienceYears"));
        requirements.put("locations", mergeLists(
                stringList(explicitRequirements, "locations"),
                isRemote(job.workMode()) ? List.of() : nonEmptyList(job.location())));
        requirements.put("work_modes", mergeLists(
                stringList(explicitRequirements, "workModes"),
                isUnknown(job.workMode()) ? List.of() : List.of(job.workMode())));
        requirements.put("technical_skills", mergeLists(
                stringList(explicitRequirements, "requiredTechnicalSkills"),
                jobSkills.stream()
                        .filter(skill -> "required".equals(skill.importance()))
                        .map(JobSkillRequirementResponse::name)
                        .toList()));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("candidate", candidate);
        body.put("requirements", requirements);
        body.put("job_description", job.description());
        return aiClient.post("/internship-eligibility/evaluate", body);
    }

    private static List<String> namesFor(List<JobSkillRequirementResponse> skills, String importance) {
        return skills.stream()
                .filter(skill -> importance.equals(skill.importance()))
                .map(JobSkillRequirementResponse::name)
                .toList();
    }

    private static String textOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static String candidateLocation(CandidateProfileResponse profile) {
        List<String> parts = new ArrayList<>();
        addIfPresent(parts, profile.locationCity());
        addIfPresent(parts, profile.locationState());
        addIfPresent(parts, profile.locationCountry());
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static void addIfPresent(List<String> values, String value) {
        if (value != null && !value.isBlank()) {
            values.add(value.trim());
        }
    }

    private static List<String> nonEmptyList(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value);
    }

    private static boolean isRemote(String workMode) {
        return "REMOTE".equalsIgnoreCase(workMode);
    }

    private static boolean isUnknown(String value) {
        return value == null || "UNKNOWN".equalsIgnoreCase(value);
    }

    private JsonNode parseJson(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Stored internship requirements are not valid JSON.", exception);
        }
    }

    private static Integer integerOrNull(JsonNode node, String fieldName) {
        JsonNode value = node.get(fieldName);
        return value != null && value.canConvertToInt() ? value.intValue() : null;
    }

    private static Double numberOrNull(JsonNode node, String fieldName) {
        JsonNode value = node.get(fieldName);
        return value != null && value.isNumber() ? value.doubleValue() : null;
    }

    private static List<String> stringList(JsonNode node, String fieldName) {
        JsonNode values = node.get(fieldName);
        if (values == null || !values.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        values.forEach(value -> {
            if (value.isTextual() && !value.asText().isBlank()) {
                result.add(value.asText());
            }
        });
        return List.copyOf(result);
    }

    private static List<String> mergeLists(List<String> first, List<String> second) {
        return java.util.stream.Stream.concat(first.stream(), second.stream())
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .toList();
    }
}
