package com.jobpilot.ingestion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Repository
public class JobIngestionRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JobIngestionRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<ConfiguredJobSource> findEnabledSources() {
        return jdbcTemplate.query("""
                SELECT id, source_type, name, board_identifier, config::text
                FROM job_sources
                WHERE is_enabled = TRUE
                  AND board_identifier IS NOT NULL
                  AND source_type IN ('GREENHOUSE', 'LEVER', 'ASHBY')
                                    AND (sync_interval_minutes IS NULL OR last_synced_at IS NULL
                                             OR last_synced_at <= NOW() - (sync_interval_minutes * INTERVAL '1 minute'))
                ORDER BY source_type, name
                """, (rs, rowNum) -> new ConfiguredJobSource(
                rs.getObject("id", UUID.class),
                rs.getString("source_type"),
                rs.getString("name"),
                rs.getString("board_identifier"),
                rs.getString("config")));
    }

    public UUID startIngestionLog(UUID sourceId, String triggerType) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ingestion_logs (job_source_id, trigger_type, status)
                VALUES (?, ?, 'STARTED')
                RETURNING id
                """, UUID.class, sourceId, triggerType);
    }

    public void finishIngestionLog(
            UUID logId,
            String status,
            int fetched,
            int created,
            int updated,
            int duplicates,
            int errors,
            String errorSummary) {
        jdbcTemplate.update("""
                UPDATE ingestion_logs
                SET status = ?, finished_at = NOW(), fetched_count = ?, created_count = ?,
                    updated_count = ?, duplicate_count = ?, error_count = ?, error_summary = ?
                WHERE id = ?
                """, status, fetched, created, updated, duplicates, errors, errorSummary, logId);
    }

    @Transactional
    public JobPersistenceResult persist(ConfiguredJobSource source, JobListing listing) {
        String metadata = json(listing.rawRecord());
        List<UUID> existing = jdbcTemplate.query("""
                SELECT job_id FROM source_job_links
                WHERE job_source_id = ? AND external_job_id = ?
                """, (rs, rowNum) -> rs.getObject("job_id", UUID.class), source.id(), listing.externalId());

        UUID jobId;
        JobPersistenceResult.Kind outcome;
        if (!existing.isEmpty()) {
            jobId = existing.get(0);
            updateCanonicalJob(jobId, listing, metadata);
            outcome = JobPersistenceResult.Kind.UPDATED;
        } else {
            String fingerprint = fingerprint(listing);
            List<UpsertedJob> upserted = jdbcTemplate.query("""
                    INSERT INTO jobs (
                        title, company_name, location_text, work_mode, employment_type,
                        description_text, canonical_apply_url, primary_source_id,
                        content_fingerprint, posted_at, last_seen_at, metadata
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), ?::jsonb)
                    ON CONFLICT (content_fingerprint) WHERE status = 'ACTIVE'
                    DO UPDATE SET
                        title = EXCLUDED.title,
                        company_name = EXCLUDED.company_name,
                        location_text = COALESCE(NULLIF(EXCLUDED.location_text, ''), jobs.location_text),
                        work_mode = CASE WHEN EXCLUDED.work_mode = 'UNKNOWN' THEN jobs.work_mode ELSE EXCLUDED.work_mode END,
                        employment_type = CASE WHEN EXCLUDED.employment_type = 'UNKNOWN' THEN jobs.employment_type ELSE EXCLUDED.employment_type END,
                        description_text = COALESCE(NULLIF(EXCLUDED.description_text, ''), jobs.description_text),
                        posted_at = COALESCE(jobs.posted_at, EXCLUDED.posted_at),
                        last_seen_at = NOW(),
                        metadata = jobs.metadata || EXCLUDED.metadata
                    RETURNING id, (xmax = 0) AS inserted
                    """, (rs, rowNum) -> new UpsertedJob(
                    rs.getObject("id", UUID.class), rs.getBoolean("inserted")),
                    listing.title(), listing.companyName(), listing.location(), listing.workplaceType(),
                    listing.employmentType(), listing.description(), listing.applicationUrl(), source.id(),
                    fingerprint, timestamp(listing.postedAt()), metadata);
            UpsertedJob saved = upserted.get(0);
            jobId = saved.id();
            outcome = saved.inserted() ? JobPersistenceResult.Kind.CREATED : JobPersistenceResult.Kind.DUPLICATE;
        }

        jdbcTemplate.update("""
                INSERT INTO source_job_links (
                    job_id, job_source_id, external_job_id, external_url, canonical_url,
                    apply_url, source_attribution, is_primary, raw_metadata, last_seen_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, NOW())
                ON CONFLICT (job_source_id, external_job_id)
                DO UPDATE SET
                    job_id = EXCLUDED.job_id,
                    external_url = EXCLUDED.external_url,
                    canonical_url = EXCLUDED.canonical_url,
                    apply_url = EXCLUDED.apply_url,
                    source_attribution = EXCLUDED.source_attribution,
                    raw_metadata = EXCLUDED.raw_metadata,
                    last_seen_at = NOW()
                """, jobId, source.id(), listing.externalId(), listing.externalUrl(), listing.externalUrl(),
                listing.applicationUrl(), source.companyName() + " via " + source.sourceType(),
                outcome == JobPersistenceResult.Kind.CREATED, metadata);
        return new JobPersistenceResult(outcome);
    }

    public void markSourceSynced(UUID sourceId) {
        jdbcTemplate.update("UPDATE job_sources SET last_synced_at = NOW() WHERE id = ?", sourceId);
    }

    private void updateCanonicalJob(UUID jobId, JobListing listing, String metadata) {
        jdbcTemplate.update("""
                UPDATE jobs
                SET title = ?, company_name = ?,
                    location_text = COALESCE(NULLIF(?, ''), location_text),
                    work_mode = CASE WHEN ? = 'UNKNOWN' THEN work_mode ELSE ? END,
                    employment_type = CASE WHEN ? = 'UNKNOWN' THEN employment_type ELSE ? END,
                    description_text = COALESCE(NULLIF(?, ''), description_text),
                    posted_at = COALESCE(posted_at, ?), last_seen_at = NOW(),
                    metadata = metadata || ?::jsonb
                WHERE id = ?
                """, listing.title(), listing.companyName(), listing.location(), listing.workplaceType(),
                listing.workplaceType(), listing.employmentType(), listing.employmentType(), listing.description(),
                timestamp(listing.postedAt()), metadata, jobId);
    }

    private String json(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Could not serialize source job metadata", exception);
        }
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static String fingerprint(JobListing listing) {
        String stableKey = String.join("|", normalize(listing.title()), normalize(listing.companyName()),
                normalize(listing.location()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(stableKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase().replaceAll("\\s+", " ");
    }

    private record UpsertedJob(UUID id, boolean inserted) {
    }
}