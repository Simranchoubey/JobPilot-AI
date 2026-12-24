package com.jobpilot.recommendations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthUserPrincipal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class RecommendationApiIntegrationTest {

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("JOBPILOT_TEST_DB_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", ""));
        registry.add("jobpilot.auth.jwt-secret",
                () -> "recommendation-integration-secret-key-longer-than-thirty-two-bytes");
        registry.add("jobpilot.auth.cookie-secure", () -> "false");
        registry.add("jobpilot.auth.bcrypt-strength", () -> "4");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;
    private UUID skillId;
    private UUID appliedJobId;
    private final List<UUID> jobIds = new ArrayList<>();

    @BeforeEach
    void seedCandidateAndJobs() {
        Flyway.configure()
                .dataSource(System.getenv("JOBPILOT_TEST_DB_URL"),
                        System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot"),
                        System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", ""))
                .locations("classpath:db/migration")
                .load()
                .migrate();

        String suffix = UUID.randomUUID().toString();
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, role)
                VALUES (?, 'integration-test-hash', 'CANDIDATE')
                RETURNING id
                """, UUID.class, "recommendation-" + suffix + "@example.test");
        jdbc.update("""
                INSERT INTO candidate_profiles (user_id, full_name, experience_years)
                VALUES (?, 'Test Candidate', 2)
                """, userId);
        jdbc.update("""
                INSERT INTO job_preferences (
                    user_id, desired_roles, preferred_locations, work_modes,
                    employment_types, excluded_companies
                ) VALUES (?, ARRAY['Backend Engineer'], ARRAY['Remote, India'],
                          ARRAY['REMOTE'], ARRAY['FULL_TIME'], ARRAY['Excluded Co'])
                """, userId);

        skillId = jdbc.queryForObject("""
                INSERT INTO skills (name, slug, category)
                VALUES (?, ?, 'LANGUAGE')
                RETURNING id
                """, UUID.class, "Java " + suffix, "java-" + suffix);
        jdbc.update("""
                INSERT INTO candidate_skills (user_id, skill_id, proficiency)
                VALUES (?, ?, 'ADVANCED')
                """, userId, skillId);

        UUID goodJob = createJob("Backend Engineer", "Recommended Co");
        appliedJobId = createJob("Backend Engineer", "Applied Co");
        createJob("Backend Engineer", "Excluded Co");
        UUID duplicateJob = createJob("Backend Engineer Duplicate", "Recommended Co");
        jdbc.update("UPDATE jobs SET possible_duplicate_of = ? WHERE id = ?", goodJob, duplicateJob);
        createJob("Data Analyst", "Other Co");
        UUID savedHistoryJob = createJob("Backend Engineer", "Prior Co");
        jdbc.update("UPDATE jobs SET status = 'CLOSED' WHERE id = ?", savedHistoryJob);
        jdbc.update("INSERT INTO saved_jobs (user_id, job_id) VALUES (?, ?)", userId, savedHistoryJob);

        UUID resumeId = jdbc.queryForObject("""
                INSERT INTO resumes (
                    user_id, title, original_filename, storage_key, mime_type,
                    file_size_bytes, sha256_checksum, parse_status, extracted_text, is_primary
                ) VALUES (?, 'Primary', 'resume.pdf', ?, 'application/pdf', 1024,
                          REPEAT('c', 64), 'PARSED', 'Backend Java engineer', TRUE)
                RETURNING id
                """, UUID.class, userId, "recommendation-resume-" + suffix);
        jdbc.update("""
                INSERT INTO job_matches (
                    user_id, resume_id, job_id, overall_score, semantic_score, recompute_pending
                ) VALUES (?, ?, ?, 80, 92, FALSE)
                """, userId, resumeId, goodJob);
        jdbc.update("""
                INSERT INTO applications (user_id, job_id, status)
                VALUES (?, ?, 'APPLIED')
                """, userId, appliedJobId);
    }

    @AfterEach
    void removeFixtures() {
        if (userId != null) {
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
        if (!jobIds.isEmpty()) {
            jobIds.forEach(jobId -> jdbc.update("DELETE FROM jobs WHERE id = ?", jobId));
        }
        if (skillId != null) {
            jdbc.update("DELETE FROM skills WHERE id = ?", skillId);
        }
    }

    @Test
    void returnsPersonalizedPagedResultsAndExcludesAppliedAndDuplicateJobs() throws Exception {
        mockMvc.perform(get("/api/v1/recommendations")
                        .param("page", "0")
                        .param("size", "1")
                        .with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].job.title").value("Backend Engineer"))
                .andExpect(jsonPath("$.content[0].score").isNumber())
                .andExpect(jsonPath("$.content[0].scoreBreakdown[*].code")
                        .value(org.hamcrest.Matchers.hasItems(
                                "skills", "semantic", "saved_history", "freshness")))
                .andExpect(jsonPath("$.content[0].explanation").isNotEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/v1/recommendations")
                        .param("page", "1")
                        .param("size", "1")
                        .with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].job.title").value("Data Analyst"))
                .andExpect(jsonPath("$.page").value(1));

        assertThat(jdbc.queryForObject(
                "SELECT generated_at > 'epoch'::timestamptz FROM recommendation_cache_state WHERE user_id = ?",
                Boolean.class, userId)).isTrue();
    }

    @Test
    void requiresAuthenticationValidPaginationAndInvalidatesCacheAfterPreferenceChanges() throws Exception {
        mockMvc.perform(get("/api/v1/recommendations"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/recommendations").param("size", "101").with(candidate()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/recommendations").with(candidate()))
                .andExpect(status().isOk());
        jdbc.update("""
                UPDATE job_preferences
                SET desired_roles = ARRAY['Platform Engineer']
                WHERE user_id = ?
                """, userId);

        assertThat(jdbc.queryForObject(
                "SELECT generated_at = 'epoch'::timestamptz FROM recommendation_cache_state WHERE user_id = ?",
                Boolean.class, userId)).isTrue();
    }

    private UUID createJob(String title, String company) {
        UUID jobId = jdbc.queryForObject("""
                INSERT INTO jobs (
                    title, company_name, normalized_title, normalized_company_name,
                    normalized_location, location_text, work_mode, employment_type,
                    experience_level, description_text, canonical_apply_url,
                    content_fingerprint, status, posted_at, possible_duplicate_of
                ) VALUES (?, ?, LOWER(?), LOWER(?), 'remote india', 'Remote, India',
                          'REMOTE', 'FULL_TIME', 'MID', 'Backend Java role',
                          ?, ?, 'ACTIVE', ?, NULL)
                RETURNING id
                """, UUID.class, title, company, title, company,
                "https://example.test/" + UUID.randomUUID(),
                fingerprint(), Timestamp.from(Instant.now().minusSeconds(86_400)));
        jdbc.update("INSERT INTO job_skills (job_id, skill_id) VALUES (?, ?)", jobId, skillId);
        jobIds.add(jobId);
        return jobId;
    }

    private RequestPostProcessor candidate() {
        AuthUserPrincipal principal = new AuthUserPrincipal(
                userId, "recommendation@example.test", UserRole.CANDIDATE);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))));
    }

    private static String fingerprint() {
        return UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
    }
}
