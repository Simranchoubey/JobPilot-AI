package com.jobpilot.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.jobs.dto.JobSkillRequirementResponse;
import com.jobpilot.jobs.service.JobDiscoveryService;
import java.sql.Timestamp;
import java.time.Instant;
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
class JobDiscoveryApiIntegrationTest {

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("JOBPILOT_TEST_DB_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", ""));
        registry.add("jobpilot.auth.jwt-secret",
                () -> "job-discovery-integration-secret-key-longer-than-thirty-two-bytes");
        registry.add("jobpilot.auth.cookie-secure", () -> "false");
        registry.add("jobpilot.auth.bcrypt-strength", () -> "4");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JobDiscoveryService jobService;

    private UUID userId;
    private Seed internship;
    private Seed fullTime;

    @BeforeEach
    void seedRecords() {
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
                """, UUID.class, "discovery-" + suffix + "@example.test");
        internship = createJob(suffix, "Backend Engineer Intern", "INTERNSHIP", "REMOTE",
                "INTERN", "Greenhouse", "GREENHOUSE", "Java " + suffix, 55_000,
                Instant.now().minusSeconds(3600));
        fullTime = createJob(suffix, "Platform Engineer", "FULL_TIME", "HYBRID",
                "MID", "Lever", "LEVER", "Go " + suffix, 95_000, Instant.now().minusSeconds(86_400));
    }

    @AfterEach
    void deleteRecords() {
        if (userId == null) {
            return;
        }
        jdbc.update("DELETE FROM saved_jobs WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM job_skills WHERE job_id IN (?, ?)", internship.jobId(), fullTime.jobId());
        jdbc.update("DELETE FROM source_job_links WHERE job_id IN (?, ?)", internship.jobId(), fullTime.jobId());
        jdbc.update("DELETE FROM jobs WHERE id IN (?, ?)", internship.jobId(), fullTime.jobId());
        jdbc.update("DELETE FROM skills WHERE id IN (?, ?)", internship.skillId(), fullTime.skillId());
        jdbc.update("DELETE FROM job_sources WHERE id IN (?, ?)", internship.sourceId(), fullTime.sourceId());
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
    }

    @Test
    void filtersPagesSortsAndRetrievesRealJobDetailsAndFilterOptions() throws Exception {
        mockMvc.perform(get("/api/jobs")
                        .param("keyword", "backend")
                        .param("employmentType", "INTERNSHIP")
                        .param("workMode", "REMOTE")
                        .param("experienceLevel", "INTERN")
                        .param("skills", internship.skillName())
                        .param("minSalary", "50000")
                        .param("salaryCurrency", "INR")
                        .param("source", "GREENHOUSE")
                        .param("sort", "recent")
                        .param("page", "0")
                        .param("size", "1")
                        .with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(internship.jobId().toString()))
                .andExpect(jsonPath("$.content[0].applicationUrl").value(internship.applicationUrl()))
                .andExpect(jsonPath("$.content[0].skills[0]").value(internship.skillName()));

        mockMvc.perform(get("/api/jobs/filters").with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employmentTypes").isArray())
                .andExpect(jsonPath("$.sources[0].code").isNotEmpty())
                .andExpect(jsonPath("$.skills").isArray());

        mockMvc.perform(get("/api/jobs/" + internship.jobId()).with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Backend Engineer Intern"))
                .andExpect(jsonPath("$.sources[0].sourceName").value("Greenhouse"))
                .andExpect(jsonPath("$.sources[0].applicationUrl").value(internship.applicationUrl()));
    }

    @Test
    void sortsAndPaginatesResultsAndReturnsRecentlyPostedJobs() throws Exception {
        mockMvc.perform(get("/api/jobs")
                        .param("status", "ACTIVE")
                        .param("sort", "recent")
                        .param("page", "0")
                        .param("size", "1")
                        .with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(internship.jobId().toString()));

        mockMvc.perform(get("/api/jobs/recent").param("limit", "2").with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(internship.jobId().toString()));
    }

    @Test
    void treatsSqlInjectionPayloadAsSearchText() throws Exception {
        mockMvc.perform(get("/api/jobs")
                        .param("keyword", "' OR '1'='1' --")
                        .with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void savesAndRemovesJobsIdempotentlyAndRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/jobs/" + internship.jobId() + "/saved")
                        .with(candidate()).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/jobs/" + internship.jobId() + "/saved")
                        .with(candidate()).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM saved_jobs WHERE user_id = ? AND job_id = ?",
                Integer.class, userId, internship.jobId())).isEqualTo(1);
        mockMvc.perform(get("/api/jobs/saved").with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].saved").value(true));

        mockMvc.perform(delete("/api/jobs/" + internship.jobId() + "/saved")
                        .with(candidate()).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/jobs/saved").with(candidate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void loadsSkillImportanceAndStructuredEligibilityMetadata() {
        jdbc.update("""
                UPDATE jobs
                SET metadata = ?::jsonb
                WHERE id = ?
                """, """
                {"eligibilityRequirements":{"graduationYearMin":2026,
                 "requiredDegreeLevels":["BACHELORS"],"durationMinMonths":3}}
                """, internship.jobId());

        assertThat(jobService.getSkillRequirements(internship.jobId()))
                .containsExactly(new JobSkillRequirementResponse(internship.skillName(), "required"));
        assertThat(jobService.getEligibilityRequirements(internship.jobId()))
                .contains("\"graduationYearMin\": 2026")
                .contains("\"requiredDegreeLevels\": [\"BACHELORS\"]");
    }

    private Seed createJob(
            String suffix,
            String title,
            String employmentType,
            String workMode,
            String experienceLevel,
            String sourceName,
            String sourceType,
            String skillName,
            int salary,
            Instant postedAt) {
        UUID sourceId = jdbc.queryForObject("""
                INSERT INTO job_sources (code, name, source_type, board_identifier)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, UUID.class, sourceType.toLowerCase() + "-" + suffix, sourceName,
                sourceType, sourceType.toLowerCase() + "-" + suffix);
        UUID skillId = jdbc.queryForObject("""
                INSERT INTO skills (name, slug, category)
                VALUES (?, ?, 'LANGUAGE')
                RETURNING id
                """, UUID.class, skillName, skillName.toLowerCase() + "-" + suffix);
        String applyUrl = "https://careers.example.test/apply?job=" + suffix + "&source=" + sourceType;
        UUID jobId = jdbc.queryForObject("""
                INSERT INTO jobs (
                    title, company_name, normalized_title, normalized_company_name, normalized_location,
                    location_text, work_mode, employment_type, experience_level, salary_min, salary_max,
                    salary_currency, salary_period, description_text, canonical_apply_url,
                    primary_source_id, content_fingerprint, status, posted_at
                ) VALUES (?, 'Discovery Co', LOWER(?), 'discovery co', 'remote india',
                          'Remote, India', ?, ?, ?, ?, ?, 'INR', 'MONTHLY',
                          'A persisted listing for job discovery API tests.', ?, ?, ?, 'ACTIVE', ?)
                RETURNING id
                """, UUID.class, title, title, workMode, employmentType, experienceLevel,
                salary, salary + 10_000, applyUrl, sourceId, suffix.substring(0, 32),
                Timestamp.from(postedAt));
        jdbc.update("""
                INSERT INTO source_job_links (
                    job_id, job_source_id, external_job_id, external_url, canonical_url,
                    apply_url, source_attribution, is_primary
                ) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE)
                """, jobId, sourceId, "external-" + suffix + "-" + sourceType,
                "https://boards.example.test/" + sourceType.toLowerCase() + "/" + suffix,
                "https://boards.example.test/" + sourceType.toLowerCase() + "/" + suffix,
                applyUrl, sourceName + " careers");
        jdbc.update("INSERT INTO job_skills (job_id, skill_id) VALUES (?, ?)", jobId, skillId);
        return new Seed(jobId, sourceId, skillId, skillName, applyUrl);
    }

    private RequestPostProcessor candidate() {
        AuthUserPrincipal principal = new AuthUserPrincipal(userId, "candidate@example.test", UserRole.CANDIDATE);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, "integration", List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))));
    }

    private record Seed(UUID jobId, UUID sourceId, UUID skillId, String skillName, String applicationUrl) {
    }
}
