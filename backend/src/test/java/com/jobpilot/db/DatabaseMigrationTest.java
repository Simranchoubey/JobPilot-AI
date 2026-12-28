package com.jobpilot.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class DatabaseMigrationTest {

    private static final Set<String> REQUIRED_TABLES = Set.of(
            "users",
            "candidate_profiles",
            "resumes",
            "skills",
            "resume_skills",
            "job_sources",
            "jobs",
            "source_job_links",
            "job_skills",
            "job_matches",
            "skill_gap_analyses",
            "eligibility_results",
            "saved_jobs",
            "applications",
            "application_events",
            "job_preferences",
            "resume_suggestions",
            "job_risk_assessments",
            "notifications",
            "ingestion_logs",
            "refresh_tokens",
            "candidate_skills",
            "job_link_submissions",
            "match_recompute_queue",
            "recommendation_catalog_revision",
            "recommendation_cache_state",
            "job_recommendation_cache_entries",
            "admin_audit_logs",
            "api_error_logs"
    );

    private static String dbUrl;
    private static String dbUser;
    private static String dbPassword;

    @BeforeAll
    static void migrateFreshDatabase() {
        dbUrl = System.getenv("JOBPILOT_TEST_DB_URL");
        dbUser = System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot");
        dbPassword = System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", "");

        Flyway flyway = Flyway.configure()
                .dataSource(dbUrl, dbUser, dbPassword)
                .locations("classpath:db/migration")
                .load();

        MigrateResult result = flyway.migrate();
        assertThat(result.success).isTrue();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(dbUrl, dbUser, dbPassword);
    }

    @Test
    void allTablesExistWithUuidPrimaryKeys() throws Exception {
        Set<String> foundTables = new HashSet<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("""
                 SELECT c.relname, a.attname, format_type(a.atttypid, a.atttypmod) AS pk_type
                 FROM pg_class c
                 JOIN pg_namespace n ON n.oid = c.relnamespace
                 JOIN pg_index i ON i.indrelid = c.oid AND i.indisprimary
                 JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = ANY(i.indkey)
                 WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history'
             """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String table = rs.getString("relname");
                String pkCol = rs.getString("attname");
                String pkType = rs.getString("pk_type");
                assertThat(pkCol).as("primary key column on %s", table).isEqualTo("id");
                assertThat(pkType).as("primary key type on %s", table).isEqualTo("uuid");
                foundTables.add(table);
            }
        }
        assertThat(foundTables).containsAll(REQUIRED_TABLES);
        assertThat(foundTables).hasSize(29);
    }

    @Test
    void flywayHistoryRecordsAllMigrationsAsSuccessful() throws Exception {
        try (Connection conn = connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank")) {
            Set<String> versions = new HashSet<>();
            while (rs.next()) {
                assertThat(rs.getBoolean("success")).isTrue();
                versions.add(rs.getString("version"));
            }
            assertThat(versions).containsExactlyInAnyOrder(
                    "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16");
        }
    }

    @Test
    void enforcesEmailUniquenessCaseInsensitively() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            insertUser(conn, "Candidate@Example.com", "CANDIDATE");
            assertThatThrownBy(() -> insertUser(conn, "candidate@example.com", "CANDIDATE"))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("uq_users_email_lower");
            conn.rollback();
        }
    }

    @Test
    void preventsDuplicateExternalJobsAndAvoidsWeakFingerprintMerges() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID greenhouse = insertSource(conn, "gh-acme", "GREENHOUSE", "acme");
            UUID lever = insertSource(conn, "lv-acme", "LEVER", "acme");
            UUID jobId = insertJob(conn, "Backend Engineer", "Acme Corp", "fp-multi-source-001", "ACTIVE");

            insertSourceLink(conn, jobId, greenhouse, "12345", "https://boards.greenhouse.io/acme/jobs/12345", true);
            insertSourceLink(conn, jobId, lever, "abc-999", "https://jobs.lever.co/acme/abc-999", false);

            // Second primary link for the same canonical job fails.
            assertThatThrownBy(() -> insertSourceLink(
                    conn, jobId, lever, "abc-1000", "https://jobs.lever.co/acme/abc-1000", true))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("uq_source_job_links_primary_per_job");

            conn.rollback();
        }

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID greenhouse = insertSource(conn, "gh-dup", "GREENHOUSE", "dup");
            UUID jobId = insertJob(conn, "Platform Engineer", "Dup Inc", "fp-dup-001", "ACTIVE");
            insertSourceLink(conn, jobId, greenhouse, "ext-1", "https://boards.greenhouse.io/dup/jobs/1", true);

            assertThatThrownBy(() -> insertSourceLink(
                    conn, jobId, greenhouse, "ext-1", "https://boards.greenhouse.io/dup/jobs/1-alt", false))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("uq_source_job_links_external");
            conn.rollback();
        }

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            insertJob(conn, "SWE Intern", "FP Corp", "fp-same-001", "ARCHIVED");
            insertJob(conn, "SWE Intern", "FP Corp", "fp-same-001", "ACTIVE");

            insertJob(conn, "SWE Intern", "FP Corp", "fp-same-001", "ACTIVE");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM jobs WHERE content_fingerprint = 'fp-same-001' AND status = 'ACTIVE'");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(2);
            }
            conn.rollback();
        }
    }

    @Test
    void queuesMatchRecalculationAfterResumeJobAndPreferenceChanges() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID userId = insertUser(conn, "recompute@example.com", "CANDIDATE");
            UUID jobId = insertJob(conn, "Backend Engineer", "Recompute Co", "fp-recompute-001", "ACTIVE");
            UUID resumeId;
            try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO resumes (
                        user_id, title, original_filename, storage_key, mime_type,
                        file_size_bytes, sha256_checksum, parse_status, extracted_text, is_primary
                    ) VALUES (?, 'Resume', 'resume.pdf', 'recompute-key', 'application/pdf',
                              2048, REPEAT('b', 64), 'PARSED', 'Initial resume text', TRUE)
                    RETURNING id
                    """)) {
                ps.setObject(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    resumeId = rs.getObject(1, UUID.class);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO job_matches (user_id, resume_id, job_id, overall_score)
                    VALUES (?, ?, ?, 50)
                    """)) {
                ps.setObject(1, userId);
                ps.setObject(2, resumeId);
                ps.setObject(3, jobId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE resumes SET extracted_text = 'Updated resume text' WHERE id = ?")) {
                ps.setObject(1, resumeId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO job_preferences (user_id, work_modes)
                    VALUES (?, ARRAY['REMOTE'])
                    """)) {
                ps.setObject(1, userId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE jobs SET description_text = 'Updated job description' WHERE id = ?")) {
                ps.setObject(1, jobId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement("""
                    SELECT q.status, m.recompute_pending
                    FROM match_recompute_queue q
                    JOIN job_matches m USING (user_id, resume_id, job_id)
                    WHERE q.user_id = ? AND q.resume_id = ? AND q.job_id = ?
                    """)) {
                ps.setObject(1, userId);
                ps.setObject(2, resumeId);
                ps.setObject(3, jobId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString("status")).isEqualTo("PENDING");
                    assertThat(rs.getBoolean("recompute_pending")).isTrue();
                    assertThat(rs.next()).isFalse();
                }
            }
            conn.rollback();
        }
    }

    @Test
    void enforcesOwnershipConstraintsForResumesAndApplicationEvents() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID alice = insertUser(conn, "alice-own@example.com", "CANDIDATE");
            UUID bob = insertUser(conn, "bob-own@example.com", "CANDIDATE");
            UUID aliceResume = insertResume(conn, alice, "alice-key-1");
            UUID jobId = insertJob(conn, "Spring Engineer", "Secure Corp", "fp-own-001", "ACTIVE");

            // Bob cannot reference Alice's resume in job_matches.
            assertConstraintViolation(conn, "fk_job_matches_resume_owner", () -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO job_matches (user_id, resume_id, job_id, overall_score)
                    VALUES (?, ?, ?, 85.00)
                """)) {
                    ps.setObject(1, bob);
                    ps.setObject(2, aliceResume);
                    ps.setObject(3, jobId);
                    ps.executeUpdate();
                }
            });

            // Bob cannot reference Alice's resume in applications.
            assertConstraintViolation(
                    conn, "fk_applications_resume_owner", () -> insertApplication(conn, bob, jobId, aliceResume));

            // Valid application for Alice works, and mismatched event owner fails.
            UUID aliceApp = insertApplication(conn, alice, jobId, aliceResume);
            assertConstraintViolation(conn, "fk_application_events_app_owner", () -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO application_events (application_id, user_id, event_type)
                    VALUES (?, ?, 'CREATED')
                """)) {
                    ps.setObject(1, aliceApp);
                    ps.setObject(2, bob);
                    ps.executeUpdate();
                }
            });

            conn.rollback();
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws SQLException;
    }

    private void assertConstraintViolation(Connection conn, String expectedConstraint, SqlAction action)
            throws SQLException {
        Savepoint sp = conn.setSavepoint();
        try {
            assertThatThrownBy(action::run)
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining(expectedConstraint);
        } finally {
            conn.rollback(sp);
        }
    }

    @Test
    void deletingResumeNullsOnlyResumeIdOnApplicationsAndEligibility() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID user = insertUser(conn, "delresume@example.com", "CANDIDATE");
            UUID resume = insertResume(conn, user, "del-resume-key");
            UUID jobId = insertJob(conn, "Data Intern", "KeepHistory Inc", "fp-del-001", "ACTIVE");
            UUID appId = insertApplication(conn, user, jobId, resume);

            try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO eligibility_results (user_id, job_id, resume_id, verdict)
                VALUES (?, ?, ?, 'ELIGIBLE')
            """)) {
                ps.setObject(1, user);
                ps.setObject(2, jobId);
                ps.setObject(3, resume);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM resumes WHERE id = ?")) {
                ps.setObject(1, resume);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT user_id, resume_id FROM applications WHERE id = ?")) {
                ps.setObject(1, appId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getObject("user_id", UUID.class)).isEqualTo(user);
                    assertThat(rs.getObject("resume_id")).isNull();
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT user_id, resume_id FROM eligibility_results WHERE user_id = ? AND job_id = ?")) {
                ps.setObject(1, user);
                ps.setObject(2, jobId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getObject("user_id", UUID.class)).isEqualTo(user);
                    assertThat(rs.getObject("resume_id")).isNull();
                }
            }
            conn.rollback();
        }
    }

    @Test
    void supportsFullTextSearchUpdatedAtTriggerAndCheckConstraints() throws Exception {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID jobId = insertJob(
                    conn,
                    "Java Spring Boot Backend Engineer",
                    "Vector Labs",
                    "fp-fts-001",
                    "ACTIVE"
            );

            try (PreparedStatement ps = conn.prepareStatement("""
                SELECT id FROM jobs
                WHERE search_vector @@ plainto_tsquery('english', 'spring boot backend')
            """);
                 ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getObject("id", UUID.class)).isEqualTo(jobId);
            }

            Timestamp before;
            try (PreparedStatement ps = conn.prepareStatement("SELECT updated_at FROM jobs WHERE id = ?")) {
                ps.setObject(1, jobId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    before = rs.getTimestamp("updated_at");
                }
            }

            // Force a later transaction timestamp check using an explicit past updated_at first.
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE jobs SET updated_at = ? WHERE id = ?")) {
                ps.setTimestamp(1, Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")));
                ps.setObject(2, jobId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT updated_at FROM jobs WHERE id = ?")) {
                ps.setObject(1, jobId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getTimestamp("updated_at")).isEqualTo(before);
                }
            }

            // Invalid role check constraint.
            assertThatThrownBy(() -> insertUser(conn, "badrole@example.com", "SUPERUSER"))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("chk_users_role");

            conn.rollback();
        }
    }

    @Test
    void candidateProfilesIncludesV6ColumnsAndCheckConstraints() throws Exception {
        Set<String> columns = new HashSet<>();
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement("""
                 SELECT column_name
                 FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name = 'candidate_profiles'
             """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                columns.add(rs.getString("column_name"));
            }
        }
        assertThat(columns).contains(
                "current_academic_year",
                "internship_available",
                "internship_min_duration_months",
                "internship_max_duration_months"
        );

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            UUID user = insertUser(conn, "v6check@example.com", "CANDIDATE");

            Savepoint sp1 = conn.setSavepoint();
            assertThatThrownBy(() -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO candidate_profiles (user_id, full_name, current_academic_year)
                    VALUES (?, 'Bad Year', 'YEAR_99')
                """)) {
                    ps.setObject(1, user);
                    ps.executeUpdate();
                }
            }).isInstanceOf(SQLException.class)
                    .hasMessageContaining("chk_candidate_profiles_academic_year");
            conn.rollback(sp1);

            Savepoint sp2 = conn.setSavepoint();
            assertThatThrownBy(() -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                    INSERT INTO candidate_profiles (
                        user_id, full_name, internship_available,
                        internship_min_duration_months, internship_max_duration_months
                    ) VALUES (?, 'Bad Duration', TRUE, 6, 3)
                """)) {
                    ps.setObject(1, user);
                    ps.executeUpdate();
                }
            }).isInstanceOf(SQLException.class)
                    .hasMessageContaining("chk_candidate_profiles_internship_duration");
            conn.rollback(sp2);

            conn.rollback();
        }
    }

    private UUID insertUser(Connection conn, String email, String role) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO users (email, password_hash, role)
            VALUES (?, 'hashed-password', ?)
            RETURNING id
        """)) {
            ps.setString(1, email);
            ps.setString(2, role);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getObject(1, UUID.class);
            }
        }
    }

    private UUID insertResume(Connection conn, UUID userId, String storageKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO resumes (
                user_id, title, original_filename, storage_key, mime_type, file_size_bytes, sha256_checksum
            ) VALUES (?, 'Main Resume', 'resume.pdf', ?, 'application/pdf', 2048, REPEAT('a', 64))
            RETURNING id
        """)) {
            ps.setObject(1, userId);
            ps.setString(2, storageKey);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getObject(1, UUID.class);
            }
        }
    }

    private UUID insertSource(Connection conn, String code, String type, String board) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO job_sources (code, name, source_type, board_identifier)
            VALUES (?, ?, ?, ?)
            RETURNING id
        """)) {
            ps.setString(1, code);
            ps.setString(2, code);
            ps.setString(3, type);
            ps.setString(4, board);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getObject(1, UUID.class);
            }
        }
    }

    private UUID insertJob(Connection conn, String title, String company, String fp, String status)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO jobs (
                title, company_name, normalized_title, normalized_company_name, normalized_location,
                description_text, canonical_apply_url, content_fingerprint, status
            ) VALUES (?, ?, LOWER(?), LOWER(?), '', 'Build APIs and backend services.',
                      'https://example.com/apply', ?, ?)
            RETURNING id
        """)) {
            ps.setString(1, title);
            ps.setString(2, company);
            ps.setString(3, title);
            ps.setString(4, company);
            ps.setString(5, fp);
            ps.setString(6, status);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getObject(1, UUID.class);
            }
        }
    }

    private void insertSourceLink(
            Connection conn,
            UUID jobId,
            UUID sourceId,
            String externalId,
            String url,
            boolean isPrimary) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO source_job_links (
                job_id, job_source_id, external_job_id, external_url, canonical_url, apply_url, source_attribution, is_primary
            ) VALUES (?, ?, ?, ?, ?, ?, 'test-source', ?)
        """)) {
            ps.setObject(1, jobId);
            ps.setObject(2, sourceId);
            ps.setString(3, externalId);
            ps.setString(4, url);
            ps.setString(5, url);
            ps.setString(6, url);
            ps.setBoolean(7, isPrimary);
            ps.executeUpdate();
        }
    }

    private UUID insertApplication(Connection conn, UUID userId, UUID jobId, UUID resumeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO applications (user_id, job_id, resume_id, status)
            VALUES (?, ?, ?, 'APPLIED')
            RETURNING id
        """)) {
            ps.setObject(1, userId);
            ps.setObject(2, jobId);
            ps.setObject(3, resumeId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getObject(1, UUID.class);
            }
        }
    }
}
