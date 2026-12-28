package com.jobpilot.common.health;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.auth.security.JsonSecurityErrorHandler;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.admin.service.ApiErrorLogService;
import com.jobpilot.common.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
@Import({SecurityConfig.class, AuthCookieService.class, JwtTokenService.class, JsonSecurityErrorHandler.class})
@TestPropertySource(properties = {
        "jobpilot.auth.jwt-secret=test-signing-secret-with-more-than-32-bytes-length-12345"
})
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ApiErrorLogService apiErrorLogService;

    @Test
    void healthEndpointIsPublicAndReturnsOk() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.service").value("jobpilot-backend"))
                .andExpect(jsonPath("$.version").value("0.1.0"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void unmappedRoutesRequireAuthenticationByDefault() throws Exception {
        mockMvc.perform(get("/api/protected-check"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }
}
