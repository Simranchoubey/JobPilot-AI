package com.jobpilot.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.auth.security.JwtTokenService;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class CandidateProfileIntegrationTest {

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

    private CsrfSession fetchCsrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfSession(xsrfCookie, body.get("token").asText());
    }

    private CandidateSession createUserWithoutProfile() {
        String email = "noprofile-" + UUID.randomUUID() + "@example.com";
        UserEntity user = userRepository.save(
                new UserEntity(email, passwordEncoder.encode("SecurePass123"), UserRole.CANDIDATE));
        var access = jwtTokenService.issueAccessToken(user.getId(), user.getEmail(), user.getRole());
        return new CandidateSession(user.getId(), email, new Cookie("jp_access", access.value()));
    }

    @Test
    void createRetrieveUpdateProfileAndRejectDuplicateCreation() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession candidate = createUserWithoutProfile();

        // No profile row yet -> 404.
        mockMvc.perform(get("/api/candidate/profile")
                        .cookie(candidate.accessCookie()))
                .andExpect(status().isNotFound());

        // Create profile -> 201 Created.
        mockMvc.perform(post("/api/candidate/profile")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Priya Sharma",
                                "phone", "+91 9811122233",
                                "degreeLevel", "BACHELORS",
                                "educationField", "Computer Science",
                                "college", "State Engineering College",
                                "graduationYear", 2027,
                                "currentAcademicYear", "YEAR_4",
                                "internshipAvailable", true,
                                "internshipMinDurationMonths", 2,
                                "internshipMaxDurationMonths", 6
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(candidate.userId().toString()))
                .andExpect(jsonPath("$.email").value(candidate.email()))
                .andExpect(jsonPath("$.fullName").value("Priya Sharma"))
                .andExpect(jsonPath("$.currentAcademicYear").value("YEAR_4"))
                .andExpect(jsonPath("$.internshipAvailable").value(true))
                .andExpect(jsonPath("$.internshipMinDurationMonths").value(2))
                .andExpect(jsonPath("$.internshipMaxDurationMonths").value(6));

        // Duplicate creation -> 409 Conflict.
        mockMvc.perform(post("/api/candidate/profile")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Priya Duplicate",
                                "internshipAvailable", false
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));

        // Retrieve profile -> 200 OK.
        mockMvc.perform(get("/api/candidate/profile")
                        .cookie(candidate.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.fullName").value("Priya Sharma"))
                .andExpect(jsonPath("$.profile.college").value("State Engineering College"));

        // Update profile (turning off internship clears min/max durations) -> 200 OK.
        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Priya Sharma Updated",
                                "headline", "Backend Developer",
                                "internshipAvailable", false,
                                "internshipMinDurationMonths", 2,
                                "internshipMaxDurationMonths", 6
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Priya Sharma Updated"))
                .andExpect(jsonPath("$.headline").value("Backend Developer"))
                .andExpect(jsonPath("$.internshipAvailable").value(false))
                .andExpect(jsonPath("$.internshipMinDurationMonths").doesNotExist())
                .andExpect(jsonPath("$.internshipMaxDurationMonths").doesNotExist());
    }

    @Test
    void invalidProfileAndInvalidInternshipDurationRangeReturn400() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession candidate = createUserWithoutProfile();

        // Missing/invalid core fields -> 400.
        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "A",
                                "phone", "invalid-phone$$$",
                                "portfolioUrl", "ftp://not-http.example",
                                "graduationYear", 1800,
                                "internshipAvailable", false
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.portfolioUrl").exists())
                .andExpect(jsonPath("$.fieldErrors.graduationYear").exists());

        // Min duration > max duration -> 400.
        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Valid Name",
                                "internshipAvailable", true,
                                "internshipMinDurationMonths", 6,
                                "internshipMaxDurationMonths", 2
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.internshipDurationRangeValid").exists());
    }

    @Test
    void replaceAddAndDeleteSkillsAndCreateUpdatePreferences() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession candidate = createUserWithoutProfile();

        // Replace skills with duplicate case variants -> deduplicated to 2 skills.
        mockMvc.perform(put("/api/candidate/skills")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "skills", List.of(
                                        Map.of("name", "Java", "category", "LANGUAGE", "proficiency", "ADVANCED"),
                                        Map.of("name", "  java ", "category", "LANGUAGE", "proficiency", "EXPERT"),
                                        Map.of("name", "Docker", "category", "TOOL", "proficiency", "INTERMEDIATE")
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Add individual skill.
        MvcResult addResult = mockMvc.perform(post("/api/candidate/skills")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "PostgreSQL",
                                "category", "DATABASE",
                                "proficiency", "ADVANCED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("PostgreSQL"))
                .andReturn();
        UUID postgresSkillId = UUID.fromString(
                objectMapper.readTree(addResult.getResponse().getContentAsString()).get("skillId").asText());

        // Delete individual skill.
        mockMvc.perform(delete("/api/candidate/skills/" + postgresSkillId)
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/candidate/skills")
                        .cookie(candidate.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Create preferences.
        mockMvc.perform(put("/api/candidate/preferences")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "desiredRoles", List.of("Backend Engineer"),
                                "preferredLocations", List.of("Bengaluru"),
                                "workModes", List.of("HYBRID"),
                                "employmentTypes", List.of("INTERNSHIP"),
                                "experienceLevels", List.of("INTERN"),
                                "minSalary", 35000,
                                "salaryCurrency", "inr",
                                "openToRelocation", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desiredRoles[0]").value("Backend Engineer"))
                .andExpect(jsonPath("$.salaryCurrency").value("INR"))
                .andExpect(jsonPath("$.minSalary").value(35000));

        // Update preferences.
        mockMvc.perform(put("/api/candidate/preferences")
                        .cookie(csrf.cookie(), candidate.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "desiredRoles", List.of("Full-Stack Engineer", "Backend Engineer"),
                                "preferredLocations", List.of("Remote", "Hyderabad"),
                                "workModes", List.of("REMOTE", "HYBRID"),
                                "employmentTypes", List.of("FULL_TIME"),
                                "experienceLevels", List.of("ENTRY"),
                                "minSalary", 1200000,
                                "salaryCurrency", "USD",
                                "openToRelocation", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desiredRoles.length()").value(2))
                .andExpect(jsonPath("$.preferredLocations[0]").value("Remote"))
                .andExpect(jsonPath("$.workModes[0]").value("REMOTE"))
                .andExpect(jsonPath("$.salaryCurrency").value("USD"))
                .andExpect(jsonPath("$.openToRelocation").value(true));
    }

    @Test
    void crossCandidateProfileAccessReturns403() throws Exception {
        CandidateSession alice = createUserWithoutProfile();
        CandidateSession bob = createUserWithoutProfile();

        mockMvc.perform(get("/api/candidate/" + bob.userId() + "/profile")
                        .cookie(alice.accessCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    private record CsrfSession(Cookie cookie, String token) {
    }

    private record CandidateSession(UUID userId, String email, Cookie accessCookie) {
    }
}
