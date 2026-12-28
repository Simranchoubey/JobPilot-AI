package com.jobpilot.insights;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.admin.service.ApiErrorLogService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.auth.security.JsonSecurityErrorHandler;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.common.config.SecurityConfig;
import com.jobpilot.insights.api.JobInsightsController;
import com.jobpilot.insights.dto.CandidateInsightsRequest;
import com.jobpilot.insights.service.JobInsightsService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(JobInsightsController.class)
@Import({SecurityConfig.class, AuthCookieService.class, JwtTokenService.class, JsonSecurityErrorHandler.class})
@TestPropertySource(properties = {
        "jobpilot.auth.jwt-secret=test-signing-secret-with-more-than-32-bytes-length-12345"
})
class JobInsightsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JobInsightsService service;

    @MockBean
    private ApiErrorLogService apiErrorLogService;

    @Test
    void acceptsAuthenticatedSkillGapAnalysis() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        when(service.analyzeSkillGaps(eq(jobId), eq(userId), any(CandidateInsightsRequest.class)))
                .thenReturn(new ObjectMapper().readTree("""
                        {"matched_skills":["Python"],"missing_skills":[]}
                        """));

        mockMvc.perform(post("/api/jobs/" + jobId + "/skill-gaps/analyze")
                        .with(candidate(userId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resumeText":"Python developer","confirmedMissingSkills":[],"skillInventoryComplete":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched_skills[0]").value("Python"));

        verify(service).analyzeSkillGaps(eq(jobId), eq(userId), any(CandidateInsightsRequest.class));
    }

    @Test
    void acceptsAuthenticatedInternshipEligibilityCheck() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        when(service.checkInternshipEligibility(eq(jobId), eq(userId), any(CandidateInsightsRequest.class)))
                .thenReturn(new ObjectMapper().readTree("""
                        {"status":"NEEDS_VERIFICATION","reasons":[{"criterion":"degree","status":"NEEDS_VERIFICATION"}]}
                        """));

        mockMvc.perform(post("/api/jobs/" + jobId + "/internship-eligibility/evaluate")
                        .with(candidate(userId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resumeText":"","confirmedMissingSkills":[],"skillInventoryComplete":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_VERIFICATION"))
                .andExpect(jsonPath("$.reasons[0].criterion").value("degree"));
    }

    @Test
    void rejectsUnauthenticatedAnalysisRequests() throws Exception {
        mockMvc.perform(post("/api/jobs/" + UUID.randomUUID() + "/skill-gaps/analyze")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor candidate(UUID userId) {
        AuthUserPrincipal principal = new AuthUserPrincipal(userId, "candidate@example.test", UserRole.CANDIDATE);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))));
    }
}
