package com.jobpilot.ingestion;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.client.MockRestServiceServer;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "JOBPILOT_TEST_DB_URL", matches = ".+")
class JobIngestionPostgresIntegrationTest {

    @Test
    void fetchesNormalizesAndPersistsJobsWithoutCrossSourceDuplicates() {
        String databaseUrl = System.getenv("JOBPILOT_TEST_DB_URL");
        String databaseUser = System.getenv().getOrDefault("JOBPILOT_TEST_DB_USER", "jobpilot");
        String databasePassword = System.getenv().getOrDefault("JOBPILOT_TEST_DB_PASSWORD", "");
        Flyway.configure()
                .dataSource(databaseUrl, databaseUser, databasePassword)
                .locations("classpath:db/migration")
                .load()
                .migrate();

        DriverManagerDataSource dataSource = new DriverManagerDataSource(databaseUrl, databaseUser, databasePassword);
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        JobIngestionRepository repository = new JobIngestionRepository(jdbcTemplate, new ObjectMapper());
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        String token = "fixture-" + UUID.randomUUID();
        String otherToken = token + "-other";
        UUID sourceId = insertSource(jdbcTemplate, "Acme Corp", token);
        UUID otherSourceId = insertSource(jdbcTemplate, "Acme Corp", otherToken);
        ConfiguredJobSource source = new ConfiguredJobSource(sourceId, "GREENHOUSE", "Acme Corp", token, "{}");
        ConfiguredJobSource otherSource = new ConfiguredJobSource(
                otherSourceId, "GREENHOUSE", "Acme Corp", otherToken, "{}");
        String title = "Platform Engineer " + token;
        String listingJson = """
                {"jobs":[{"id":98765,"title":"%s","location":{"name":"Remote"},
                  "absolute_url":"https://boards.greenhouse.io/acme/jobs/98765",
                                                                        "content":"<p>Build reliable services.</p>"}]}
                """.formatted(title);
        expectBoard(server, token, listingJson);
        expectBoard(server, otherToken, listingJson);
        GreenhouseJobSourceConnector connector = new GreenhouseJobSourceConnector(restTemplate, java.time.Duration.ZERO);
        JobIngestionService service = new JobIngestionService(repository, List.of(connector));

        try {
                        assertThat(repository.findEnabledSources())
                                        .extracting(ConfiguredJobSource::id)
                                        .containsExactlyInAnyOrder(sourceId, otherSourceId);
            service.ingestSource(source, "MANUAL_ADMIN");
            service.ingestSource(otherSource, "MANUAL_ADMIN");

            assertThat(jdbcTemplate.queryForObject("""
                    SELECT COUNT(DISTINCT job_id) FROM source_job_links
                    WHERE job_source_id IN (?, ?)
                    """, Integer.class, sourceId, otherSourceId)).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM source_job_links
                    WHERE job_source_id IN (?, ?) AND apply_url = ?
                    """, Integer.class, sourceId, otherSourceId,
                    "https://boards.greenhouse.io/acme/jobs/98765")).isEqualTo(2);
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT description_text FROM jobs
                    WHERE primary_source_id = ? AND title = ?
                    """, String.class, sourceId, title)).isEqualTo("Build reliable services.");
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM ingestion_logs
                    WHERE job_source_id IN (?, ?) AND status = 'SUCCEEDED'
                      AND fetched_count = 1 AND finished_at IS NOT NULL
                    """, Integer.class, sourceId, otherSourceId)).isEqualTo(2);
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT duplicate_count FROM ingestion_logs WHERE job_source_id = ?
                    ORDER BY started_at DESC LIMIT 1
                    """, Integer.class, otherSourceId)).isEqualTo(1);
            server.verify();
        } finally {
            jdbcTemplate.update("DELETE FROM ingestion_logs WHERE job_source_id IN (?, ?)", sourceId, otherSourceId);
            jdbcTemplate.update("DELETE FROM source_job_links WHERE job_source_id IN (?, ?)", sourceId, otherSourceId);
            jdbcTemplate.update("DELETE FROM jobs WHERE title = ? AND company_name = 'Acme Corp'", title);
            jdbcTemplate.update("DELETE FROM job_sources WHERE id IN (?, ?)", sourceId, otherSourceId);
        }
    }

    private static UUID insertSource(JdbcTemplate jdbcTemplate, String sourceName, String boardIdentifier) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO job_sources (code, name, source_type, board_identifier)
                VALUES (?, ?, 'GREENHOUSE', ?)
                RETURNING id
                """, UUID.class, "test-" + UUID.randomUUID(), sourceName, boardIdentifier);
    }

    private static void expectBoard(MockRestServiceServer server, String token, String response) {
        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/" + token + "/jobs?content=true"))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }
}