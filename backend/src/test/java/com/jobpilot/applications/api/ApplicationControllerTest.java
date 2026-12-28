package com.jobpilot.applications.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.applications.dto.ApplicationAnalyticsResponse;
import com.jobpilot.applications.dto.ApplicationResponse;
import com.jobpilot.applications.dto.CreateApplicationRequest;
import com.jobpilot.applications.service.ApplicationService;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.admin.service.ApiErrorLogService;
import com.jobpilot.auth.security.JsonSecurityErrorHandler;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.common.config.SecurityConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

@WebMvcTest(ApplicationController.class)
@Import({SecurityConfig.class, AuthCookieService.class, JwtTokenService.class, JsonSecurityErrorHandler.class})
@TestPropertySource(properties = {
        "jobpilot.auth.jwt-secret=test-signing-secret-with-more-than-32-bytes-length-12345"
})
class ApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ApplicationService service;

    @MockBean
    private ApiErrorLogService apiErrorLogService;

    @Test
    void createsSavedTrackerRecordWithoutClaimingSubmission() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        ApplicationResponse response = new ApplicationResponse(
                applicationId, jobId, "Backend Engineer", "Acme", "https://careers.acme.example/apply",
                ApplicationStatus.SAVED, null, null, null, null, null, null, null,
                Instant.now(), Instant.now(), List.of());
        when(service.create(eq(userId), any(CreateApplicationRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/applications")
                        .with(candidate(userId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("jobId", jobId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SAVED"))
                .andExpect(jsonPath("$.appliedAt").doesNotExist());
        verify(service).create(eq(userId), any(CreateApplicationRequest.class));
    }

    @Test
    void returnsApplicationAnalyticsForTheAuthenticatedCandidate() throws Exception {
        UUID userId = UUID.randomUUID();
        when(service.analytics(userId)).thenReturn(new ApplicationAnalyticsResponse(
                2, 1, 1, 1, 0, new BigDecimal("100.0"),
                Map.of(ApplicationStatus.SAVED, 0L, ApplicationStatus.APPLIED, 0L,
                        ApplicationStatus.ASSESSMENT, 0L, ApplicationStatus.INTERVIEW, 1L,
                        ApplicationStatus.OFFER, 1L, ApplicationStatus.REJECTED, 0L,
                        ApplicationStatus.WITHDRAWN, 0L, ApplicationStatus.EXPIRED, 0L)));

        mockMvc.perform(get("/api/applications/analytics").with(candidate(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.offerRate").value(100.0))
                .andExpect(jsonPath("$.byStatus.OFFER").value(1));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor candidate(UUID userId) {
        AuthUserPrincipal principal = new AuthUserPrincipal(
                userId, "candidate@example.test", UserRole.CANDIDATE);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))));
    }
}
