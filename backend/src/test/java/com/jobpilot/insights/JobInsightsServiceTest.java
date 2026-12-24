package com.jobpilot.insights;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.candidate.domain.AcademicYear;
import com.jobpilot.candidate.domain.DegreeLevel;
import com.jobpilot.candidate.domain.EmploymentType;
import com.jobpilot.candidate.domain.ExperienceLevel;
import com.jobpilot.candidate.domain.SkillCategory;
import com.jobpilot.candidate.domain.SkillProficiency;
import com.jobpilot.candidate.domain.WorkMode;
import com.jobpilot.candidate.dto.CandidateFullProfileResponse;
import com.jobpilot.candidate.dto.CandidateProfileResponse;
import com.jobpilot.candidate.dto.CandidateSkillResponse;
import com.jobpilot.candidate.dto.JobPreferencesResponse;
import com.jobpilot.candidate.service.CandidateProfileService;
import com.jobpilot.jobs.dto.JobDetailsResponse;
import com.jobpilot.jobs.dto.JobSkillRequirementResponse;
import com.jobpilot.jobs.service.JobDiscoveryService;
import com.jobpilot.insights.dto.CandidateInsightsRequest;
import com.jobpilot.insights.service.JobInsightsService;
import com.jobpilot.insights.service.JobPilotAiClient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class JobInsightsServiceTest {

    private final UUID userId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();
    private final JobDiscoveryService jobService = org.mockito.Mockito.mock(JobDiscoveryService.class);
    private final CandidateProfileService profileService = org.mockito.Mockito.mock(CandidateProfileService.class);
    private final JobPilotAiClient aiClient = org.mockito.Mockito.mock(JobPilotAiClient.class);
    private final JobInsightsService service =
            new JobInsightsService(jobService, profileService, aiClient, new ObjectMapper());

    @Test
    void forwardsStructuredSkillsAndResumeEvidenceToSkillAnalyzer() throws Exception {
        when(jobService.getDetails(jobId, userId)).thenReturn(job());
        when(jobService.getSkillRequirements(jobId)).thenReturn(List.of(
                new JobSkillRequirementResponse("Python", "required"),
                new JobSkillRequirementResponse("Docker", "preferred"),
                new JobSkillRequirementResponse("Kubernetes", "nice_to_have")));
        when(profileService.getMyFullProfile(userId)).thenReturn(profile());
        when(aiClient.post(anyString(), any())).thenReturn(new ObjectMapper().readTree("{}"));

        service.analyzeSkillGaps(jobId, userId,
                new CandidateInsightsRequest("Python resume text", List.of("Kubernetes"), false));

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(aiClient).post(anyString(), body.capture());
        assertThat(body.getValue()).isInstanceOf(Map.class);
        Map<?, ?> payload = (Map<?, ?>) body.getValue();
        assertEntry(payload, "resume_text", "Python resume text");
        assertEntry(payload, "resume_skills", List.of("Python", "SQL"));
        assertEntry(payload, "confirmed_missing_skills", List.of("Kubernetes"));
        assertEntry(payload, "required_skills", List.of("Python"));
        assertEntry(payload, "preferred_skills", List.of("Docker"));
        assertEntry(payload, "optional_skills", List.of("Kubernetes"));
    }

    @Test
    void sendsProfileAndStructuredJobEligibilityFactsForRuleEvaluation() throws Exception {
        when(jobService.getDetails(jobId, userId)).thenReturn(job());
        when(jobService.getSkillRequirements(jobId)).thenReturn(List.of(
                new JobSkillRequirementResponse("Python", "required")));
        when(jobService.getEligibilityRequirements(jobId)).thenReturn("""
                {"graduationYearMin":2026,"graduationYearMax":2028,
                 "academicYears":["YEAR_3"],"requiredDegreeLevels":["BACHELORS"],
                 "durationMinMonths":3,"durationMaxMonths":6}
                """);
        when(profileService.getMyFullProfile(userId)).thenReturn(profile());
        when(aiClient.post(anyString(), any())).thenReturn(new ObjectMapper().readTree("{}"));

        service.checkInternshipEligibility(jobId, userId,
                new CandidateInsightsRequest("resume evidence", List.of("Java"), true));

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(aiClient).post(anyString(), body.capture());
        assertThat(body.getValue()).isInstanceOf(Map.class);
        Map<?, ?> payload = (Map<?, ?>) body.getValue();
        Map<?, ?> candidate = (Map<?, ?>) payload.get("candidate");
        Map<?, ?> requirements = (Map<?, ?>) payload.get("requirements");
        assertEntry(candidate, "graduation_year", (short) 2027);
        assertEntry(candidate, "current_academic_year", "YEAR_3");
        assertEntry(candidate, "degree_level", "BACHELORS");
        assertEntry(candidate, "internship_available", true);
        assertEntry(candidate, "resume_text", "resume evidence");
        assertEntry(candidate, "confirmed_missing_skills", List.of("Java"));
        assertEntry(candidate, "skill_inventory_complete", true);
        assertEntry(requirements, "graduation_year_min", 2026);
        assertEntry(requirements, "academic_years", List.of("YEAR_3"));
        assertEntry(requirements, "degree_levels", List.of("BACHELORS"));
        assertEntry(requirements, "duration_min_months", 3);
        assertEntry(requirements, "technical_skills", List.of("Python"));
    }

    private CandidateFullProfileResponse profile() {
        CandidateProfileResponse candidate = new CandidateProfileResponse(
                UUID.randomUUID(), userId, "candidate@example.test", "Candidate", null, null,
                "Pune", "Maharashtra", "India", DegreeLevel.BACHELORS, "Computer Science",
                "University", (short) 2027, AcademicYear.YEAR_3, null, null, BigDecimal.ONE,
                null, null, null, null, null, true, (short) 3, (short) 6,
                Instant.now(), Instant.now());
        List<CandidateSkillResponse> skills = List.of(
                new CandidateSkillResponse(UUID.randomUUID(), UUID.randomUUID(), "Python",
                        "python", SkillCategory.LANGUAGE, SkillProficiency.ADVANCED, null),
                new CandidateSkillResponse(UUID.randomUUID(), UUID.randomUUID(), "SQL",
                        "sql", SkillCategory.CONCEPT, SkillProficiency.INTERMEDIATE, null));
        JobPreferencesResponse preferences = new JobPreferencesResponse(
                List.of(), List.of(), List.of(WorkMode.HYBRID),
                List.of(EmploymentType.INTERNSHIP), List.of(ExperienceLevel.INTERN),
                null, "INR", false, List.of(), null);
        return new CandidateFullProfileResponse(candidate, skills, preferences);
    }

    private JobDetailsResponse job() {
        return new JobDetailsResponse(jobId, "Backend Intern", "Example Co", "Pune",
                "HYBRID", "INTERNSHIP", "INTERN", BigDecimal.ONE, null, null, null,
                null, null, "Build Python APIs", "ACTIVE", null, Instant.now(), Instant.now(),
                false, List.of("Python"), List.of());
    }

    private static void assertEntry(Map<?, ?> values, String key, Object expected) {
        assertThat(values.get(key)).isEqualTo(expected);
    }

}
