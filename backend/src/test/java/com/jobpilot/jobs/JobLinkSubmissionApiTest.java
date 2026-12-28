package com.jobpilot.jobs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.admin.service.ApiErrorLogService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.auth.security.JsonSecurityErrorHandler;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.common.config.SecurityConfig;
import com.jobpilot.jobs.api.JobLinkSubmissionController;
import com.jobpilot.jobs.dto.JobLinkSubmissionResponse;
import com.jobpilot.jobs.dto.SubmitJobLinkRequest;
import com.jobpilot.jobs.service.JobLinkSubmissionService;
import java.time.Instant;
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

@WebMvcTest(JobLinkSubmissionController.class)
@Import({SecurityConfig.class, AuthCookieService.class, JwtTokenService.class, JsonSecurityErrorHandler.class})
@TestPropertySource(properties = {
        "jobpilot.auth.jwt-secret=test-signing-secret-with-more-than-32-bytes-length-12345"
})
class JobLinkSubmissionApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JobLinkSubmissionService service;

    @MockBean
    private ApiErrorLogService apiErrorLogService;

    @Test
    void acceptsAuthenticatedJobLinkSubmission() throws Exception {
        UUID userId = UUID.randomUUID();
        JobLinkSubmissionResponse response = new JobLinkSubmissionResponse(
                UUID.randomUUID(), "AWAITING_USER_DETAILS", "LinkedIn",
                "https://www.linkedin.com/jobs/view/123", "Add job details.", null, Instant.now());
        when(service.submit(eq(userId), any(SubmitJobLinkRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/jobs/submit-link")
                        .with(candidate(userId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://www.linkedin.com/jobs/view/123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.submissionId").value(response.submissionId().toString()))
                .andExpect(jsonPath("$.status").value("AWAITING_USER_DETAILS"))
                .andExpect(jsonPath("$.originalUrl").value(response.originalUrl()));
    }

    @Test
    void rejectsMalformedSubmissionBodies() throws Exception {
        mockMvc.perform(post("/api/v1/jobs/submit-link")
                        .with(candidate(UUID.randomUUID()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor candidate(UUID userId) {
        AuthUserPrincipal principal = new AuthUserPrincipal(userId, "candidate@example.test", UserRole.CANDIDATE);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))));
    }
}
