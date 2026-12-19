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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class CandidateProfileSecurityIntegrationTest {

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

    private CsrfSession fetchCsrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfSession(xsrfCookie, body.get("token").asText());
    }

    private CandidateSession registerCandidate(String fullName, CsrfSession csrf) throws Exception {
        String email = "cand-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", "SecurePass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        Cookie accessCookie = result.getResponse().getCookie("jp_access");
        assertThat(accessCookie).isNotNull();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CandidateSession(UUID.fromString(body.get("id").asText()), email, accessCookie);
    }

    @Test
    void unauthenticatedRequestsToCandidateEndpointsReturn401() throws Exception {
        UUID randomId = UUID.randomUUID();

        mockMvc.perform(get("/api/candidate/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/candidate/" + randomId + "/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/candidate/skills")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/candidate/skills/catalog").param("q", "java")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/candidate/preferences")).andExpect(status().isUnauthorized());
    }

    @Test
    void writeOperationsRequireValidCsrfToken() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession alice = registerCandidate("Alice CSRF", csrf);

        String profilePayload = objectMapper.writeValueAsString(Map.of(
                "fullName", "Alice Updated",
                "internshipAvailable", false
        ));
        String skillPayload = objectMapper.writeValueAsString(Map.of(
                "name", "Java",
                "proficiency", "ADVANCED"
        ));
        String skillsListPayload = objectMapper.writeValueAsString(Map.of(
                "skills", List.of(Map.of("name", "Java", "proficiency", "ADVANCED"))
        ));
        String prefsPayload = objectMapper.writeValueAsString(Map.of(
                "desiredRoles", List.of("Backend Engineer"),
                "workModes", List.of("REMOTE")
        ));

        mockMvc.perform(post("/api/candidate/profile")
                        .cookie(alice.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profilePayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(alice.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(profilePayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/candidate/skills")
                        .cookie(alice.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/candidate/skills")
                        .cookie(alice.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillsListPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/candidate/skills/" + UUID.randomUUID())
                        .cookie(alice.accessCookie()))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/candidate/preferences")
                        .cookie(alice.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prefsPayload))
                .andExpect(status().isForbidden());
    }

    @Test
    void candidateCanReadAndUpdateOwnProfileSkillsAndPreferences() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession alice = registerCandidate("Alice Owner", csrf);

        // Own profile via /profile and /{userId}/profile succeeds.
        mockMvc.perform(get("/api/candidate/profile")
                        .cookie(alice.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.userId").value(alice.userId().toString()))
                .andExpect(jsonPath("$.profile.email").value(alice.email()))
                .andExpect(jsonPath("$.profile.fullName").value("Alice Owner"));

        mockMvc.perform(get("/api/candidate/" + alice.userId() + "/profile")
                        .cookie(alice.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.userId").value(alice.userId().toString()));

        // Update profile with education & internship details.
        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Alice Owner Updated",
                                "phone", "+91 9876543210",
                                "degreeLevel", "BACHELORS",
                                "educationField", "Computer Science",
                                "college", "Example Tech Institute",
                                "graduationYear", 2027,
                                "currentAcademicYear", "YEAR_4",
                                "internshipAvailable", true,
                                "internshipMinDurationMonths", 2,
                                "internshipMaxDurationMonths", 6
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.userId().toString()))
                .andExpect(jsonPath("$.fullName").value("Alice Owner Updated"))
                .andExpect(jsonPath("$.internshipAvailable").value(true))
                .andExpect(jsonPath("$.internshipMinDurationMonths").value(2))
                .andExpect(jsonPath("$.internshipMaxDurationMonths").value(6));

        // Add skill & verify catalog lookup.
        MvcResult skillResult = mockMvc.perform(post("/api/candidate/skills")
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Spring Boot",
                                "category", "FRAMEWORK",
                                "proficiency", "ADVANCED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Spring Boot"))
                .andReturn();
        UUID skillId = UUID.fromString(
                objectMapper.readTree(skillResult.getResponse().getContentAsString()).get("skillId").asText());

        mockMvc.perform(get("/api/candidate/skills/catalog")
                        .param("q", "spring")
                        .cookie(alice.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("Spring Boot"));

        // Upsert preferences.
        mockMvc.perform(put("/api/candidate/preferences")
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "desiredRoles", List.of("Backend Engineer"),
                                "preferredLocations", List.of("Bengaluru"),
                                "workModes", List.of("HYBRID", "REMOTE"),
                                "minSalary", 40000,
                                "salaryCurrency", "INR",
                                "openToRelocation", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desiredRoles[0]").value("Backend Engineer"))
                .andExpect(jsonPath("$.minSalary").value(40000));

        // Delete own skill.
        mockMvc.perform(delete("/api/candidate/skills/" + skillId)
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNoContent());
    }

    @Test
    void candidateACannotReadOrModifyCandidateBProfileSkillsOrPreferences() throws Exception {
        CsrfSession csrf = fetchCsrf();
        CandidateSession alice = registerCandidate("Alice A", csrf);
        CandidateSession bob = registerCandidate("Bob B", csrf);

        // Bob sets up a skill and preference.
        MvcResult bobSkillResult = mockMvc.perform(post("/api/candidate/skills")
                        .cookie(csrf.cookie(), bob.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Kotlin",
                                "category", "LANGUAGE",
                                "proficiency", "EXPERT"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        UUID bobSkillId = UUID.fromString(
                objectMapper.readTree(bobSkillResult.getResponse().getContentAsString()).get("skillId").asText());

        mockMvc.perform(put("/api/candidate/preferences")
                        .cookie(csrf.cookie(), bob.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "desiredRoles", List.of("Android Engineer"),
                                "workModes", List.of("ONSITE")
                        ))))
                .andExpect(status().isOk());

        // Cross-user parameterized profile read MUST return 403 Forbidden.
        mockMvc.perform(get("/api/candidate/" + bob.userId() + "/profile")
                        .cookie(alice.accessCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));

        // Alice supplying Bob's userId inside PUT /api/candidate/profile only updates Alice, never Bob.
        mockMvc.perform(put("/api/candidate/profile")
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", bob.userId().toString(),
                                "fullName", "Alice Spoof Attempt",
                                "internshipAvailable", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.userId().toString()))
                .andExpect(jsonPath("$.fullName").value("Alice Spoof Attempt"));

        // Bob's profile remains completely untouched.
        mockMvc.perform(get("/api/candidate/profile")
                        .cookie(bob.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.fullName").value("Bob B"))
                .andExpect(jsonPath("$.skills[0].name").value("Kotlin"))
                .andExpect(jsonPath("$.preferences.desiredRoles[0]").value("Android Engineer"));

        // Alice cannot delete Bob's skill using Bob's skillId.
        mockMvc.perform(delete("/api/candidate/skills/" + bobSkillId)
                        .cookie(csrf.cookie(), alice.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNotFound());

        // Verify Bob's skill is still intact.
        mockMvc.perform(get("/api/candidate/skills")
                        .cookie(bob.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].skillId").value(bobSkillId.toString()));
    }

    private record CsrfSession(Cookie cookie, String token) {
    }

    private record CandidateSession(UUID userId, String email, Cookie accessCookie) {
    }
}
