package com.jobpilot.jobs.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.recommendations.RecommendationCandidateContext;
import com.jobpilot.recommendations.RecommendationScoreComponent;
import com.jobpilot.recommendations.RankedRecommendation;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

@Repository
public class JobRecommendationRepository {

    private static final TypeReference<List<RecommendationScoreComponent>> COMPONENTS_TYPE =
            new TypeReference<>() {
            };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public JobRecommendationRepository(
            NamedParameterJdbcTemplate jdbc,
            ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public RecommendationCandidateContext loadCandidateContext(UUID userId) {
        CandidateProfile profile = jdbc.queryForObject("""
                SELECT cp.experience_years,
                       cp.internship_min_duration_months,
                       cp.internship_max_duration_months,
                       COALESCE(jp.desired_roles, ARRAY[]::TEXT[]) AS desired_roles,
                       COALESCE(jp.preferred_locations, ARRAY[]::TEXT[]) AS preferred_locations,
                       COALESCE(jp.employment_types, ARRAY[]::TEXT[]) AS employment_types,
                       COALESCE(jp.work_modes, ARRAY[]::TEXT[]) AS work_modes,
                       COALESCE(jp.excluded_companies, ARRAY[]::TEXT[]) AS excluded_companies,
                       COALESCE(jp.open_to_relocation, FALSE) AS open_to_relocation
                FROM users u
                LEFT JOIN candidate_profiles cp ON cp.user_id = u.id
                LEFT JOIN job_preferences jp ON jp.user_id = u.id
                WHERE u.id = :userId
                """, new MapSqlParameterSource("userId", userId), (rs, rowNum) -> new CandidateProfile(
                rs.getBigDecimal("experience_years"),
                nullableInteger(rs, "internship_min_duration_months"),
                nullableInteger(rs, "internship_max_duration_months"),
                textArray(rs, "desired_roles"),
                textArray(rs, "preferred_locations"),
                textArray(rs, "employment_types"),
                textArray(rs, "work_modes"),
                textArray(rs, "excluded_companies"),
                rs.getBoolean("open_to_relocation")));

        Set<String> skills = new HashSet<>(jdbc.query("""
                SELECT DISTINCT LOWER(BTRIM(s.name))
                FROM skills s
                WHERE EXISTS (
                    SELECT 1 FROM candidate_skills cs
                    WHERE cs.skill_id = s.id AND cs.user_id = :userId
                ) OR EXISTS (
                    SELECT 1
                    FROM resume_skills rs
                    JOIN resumes r ON r.id = rs.resume_id
                    WHERE rs.skill_id = s.id
                      AND rs.user_id = :userId
                      AND r.is_primary = TRUE
                      AND r.parse_status = 'PARSED'
                )
                ORDER BY 1
                """, new MapSqlParameterSource("userId", userId), (rs, rowNum) -> rs.getString(1)));

        List<RecommendationCandidateContext.SavedJobProfile> savedJobs = jdbc.query("""
                SELECT j.title,
                       COALESCE(STRING_AGG(DISTINCT LOWER(BTRIM(s.name)), E'\\n'
                           ORDER BY LOWER(BTRIM(s.name))), '') AS skills
                FROM saved_jobs sj
                JOIN jobs j ON j.id = sj.job_id
                LEFT JOIN job_skills js ON js.job_id = j.id
                LEFT JOIN skills s ON s.id = js.skill_id
                WHERE sj.user_id = :userId
                GROUP BY j.id, j.title
                """, new MapSqlParameterSource("userId", userId), (rs, rowNum) ->
                new RecommendationCandidateContext.SavedJobProfile(
                        rs.getString("title"), lines(rs.getString("skills"))));

        Set<UUID> appliedJobIds = new HashSet<>(jdbc.query("""
                SELECT DISTINCT job_id
                FROM applications
                WHERE user_id = :userId
                  AND status IN ('APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')
                """, new MapSqlParameterSource("userId", userId),
                (rs, rowNum) -> rs.getObject("job_id", UUID.class)));

        return new RecommendationCandidateContext(
                skills,
                profile.experienceYears(),
                profile.desiredRoles(),
                profile.preferredLocations(),
                profile.employmentTypes(),
                profile.workModes(),
                profile.excludedCompanies(),
                profile.openToRelocation(),
                profile.internshipMinDurationMonths(),
                profile.internshipMaxDurationMonths(),
                savedJobs,
                appliedJobIds);
    }

    public Map<UUID, JobSignals> loadJobSignals(UUID userId, List<UUID> jobIds) {
        if (jobIds.isEmpty()) {
            return Map.of();
        }
        List<JobSignals> signals = jdbc.query("""
                SELECT j.id, j.canonical_identifier, j.content_fingerprint,
                       CASE WHEN COALESCE(jm.recompute_pending, FALSE) = FALSE
                            THEN jm.semantic_score END AS semantic_score,
                       COALESCE(
                           CASE WHEN duration.min_months ~ '^[0-9]{1,2}$'
                                THEN duration.min_months::INTEGER END,
                           CASE WHEN duration.single_months ~ '^[0-9]{1,2}$'
                                THEN duration.single_months::INTEGER END
                       ) AS duration_min_months,
                       COALESCE(
                           CASE WHEN duration.max_months ~ '^[0-9]{1,2}$'
                                THEN duration.max_months::INTEGER END,
                           CASE WHEN duration.single_months ~ '^[0-9]{1,2}$'
                                THEN duration.single_months::INTEGER END
                       ) AS duration_max_months
                FROM jobs j
                LEFT JOIN resumes r
                  ON r.user_id = :userId
                 AND r.is_primary = TRUE
                 AND r.parse_status = 'PARSED'
                LEFT JOIN job_matches jm
                  ON jm.user_id = :userId
                 AND jm.resume_id = r.id
                 AND jm.job_id = j.id
                 AND jm.recompute_pending = FALSE
                CROSS JOIN LATERAL (
                    SELECT j.metadata #>> '{eligibilityRequirements,durationMinMonths}' AS min_months,
                           j.metadata #>> '{eligibilityRequirements,durationMaxMonths}' AS max_months,
                           j.metadata ->> 'internshipDurationMonths' AS single_months
                ) duration
                WHERE j.id IN (:jobIds)
                """, new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("jobIds", jobIds), (rs, rowNum) -> new JobSignals(
                rs.getObject("id", UUID.class),
                rs.getString("canonical_identifier"),
                rs.getString("content_fingerprint"),
                rs.getBigDecimal("semantic_score"),
                nullableInteger(rs, "duration_min_months"),
                nullableInteger(rs, "duration_max_months")));
        return signals.stream().collect(Collectors.toMap(JobSignals::jobId, value -> value));
    }

    public CacheState lockCacheState(UUID userId) {
        jdbc.update("""
                INSERT INTO recommendation_cache_state (user_id)
                VALUES (:userId)
                ON CONFLICT (user_id) DO NOTHING
                """, new MapSqlParameterSource("userId", userId));
        return jdbc.queryForObject("""
                SELECT generated_at, catalog_revision, item_count
                FROM recommendation_cache_state
                WHERE user_id = :userId
                FOR UPDATE
                """, new MapSqlParameterSource("userId", userId), (rs, rowNum) -> new CacheState(
                rs.getTimestamp("generated_at").toInstant(),
                rs.getLong("catalog_revision"),
                rs.getInt("item_count")));
    }

    public long catalogRevision() {
        Long revision = jdbc.getJdbcTemplate().queryForObject(
                """
                SELECT revision FROM recommendation_catalog_revision
                WHERE id = '00000000-0000-4000-8000-000000000001'
                """, Long.class);
        if (revision == null) {
            throw new IllegalStateException("Recommendation catalog revision is missing.");
        }
        return revision;
    }

    public void replaceCache(UUID userId, long catalogRevision, List<RankedRecommendation> ranked) {
        jdbc.update("DELETE FROM job_recommendation_cache_entries WHERE user_id = :userId",
                new MapSqlParameterSource("userId", userId));
        SqlParameterSource[] entries = new SqlParameterSource[ranked.size()];
        for (int index = 0; index < ranked.size(); index++) {
            RankedRecommendation recommendation = ranked.get(index);
            entries[index] = new MapSqlParameterSource()
                    .addValue("userId", userId)
                    .addValue("jobId", recommendation.jobId())
                    .addValue("position", index + 1)
                    .addValue("score", recommendation.score())
                    .addValue("explanation", recommendation.explanation())
                    .addValue("components", serializeComponents(recommendation.scoreBreakdown()));
        }
        if (entries.length > 0) {
            jdbc.batchUpdate("""
                    INSERT INTO job_recommendation_cache_entries (
                        user_id, job_id, ranking_position, score, explanation, score_breakdown
                    ) VALUES (
                        :userId, :jobId, :position, :score, :explanation, CAST(:components AS JSONB)
                    )
                    """, entries);
        }
        jdbc.update("""
                UPDATE recommendation_cache_state
                SET generated_at = :generatedAt,
                    catalog_revision = :catalogRevision,
                    item_count = :itemCount
                WHERE user_id = :userId
                """, new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("generatedAt", Timestamp.from(Instant.now()))
                .addValue("catalogRevision", catalogRevision)
                .addValue("itemCount", ranked.size()));
    }

    public CachePage cachedPage(UUID userId, int page, int size) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("limit", size)
                .addValue("offset", (long) page * size);
        long total = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM job_recommendation_cache_entries e
                JOIN jobs j ON j.id = e.job_id
                WHERE e.user_id = :userId
                  AND j.status = 'ACTIVE'
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND j.possible_duplicate_of IS NULL
                """, parameters, Long.class);
        List<CachedRecommendation> entries = jdbc.query("""
                SELECT e.job_id, e.score, e.explanation, e.score_breakdown
                FROM job_recommendation_cache_entries e
                JOIN jobs j ON j.id = e.job_id
                WHERE e.user_id = :userId
                  AND j.status = 'ACTIVE'
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND j.possible_duplicate_of IS NULL
                ORDER BY e.ranking_position
                LIMIT :limit OFFSET :offset
                """, parameters, (rs, rowNum) -> new CachedRecommendation(
                rs.getObject("job_id", UUID.class),
                rs.getBigDecimal("score"),
                rs.getString("explanation"),
                deserializeComponents(rs.getString("score_breakdown"))));
        Instant generatedAt = jdbc.queryForObject("""
                SELECT generated_at
                FROM recommendation_cache_state
                WHERE user_id = :userId
                """, new MapSqlParameterSource("userId", userId), (rs, rowNum) ->
                rs.getTimestamp("generated_at").toInstant());
        return new CachePage(entries, total, generatedAt);
    }

    private String serializeComponents(List<RecommendationScoreComponent> components) {
        try {
            return objectMapper.writeValueAsString(components);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize recommendation score details.", exception);
        }
    }

    private List<RecommendationScoreComponent> deserializeComponents(String value) {
        try {
            return objectMapper.readValue(value, COMPONENTS_TYPE);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored recommendation score details are not valid JSON.", exception);
        }
    }

    private static Integer nullableInteger(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Integer.class);
    }

    private static List<String> textArray(ResultSet rs, String column) throws SQLException {
        Array value = rs.getArray(column);
        if (value == null) {
            return List.of();
        }
        Object raw = value.getArray();
        if (!(raw instanceof String[] values)) {
            throw new SQLException("Expected a text array for " + column + ".");
        }
        return Arrays.stream(values).filter(item -> item != null && !item.isBlank()).toList();
    }

    private static Set<String> lines(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(value.split("\\n"))
                .filter(item -> !item.isBlank())
                .collect(Collectors.toUnmodifiableSet());
    }

    private record CandidateProfile(
            java.math.BigDecimal experienceYears,
            Integer internshipMinDurationMonths,
            Integer internshipMaxDurationMonths,
            List<String> desiredRoles,
            List<String> preferredLocations,
            List<String> employmentTypes,
            List<String> workModes,
            List<String> excludedCompanies,
            boolean openToRelocation) {
    }

    public record JobSignals(
            UUID jobId,
            String canonicalIdentifier,
            String contentFingerprint,
            java.math.BigDecimal semanticScore,
            Integer durationMinMonths,
            Integer durationMaxMonths) {
    }

    public record CacheState(Instant generatedAt, long catalogRevision, int itemCount) {
    }

    public record CachedRecommendation(
            UUID jobId,
            java.math.BigDecimal score,
            String explanation,
            List<RecommendationScoreComponent> scoreBreakdown) {
    }

    public record CachePage(
            List<CachedRecommendation> entries,
            long totalElements,
            Instant generatedAt) {
    }
}
