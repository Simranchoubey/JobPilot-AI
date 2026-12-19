package com.jobpilot.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.auth.security.JwtTokenService;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class AuthIntegrationTest {

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("JOBPILOT_TEST_DB_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", ""));
        registry.add("jobpilot.auth.jwt-secret",
                () -> "integration-test-jwt-secret-key-at-least-32-bytes-long-987654");
        registry.add("jobpilot.auth.cookie-secure", () -> "false");
        registry.add("jobpilot.auth.bcrypt-strength", () -> "4");
        registry.add("jobpilot.cors.allowed-origins", () -> "http://localhost:3000");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CsrfSession fetchCsrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn();
        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfSession(xsrfCookie, body.get("token").asText());
    }

    @Test
    void registerRequiresCsrfTokenAndValidatesInput() throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Alice Test",
                "email", "nocsrf@example.com",
                "password", "Password123"
        ));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        CsrfSession csrf = fetchCsrf();
        String invalidPayload = objectMapper.writeValueAsString(Map.of(
                "fullName", "A",
                "email", "not-an-email",
                "password", "short"
        ));
        mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void fullAuthLifecycleRotationReuseDetectionAndLogout() throws Exception {
        String email = "flow-" + UUID.randomUUID() + "@example.com";
        CsrfSession csrf = fetchCsrf();

        // Register candidate.
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Simran Candidate",
                                "email", email.toUpperCase(),
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Simran Candidate"))
                .andExpect(jsonPath("$.role").value("CANDIDATE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        Cookie accessCookie = regResult.getResponse().getCookie("jp_access");
        Cookie refreshCookie = regResult.getResponse().getCookie("jp_refresh");
        assertThat(accessCookie).isNotNull();
        assertThat(accessCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie.getPath()).isEqualTo("/api/auth");

        // Duplicate registration fails with 409 regardless of email case.
        mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Duplicate User",
                                "email", email,
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isConflict());

        // Stored password is a BCrypt hash, never plaintext.
        UserEntity stored = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(stored.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches("SecurePass123", stored.getPasswordHash())).isTrue();

        // /me requires auth and works with access cookie.
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("CANDIDATE"));

        // Invalid/tampered access cookie is rejected with 401.
        mockMvc.perform(get("/api/auth/me").cookie(new Cookie("jp_access", "invalid.jwt.value")))
                .andExpect(status().isUnauthorized());

        // Candidate cannot access admin endpoint.
        mockMvc.perform(get("/api/admin/access-check").cookie(accessCookie))
                .andExpect(status().isForbidden());

        // Wrong password returns generic 401.
        mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "WrongPassword1"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));

        // Login returns fresh cookies.
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andReturn();
        Cookie oldRefresh = loginResult.getResponse().getCookie("jp_refresh");
        assertThat(oldRefresh).isNotNull();

        // Refresh rotates tokens.
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), oldRefresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andReturn();
        Cookie newRefresh = refreshResult.getResponse().getCookie("jp_refresh");
        assertThat(newRefresh).isNotNull();
        assertThat(newRefresh.getValue()).isNotEqualTo(oldRefresh.getValue());

        // Reusing the rotated refresh token fails AND revokes the entire token family.
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), oldRefresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), newRefresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());

        // Logout clears auth cookies and revokes session.
        MvcResult loginForLogout = mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie logoutRefresh = loginForLogout.getResponse().getCookie("jp_refresh");

        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .cookie(csrf.cookie(), logoutRefresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logoutResult.getResponse().getCookie("jp_access").getMaxAge()).isZero();
        assertThat(logoutResult.getResponse().getCookie("jp_refresh").getMaxAge()).isZero();

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), logoutRefresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshSessionInDatabaseIsRejected() throws Exception {
        String email = "expired-" + UUID.randomUUID() + "@example.com";
        CsrfSession csrf = fetchCsrf();

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Expired Session User",
                                "email", email,
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        Cookie refreshCookie = regResult.getResponse().getCookie("jp_refresh");
        UUID userId = userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
        jdbcTemplate.update(
                "UPDATE refresh_tokens SET expires_at = ? WHERE user_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(60)),
                userId
        );

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), refreshCookie)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminRoleCanAccessAdminRouteAndCorsIsRestricted() throws Exception {
        String adminEmail = "admin-" + UUID.randomUUID() + "@example.com";
        UserEntity admin = userRepository.save(
                new UserEntity(adminEmail, passwordEncoder.encode("AdminPass123"), UserRole.ADMIN));
        var adminAccess = jwtTokenService.issueAccessToken(admin.getId(), admin.getEmail(), UserRole.ADMIN);

        mockMvc.perform(get("/api/admin/access-check"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/access-check")
                        .cookie(new Cookie("jp_access", adminAccess.value())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.status").value("ok"));

        // Allowed CORS origin.
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type,X-XSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        // Disallowed CORS origin.
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private record CsrfSession(Cookie cookie, String token) {
    }
}
