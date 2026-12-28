package com.jobpilot.admin.api;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.admin.service.AdminDashboardService;
import com.jobpilot.admin.service.AdminDashboardService.DashboardResponse;
import com.jobpilot.admin.service.AdminDashboardService.Metrics;
import com.jobpilot.admin.service.AdminDashboardService.PlatformUsage;
import com.jobpilot.admin.service.ApiErrorLogService;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.auth.security.JsonSecurityErrorHandler;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.common.config.SecurityConfig;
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

@WebMvcTest(AdminDashboardController.class)
@Import({SecurityConfig.class, AuthCookieService.class, JwtTokenService.class, JsonSecurityErrorHandler.class})
@TestPropertySource(properties = {
        "jobpilot.auth.jwt-secret=test-signing-secret-with-more-than-32-bytes-length-12345"
})
class AdminDashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AdminDashboardService service;

    @MockBean
    private ApiErrorLogService apiErrorLogService;

    @Test
    void deniesDashboardAccessToCandidatesBeforeCallingService() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard").with(authentication(user(UserRole.CANDIDATE))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
        verify(apiErrorLogService).record("GET", "/api/admin/dashboard", 403);
    }

    @Test
    void returnsDatabaseBackedDashboardToAdministrators() throws Exception {
        when(service.dashboard()).thenReturn(new DashboardResponse(
                new Metrics(10, 20, 2, 5, 3, 1, 4, 2, 0, 1),
                new PlatformUsage(8, 7, 6, 5, 1),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()));

        mockMvc.perform(get("/api/admin/dashboard").with(authentication(user(UserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.registeredUsers").value(10))
                .andExpect(jsonPath("$.metrics.activeJobs").value(20))
                .andExpect(jsonPath("$.metrics.pendingRiskReviews").value(2));
    }

    @Test
    void deniesCandidateSourceMutations() throws Exception {
        UUID sourceId = UUID.randomUUID();

        mockMvc.perform(patch("/api/admin/sources/{sourceId}", sourceId)
                        .with(authentication(user(UserRole.CANDIDATE)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminDashboardController.SourceEnabledRequest(true))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void administratorsCanUpdateSourcesWithTheirIdentityPassedToService() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        when(service.updateSource(sourceId, false, adminId, "admin@example.test"))
                .thenReturn(new AdminDashboardService.SourceUpdate(sourceId, false));

        mockMvc.perform(patch("/api/admin/sources/{sourceId}", sourceId)
                        .with(authentication(user(adminId, UserRole.ADMIN)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminDashboardController.SourceEnabledRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        verify(service).updateSource(eq(sourceId), eq(false), eq(adminId), eq("admin@example.test"));
    }

    private static UsernamePasswordAuthenticationToken user(UserRole role) {
        return user(UUID.randomUUID(), role);
    }

    private static UsernamePasswordAuthenticationToken user(UUID userId, UserRole role) {
        AuthUserPrincipal principal = new AuthUserPrincipal(userId, "admin@example.test", role);
        return new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
    }
}
