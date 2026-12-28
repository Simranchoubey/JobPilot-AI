package com.jobpilot.ingestion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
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

    private static final String JOB_CANDIDATE_SELECT = """
            SELECT j.id, j.company_name, j.title, j.location_text, j.description_text,
                   j.normalized_company_name, j.canonical_apply_url, j.canonical_identifier,
                   l.job_source_id, l.external_job_id
            FROM jobs j
            LEFT JOIN source_job_links l ON l.job_id = j.id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final JobDuplicateDetectionService duplicateDetectionService;

    public JobIngestionRepository(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            JobDuplicateDetectionService duplicateDetectionService) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.duplicateDetectionService = duplicateDetectionService;
    }

    public List<ConfiguredJobSource> findEnabledSources() {
        return jdbcTemplate.query("""
                SELECT id, source_type, name, board_identifier, base_url, config::text
                FROM job_sources
                WHERE is_enabled = TRUE
                  AND (board_identifier IS NOT NULL OR base_url IS NOT NULL)
                  AND source_type IN (
                      'GREENHOUSE', 'LEVER', 'ASHBY', 'WORKDAY',
                      'SMARTRECRUITERS', 'PERSONIO', 'PINPOINT', 'RECRUITEE', 'WORKABLE', 'TEAMTAILOR'
                  )
                  AND (sync_interval_minutes IS NULL OR last_synced_at IS NULL
                       OR last_synced_at <= NOW() - (sync_interval_minutes * INTERVAL '1 minute'))
                ORDER BY source_type, name
                """, (rs, rowNum) -> new ConfiguredJobSource(
                rs.getObject("id", UUID.class),
                rs.getString("source_type"),
                rs.getString("name"),
                rs.getString("board_identifier"),
                rs.getString("base_url"),
                rs.getString("config")));
    }

    public List<ConfiguredJobSource> findAllEnabledSourcesForManualSync() {
        return jdbcTemplate.query("""
                SELECT id, source_type, name, board_identifier, base_url, config::text
                FROM job_sources
                WHERE is_enabled = TRUE
                ORDER BY source_type, name
                """, (rs, rowNum) -> new ConfiguredJobSource(
                rs.getObject("id", UUID.class),
                rs.getString("source_type"),
                rs.getString("name"),
                rs.getString("board_identifier"),
                rs.getString("base_url"),
                rs.getString("config")));
    }

    public ConfiguredJobSource findSource(UUID sourceId) {
        List<ConfiguredJobSource> sources = jdbcTemplate.query("""
                SELECT id, source_type, name, board_identifier, base_url, config::text
                FROM job_sources
                WHERE id = ?
                """, (rs, rowNum) -> new ConfiguredJobSource(
                rs.getObject("id", UUID.class),
                rs.getString("source_type"),
                rs.getString("name"),
                rs.getString("board_identifier"),
                rs.getString("base_url"),
                rs.getString("config")), sourceId);
        return sources.isEmpty() ? null : sources.getFirst();
    }

    public UUID startIngestionLog(UUID sourceId, String triggerType, UUID triggeredByUserId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ingestion_logs (job_source_id, triggered_by_user_id, trigger_type, status)
                VALUES (?, ?, ?, 'STARTED')
                RETURNING id
                """, UUID.class, sourceId, triggeredByUserId, triggerType);
    }

    public void finishIngestionLog(
            UUID logId,
            String status,
            int fetched,
            int created,
            int updated,
            int duplicates,
            int reviewRequired,
            int errors,
            String errorSummary) {
        jdbcTemplate.update("""
                UPDATE ingestion_logs
                SET status = ?, finished_at = NOW(), fetched_count = ?, created_count = ?,
                    updated_count = ?, duplicate_count = ?, review_required_count = ?,
                    error_count = ?, error_summary = ?
                WHERE id = ?
                """, status, fetched, created, updated, duplicates, reviewRequired, errors, errorSummary, logId);
    }

    @Transactional
    public JobPersistenceResult persist(ConfiguredJobSource source, JobListing listing) {
        JobDuplicateDetectionService.NormalizedJob normalized =
                duplicateDetectionService.normalize(source.id(), listing);
        String metadata = json(listing.rawRecord());

        List<JobDuplicateDetectionService.ExistingJob> candidates =
                findBySourceId(source.id(), listing.externalId());
        JobDuplicateDetectionService.Detection detection = duplicateDetectionService.detect(normalized, candidates);
        if (detection.kind() == JobDuplicateDetectionService.Kind.EXACT) {
            updateCanonicalJob(detection.matchedJobId(), normalized, listing, metadata);
            upsertSourceLink(source, listing, normalized.canonicalApplicationUrl(),
                    canonicalizeExternalUrl(listing.externalUrl()), listing.applicationUrl(),
                    detection.matchedJobId(), false, metadata);
            return new JobPersistenceResult(JobPersistenceResult.Kind.UPDATED);
        }

        candidates = findByCanonicalIdentifiers(normalized);
        detection = duplicateDetectionService.detect(normalized, candidates);
        if (detection.kind() == JobDuplicateDetectionService.Kind.EXACT) {
            UUID jobId = detection.matchedJobId();
            updateCanonicalJob(jobId, normalized, listing, metadata);
            upsertSourceLink(source, listing, normalized.canonicalApplicationUrl(),
                    canonicalizeExternalUrl(listing.externalUrl()), listing.applicationUrl(), jobId, false, metadata);
            return new JobPersistenceResult(JobPersistenceResult.Kind.DUPLICATE);
        }

        candidates = findProbableCandidates(normalized);
        detection = duplicateDetectionService.detect(normalized, candidates);
        boolean needsReview = detection.kind() == JobDuplicateDetectionService.Kind.PROBABLE;
        UUID possibleDuplicateId = needsReview ? detection.matchedJobId() : null;
        String jobStatus = needsReview ? "NEEDS_REVIEW" : "ACTIVE";
        String enrichedMetadata = needsReview
                ? jsonWithReviewEvidence(listing.rawRecord(), possibleDuplicateId, detection.evidence())
                : metadata;

        UUID jobId = jdbcTemplate.queryForObject("""
                INSERT INTO jobs (
                    title, company_name, normalized_title, normalized_company_name, normalized_location,
                    location_text, department, work_mode, employment_type,
                    salary_min, salary_max, salary_currency, salary_period,
                    description_text, canonical_apply_url, canonical_identifier, primary_source_id,
                    content_fingerprint, status, posted_at, first_seen_at, last_seen_at,
                    missed_sync_count, possible_duplicate_of, metadata
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW(), 0, ?, ?::jsonb)
                RETURNING id
                """, UUID.class,
                normalized.title(), normalized.companyName(), normalized.normalizedTitle(),
                normalized.normalizedCompany(), normalized.normalizedLocation(), nullToEmpty(normalized.location()),
                listing.department(), listing.workplaceType(), listing.employmentType(),
                listing.salaryMin(), listing.salaryMax(), listing.salaryCurrency(), listing.salaryPeriod(),
                nullToEmpty(normalized.description()),
                normalized.canonicalApplicationUrl(), normalized.canonicalIdentifier(), source.id(),
                fingerprint(normalized), jobStatus, timestamp(listing.postedAt()), possibleDuplicateId, enrichedMetadata);

        upsertSourceLink(source, listing, normalized.canonicalApplicationUrl(),
                canonicalizeExternalUrl(listing.externalUrl()), listing.applicationUrl(), jobId, !needsReview, metadata);
        return new JobPersistenceResult(needsReview
                ? JobPersistenceResult.Kind.NEEDS_REVIEW
                : JobPersistenceResult.Kind.CREATED);
    }

    public void markSourceSynced(UUID sourceId) {
        jdbcTemplate.update("UPDATE job_sources SET last_synced_at = NOW() WHERE id = ?", sourceId);
    }

    public void recordSourceSyncOutcome(
            UUID sourceId,
            String status,
            int importedCount,
            String errorSummary) {
        boolean succeeded = "SUCCEEDED".equals(status) || "PARTIAL".equals(status);
        jdbcTemplate.update("""
                UPDATE job_sources
                SET last_synced_at = NOW(),
                    last_success_at = CASE WHEN ? THEN NOW() ELSE last_success_at END,
                    last_sync_status = ?,
                    last_error = ?,
                    jobs_imported = (
                        SELECT COUNT(DISTINCT l.job_id)
                        FROM source_job_links l
                        WHERE l.job_source_id = ?
                    )
                WHERE id = ?
                """, succeeded, status, errorSummary, sourceId, sourceId);
    }

    @Transactional
    public int reconcileMissingJobs(UUID sourceId, Instant syncStartedAt) {
        Timestamp startedTs = Timestamp.from(syncStartedAt);
        jdbcTemplate.update("""
                UPDATE jobs
                SET missed_sync_count = missed_sync_count + 1
                WHERE primary_source_id = ?
                  AND status = 'ACTIVE'
                  AND last_seen_at < ?
                """, sourceId, startedTs);
        return jdbcTemplate.update("""
                UPDATE jobs
                SET status = 'EXPIRED',
                    expires_at = COALESCE(expires_at, NOW())
                WHERE primary_source_id = ?
                  AND status = 'ACTIVE'
                  AND missed_sync_count >= 3
                """, sourceId);
    }

    public ListingStatusUpdate refreshListingStatuses(Duration staleAfter) {
        if (staleAfter == null || staleAfter.isNegative() || staleAfter.toSeconds() < 1) {
            throw new IllegalArgumentException("Stale listing duration must be positive");
        }
        int expired = jdbcTemplate.update("""
                UPDATE jobs SET status = 'EXPIRED'
                WHERE status IN ('ACTIVE', 'NEEDS_REVIEW')
                  AND expires_at IS NOT NULL AND expires_at <= NOW()
                """);
        int stale = jdbcTemplate.update("""
                UPDATE jobs SET status = 'NEEDS_REVIEW'
                WHERE status = 'ACTIVE' AND expires_at IS NULL
                  AND last_seen_at <= NOW() - (? * INTERVAL '1 second')
                """, staleAfter.toSeconds());
        return new ListingStatusUpdate(stale, expired);
    }

    private List<JobDuplicateDetectionService.ExistingJob> findBySourceId(UUID sourceId, String externalId) {
        return jdbcTemplate.query(JOB_CANDIDATE_SELECT + """
                WHERE l.job_source_id = ? AND l.external_job_id = ?
                """, this::mapCandidate, sourceId, externalId);
    }

    private List<JobDuplicateDetectionService.ExistingJob> findByCanonicalIdentifiers(
            JobDuplicateDetectionService.NormalizedJob incoming) {
        return jdbcTemplate.query(JOB_CANDIDATE_SELECT + """
                WHERE j.status IN ('ACTIVE', 'NEEDS_REVIEW', 'EXPIRED')
                  AND (j.canonical_apply_url = ? OR j.canonical_identifier = ?)
                """, this::mapCandidate, incoming.canonicalApplicationUrl(), incoming.canonicalIdentifier());
    }

    private List<JobDuplicateDetectionService.ExistingJob> findProbableCandidates(
            JobDuplicateDetectionService.NormalizedJob incoming) {
        return jdbcTemplate.query(JOB_CANDIDATE_SELECT + """
                WHERE j.normalized_company_name = ?
                  AND j.status IN ('ACTIVE', 'NEEDS_REVIEW')
                  AND l.job_source_id <> ?
                ORDER BY j.last_seen_at DESC
                LIMIT 100
                """, this::mapCandidate, incoming.normalizedCompany(), incoming.sourceId());
    }

    private JobDuplicateDetectionService.ExistingJob mapCandidate(
            java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new JobDuplicateDetectionService.ExistingJob(
                rs.getObject("id", UUID.class),
                rs.getObject("job_source_id", UUID.class),
                rs.getString("external_job_id"),
                rs.getString("company_name"),
                rs.getString("title"),
                rs.getString("location_text"),
                rs.getString("description_text"),
                rs.getString("normalized_company_name"),
                rs.getString("canonical_apply_url"),
                rs.getString("canonical_identifier"));
    }

    private void updateCanonicalJob(
            UUID jobId,
            JobDuplicateDetectionService.NormalizedJob normalized,
            JobListing listing,
            String metadata) {
        jdbcTemplate.update("""
                UPDATE jobs
                SET title = ?, company_name = ?, normalized_title = ?, normalized_company_name = ?,
                    normalized_location = ?,
                    location_text = COALESCE(NULLIF(?, ''), location_text),
                    department = COALESCE(NULLIF(?, ''), department),
                    work_mode = CASE WHEN ? = 'UNKNOWN' THEN work_mode ELSE ? END,
                    employment_type = CASE WHEN ? = 'UNKNOWN' THEN employment_type ELSE ? END,
                    salary_min = COALESCE(?, salary_min),
                    salary_max = COALESCE(?, salary_max),
                    salary_currency = COALESCE(?, salary_currency),
                    salary_period = COALESCE(?, salary_period),
                    description_text = COALESCE(NULLIF(?, ''), description_text),
                    canonical_apply_url = ?, canonical_identifier = COALESCE(?, canonical_identifier),
                    posted_at = COALESCE(posted_at, ?),
                    status = CASE WHEN status = 'EXPIRED' AND (expires_at IS NULL OR expires_at > NOW())
                                  THEN 'ACTIVE' ELSE status END,
                    missed_sync_count = 0,
                    last_seen_at = NOW(), metadata = metadata || ?::jsonb
                WHERE id = ?
                """, normalized.title(), normalized.companyName(), normalized.normalizedTitle(),
                normalized.normalizedCompany(), normalized.normalizedLocation(), nullToEmpty(normalized.location()),
                nullToEmpty(listing.department()),
                listing.workplaceType(), listing.workplaceType(), listing.employmentType(), listing.employmentType(),
                listing.salaryMin(), listing.salaryMax(), listing.salaryCurrency(), listing.salaryPeriod(),
                nullToEmpty(normalized.description()), normalized.canonicalApplicationUrl(),
                normalized.canonicalIdentifier(), timestamp(listing.postedAt()), metadata, jobId);
    }

    private void upsertSourceLink(
            ConfiguredJobSource source,
            JobListing listing,
            String canonicalApplicationUrl,
            String canonicalExternalUrl,
            String originalApplicationUrl,
            UUID jobId,
            boolean primary,
            String metadata) {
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
                """, jobId, source.id(), listing.externalId(), listing.externalUrl(), canonicalExternalUrl,
                originalApplicationUrl, source.companyName() + " via " + source.sourceType(),
                primary, metadata);
    }

    private String jsonWithReviewEvidence(Map<String, Object> raw, UUID candidateId, String evidence) {
        Map<String, Object> enriched = new LinkedHashMap<>(raw == null ? Map.of() : raw);
        enriched.put("possibleDuplicateJobId", candidateId.toString());
        enriched.put("duplicateEvidence", evidence);
        return json(enriched);
    }

    private String json(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Could not serialize source job metadata", exception);
        }
    }

    private static String canonicalizeExternalUrl(String url) {
        return JobDuplicateDetectionService.canonicalizeApplicationUrl(url);
    }

    private static String fingerprint(JobDuplicateDetectionService.NormalizedJob normalized) {
        String value = normalized.canonicalIdentifier() == null
                ? String.join("\u0000", normalized.normalizedCompany(), normalized.normalizedTitle(),
                        normalized.normalizedLocation(), normalized.canonicalApplicationUrl())
                : normalized.canonicalIdentifier();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    public record ListingStatusUpdate(int staleCount, int expiredCount) {
    }
}
