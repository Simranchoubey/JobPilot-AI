package com.jobpilot.jobs.repository;

import com.jobpilot.jobs.dto.JobDetailsResponse;
import com.jobpilot.jobs.dto.JobFilterOptionsResponse;
import com.jobpilot.jobs.dto.JobPageResponse;
import com.jobpilot.jobs.dto.JobSearchCriteria;
import com.jobpilot.jobs.dto.JobSourceResponse;
import com.jobpilot.jobs.dto.JobSkillRequirementResponse;
import com.jobpilot.jobs.dto.JobSummaryResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JobDiscoveryRepository {

    private static final String SUMMARY_SELECT = """
            SELECT j.id, j.title, j.company_name, j.location_text, j.work_mode, j.employment_type,
                   j.experience_level, j.min_experience_years, j.max_experience_years, j.salary_min,
                   j.salary_max, j.salary_currency, j.salary_period, j.description_text, j.status,
                   j.posted_at, j.first_seen_at, j.last_seen_at,
                   COALESCE((
                       SELECT s.name
                       FROM source_job_links l
                       JOIN job_sources s ON s.id = l.job_source_id
                       WHERE l.job_id = j.id
                       ORDER BY l.is_primary DESC, l.last_seen_at DESC
                       LIMIT 1
                   ), '') AS source_name,
                   COALESCE((
                       SELECT l.apply_url
                       FROM source_job_links l
                       WHERE l.job_id = j.id
                       ORDER BY l.is_primary DESC, l.last_seen_at DESC
                       LIMIT 1
                   ), j.canonical_apply_url) AS application_url,
                   (SELECT COUNT(*) FROM source_job_links l WHERE l.job_id = j.id) AS source_count,
                   EXISTS (
                       SELECT 1 FROM saved_jobs sj
                       WHERE sj.job_id = j.id AND sj.user_id = :userId
                   ) AS saved,
                   COALESCE((
                       SELECT STRING_AGG(s.name, E'\\n' ORDER BY LOWER(s.name))
                       FROM job_skills js
                       JOIN skills s ON s.id = js.skill_id
                       WHERE js.job_id = j.id
                   ), '') AS skills
            FROM jobs j
            """;

    private static final String DETAIL_SELECT = """
            SELECT j.id, j.title, j.company_name, j.location_text, j.work_mode, j.employment_type,
                   j.experience_level, j.min_experience_years, j.max_experience_years, j.salary_min,
                   j.salary_max, j.salary_currency, j.salary_period, j.description_text, j.status,
                   j.posted_at, j.first_seen_at, j.last_seen_at,
                   EXISTS (
                       SELECT 1 FROM saved_jobs sj
                       WHERE sj.job_id = j.id AND sj.user_id = :userId
                   ) AS saved,
                   COALESCE((
                       SELECT STRING_AGG(s.name, E'\\n' ORDER BY LOWER(s.name))
                       FROM job_skills js
                       JOIN skills s ON s.id = js.skill_id
                       WHERE js.job_id = j.id
                   ), '') AS skills
            FROM jobs j
            WHERE j.id = :jobId
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JobDiscoveryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public JobPageResponse search(JobSearchCriteria criteria, UUID userId, boolean savedOnly) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("userId", userId);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1 ");

        appendStatus(criteria.status(), where, parameters);
        appendLike(criteria.keyword(), "keywordPattern",
                " AND (j.search_vector @@ plainto_tsquery('english', :keyword) "
                        + "OR LOWER(j.title) LIKE :keywordPattern ESCAPE '!' "
                        + "OR LOWER(j.company_name) LIKE :keywordPattern ESCAPE '!' "
                        + "OR LOWER(COALESCE(j.location_text, '')) LIKE :keywordPattern ESCAPE '!') ",
                "keyword", where, parameters);
        appendLike(criteria.title(), "titlePattern", " AND LOWER(j.title) LIKE :titlePattern ESCAPE '!' ",
                "title", where, parameters);
        appendLike(criteria.company(), "companyPattern",
                " AND LOWER(j.company_name) LIKE :companyPattern ESCAPE '!' ",
                "company", where, parameters);
        appendLike(criteria.location(), "locationPattern",
                " AND LOWER(COALESCE(j.location_text, '')) LIKE :locationPattern ESCAPE '!' ",
                "location", where, parameters);
        appendEquality(criteria.employmentType(), "j.employment_type", "employmentType", where, parameters);
        appendEquality(criteria.workMode(), "j.work_mode", "workMode", where, parameters);
        appendEquality(criteria.experienceLevel(), "j.experience_level", "experienceLevel", where, parameters);

        if (criteria.skills() != null && !criteria.skills().isEmpty()) {
            where.append("""
                     AND j.id IN (
                         SELECT js.job_id
                         FROM job_skills js
                         JOIN skills s ON s.id = js.skill_id
                         WHERE LOWER(s.name) IN (:skills)
                         GROUP BY js.job_id
                         HAVING COUNT(DISTINCT LOWER(s.name)) >= :skillCount
                     )
                    """);
            parameters.addValue("skills", criteria.skills().stream().map(String::toLowerCase).toList());
            parameters.addValue("skillCount", criteria.skills().size());
        }

        if (criteria.minSalary() != null) {
            where.append(" AND (j.salary_max >= :minSalary OR j.salary_min >= :minSalary) ");
            parameters.addValue("minSalary", criteria.minSalary());
        }
        if (criteria.maxSalary() != null) {
            where.append(" AND COALESCE(j.salary_min, j.salary_max) <= :maxSalary ");
            parameters.addValue("maxSalary", criteria.maxSalary());
        }
        if (criteria.salaryCurrency() != null) {
            where.append(" AND UPPER(TRIM(j.salary_currency)) = :salaryCurrency ");
            parameters.addValue("salaryCurrency", criteria.salaryCurrency().toUpperCase());
        }
        if (criteria.postedAfter() != null) {
            where.append(" AND j.posted_at >= :postedAfter ");
            parameters.addValue("postedAfter", criteria.postedAfter().atStartOfDay().toInstant(ZoneOffset.UTC));
        }
        if (criteria.postedBefore() != null) {
            where.append(" AND j.posted_at < :postedBefore ");
            parameters.addValue("postedBefore", criteria.postedBefore().plusDays(1)
                    .atStartOfDay().toInstant(ZoneOffset.UTC));
        }
        if (criteria.source() != null) {
            where.append("""
                     AND EXISTS (
                         SELECT 1 FROM source_job_links l
                         JOIN job_sources s ON s.id = l.job_source_id
                         WHERE l.job_id = j.id
                           AND (LOWER(s.code) = :source OR LOWER(s.source_type) = :source
                                OR LOWER(s.name) = :source)
                     )
                    """);
            parameters.addValue("source", criteria.source().toLowerCase());
        }
        if (savedOnly) {
            where.append("""
                     AND EXISTS (
                         SELECT 1 FROM saved_jobs sj
                         WHERE sj.job_id = j.id AND sj.user_id = :userId
                     )
                    """);
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM jobs j" + where, parameters, Long.class);
        long offset = (long) criteria.page() * criteria.size();
        parameters.addValue("limit", criteria.size());
        parameters.addValue("offset", offset);
        List<JobSummaryResponse> jobs = jdbc.query(
                SUMMARY_SELECT + where + " ORDER BY " + sortExpression(criteria.sort())
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                this::mapSummary);
        int totalPages = total == null || total == 0 ? 0 : (int) Math.ceil((double) total / criteria.size());
        return new JobPageResponse(jobs, criteria.page(), criteria.size(), total == null ? 0 : total,
                totalPages, criteria.sort());
    }

    public List<JobSummaryResponse> recent(UUID userId, int limit) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("limit", limit);
        return jdbc.query(SUMMARY_SELECT + """
                WHERE j.status = 'ACTIVE'
                ORDER BY COALESCE(j.posted_at, j.created_at) DESC, j.id DESC
                LIMIT :limit
                """, parameters, this::mapSummary);
    }

    public List<JobSummaryResponse> findAllActiveForRecommendations(UUID userId) {
        return jdbc.query(SUMMARY_SELECT + """
                WHERE j.status = 'ACTIVE'
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND j.possible_duplicate_of IS NULL
                ORDER BY COALESCE(j.posted_at, j.first_seen_at, j.created_at) DESC, j.id
                """, new MapSqlParameterSource("userId", userId), this::mapSummary);
    }

    public List<JobSummaryResponse> findSummariesByIds(List<UUID> jobIds, UUID userId) {
        if (jobIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(SUMMARY_SELECT + """
                WHERE j.id IN (:jobIds)
                """, new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("jobIds", jobIds), this::mapSummary);
    }

    public JobDetailsResponse findDetails(UUID jobId, UUID userId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("jobId", jobId)
                .addValue("userId", userId);
        List<DetailRow> rows = jdbc.query(DETAIL_SELECT, parameters, (rs, rowNum) -> mapDetail(rs));
        if (rows.isEmpty()) {
            return null;
        }
        DetailRow detail = rows.get(0);
        List<JobSourceResponse> sources = jdbc.getJdbcTemplate().query("""
                SELECT l.id, s.name AS source_name, s.source_type, l.external_url, l.apply_url,
                       l.source_attribution, l.is_primary
                FROM source_job_links l
                JOIN job_sources s ON s.id = l.job_source_id
                WHERE l.job_id = ?
                ORDER BY l.is_primary DESC, s.name
                """, (rs, rowNum) -> new JobSourceResponse(
                rs.getObject("id", UUID.class),
                rs.getString("source_name"),
                rs.getString("source_type"),
                rs.getString("external_url"),
                rs.getString("apply_url"),
                rs.getString("source_attribution"),
                rs.getBoolean("is_primary")), jobId);
        return new JobDetailsResponse(
                detail.id(), detail.title(), detail.companyName(), detail.location(), detail.workMode(),
                detail.employmentType(), detail.experienceLevel(), detail.minExperienceYears(),
                detail.maxExperienceYears(), detail.salaryMin(), detail.salaryMax(), detail.salaryCurrency(),
                detail.salaryPeriod(), detail.description(), detail.status(), detail.postedAt(),
                detail.firstSeenAt(), detail.lastSeenAt(), detail.saved(), detail.skills(), sources);
    }

    public JobFilterOptionsResponse filterOptions() {
        return new JobFilterOptionsResponse(
                distinctStrings("SELECT DISTINCT employment_type FROM jobs WHERE status = 'ACTIVE' AND employment_type <> 'UNKNOWN' ORDER BY 1"),
                distinctStrings("SELECT DISTINCT work_mode FROM jobs WHERE status = 'ACTIVE' AND work_mode <> 'UNKNOWN' ORDER BY 1"),
                distinctStrings("SELECT DISTINCT experience_level FROM jobs WHERE status = 'ACTIVE' AND experience_level <> 'UNKNOWN' ORDER BY 1"),
                distinctStrings("SELECT DISTINCT TRIM(salary_currency) FROM jobs WHERE status = 'ACTIVE' AND salary_currency IS NOT NULL ORDER BY 1"),
                distinctStrings("SELECT DISTINCT location_text FROM jobs WHERE status = 'ACTIVE' AND location_text IS NOT NULL AND BTRIM(location_text) <> '' ORDER BY 1"),
                distinctStrings("SELECT DISTINCT status FROM jobs WHERE status IN ('ACTIVE', 'EXPIRED', 'CLOSED') ORDER BY 1"),
                distinctStrings("""
                        SELECT DISTINCT s.name FROM skills s
                        JOIN job_skills js ON js.skill_id = s.id
                        JOIN jobs j ON j.id = js.job_id
                        WHERE j.status = 'ACTIVE'
                        ORDER BY 1
                        """),
                jdbc.query("""
                        SELECT DISTINCT s.code, s.name
                        FROM job_sources s
                        JOIN source_job_links l ON l.job_source_id = s.id
                        JOIN jobs j ON j.id = l.job_id
                        WHERE j.status = 'ACTIVE'
                        ORDER BY s.name
                        """, (rs, rowNum) -> new JobFilterOptionsResponse.SourceOption(
                        rs.getString("code"), rs.getString("name"))));
    }

    public boolean exists(UUID jobId) {
        Boolean found = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM jobs WHERE id = :jobId)",
                new MapSqlParameterSource("jobId", jobId), Boolean.class);
        return Boolean.TRUE.equals(found);
    }

    public List<JobSkillRequirementResponse> findSkillRequirements(UUID jobId) {
        return jdbc.getJdbcTemplate().query("""
                SELECT s.name,
                       CASE js.requirement_level
                           WHEN 'REQUIRED' THEN 'required'
                           WHEN 'PREFERRED' THEN 'preferred'
                           ELSE 'nice_to_have'
                       END AS importance
                FROM job_skills js
                JOIN skills s ON s.id = js.skill_id
                WHERE js.job_id = ?
                ORDER BY CASE js.requirement_level
                             WHEN 'REQUIRED' THEN 0
                             WHEN 'PREFERRED' THEN 1
                             ELSE 2
                         END, LOWER(s.name)
                """, (rs, rowNum) -> new JobSkillRequirementResponse(
                rs.getString("name"), rs.getString("importance")), jobId);
    }

    public String findEligibilityRequirements(UUID jobId) {
        return jdbc.getJdbcTemplate().queryForObject("""
                SELECT COALESCE(metadata -> 'eligibilityRequirements', '{}'::jsonb)::text
                FROM jobs
                WHERE id = ?
                """, String.class, jobId);
    }

    public void save(UUID userId, UUID jobId) {
        jdbc.update("""
                INSERT INTO saved_jobs (user_id, job_id)
                VALUES (:userId, :jobId)
                ON CONFLICT (user_id, job_id) DO NOTHING
                """, new MapSqlParameterSource().addValue("userId", userId).addValue("jobId", jobId));
    }

    public void unsave(UUID userId, UUID jobId) {
        jdbc.update("DELETE FROM saved_jobs WHERE user_id = :userId AND job_id = :jobId",
                new MapSqlParameterSource().addValue("userId", userId).addValue("jobId", jobId));
    }

    private List<String> distinctStrings(String sql) {
        return jdbc.query(sql, (rs, rowNum) -> rs.getString(1));
    }

    private void appendStatus(
            String status, StringBuilder where, MapSqlParameterSource parameters) {
        if (!"ALL".equals(status)) {
            where.append(" AND j.status = :status ");
            parameters.addValue("status", status);
        }
    }

    private void appendEquality(
            String value,
            String column,
            String parameter,
            StringBuilder where,
            MapSqlParameterSource parameters) {
        if (value != null) {
            where.append(" AND ").append(column).append(" = :").append(parameter).append(' ');
            parameters.addValue(parameter, value);
        }
    }

    private void appendLike(
            String value,
            String patternParameter,
            String predicate,
            String rawParameter,
            StringBuilder where,
            MapSqlParameterSource parameters) {
        if (value != null) {
            where.append(predicate);
            parameters.addValue(rawParameter, value);
            parameters.addValue(patternParameter, "%" + value.toLowerCase()
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
    }

    private static String sortExpression(String sort) {
        return switch (sort) {
            case "oldest" -> "COALESCE(j.posted_at, j.created_at) ASC, j.id ASC";
            case "salary_asc" -> "j.salary_min ASC NULLS LAST, j.id ASC";
            case "salary_desc" -> "j.salary_max DESC NULLS LAST, j.id DESC";
            case "title_asc" -> "LOWER(j.title) ASC, j.id ASC";
            case "company_asc" -> "LOWER(j.company_name) ASC, j.id ASC";
            default -> "COALESCE(j.posted_at, j.created_at) DESC, j.id DESC";
        };
    }

    private JobSummaryResponse mapSummary(ResultSet rs, int rowNum) throws SQLException {
        return new JobSummaryResponse(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("company_name"),
                rs.getString("location_text"),
                rs.getString("work_mode"),
                rs.getString("employment_type"),
                rs.getString("experience_level"),
                rs.getBigDecimal("min_experience_years"),
                rs.getBigDecimal("max_experience_years"),
                rs.getBigDecimal("salary_min"),
                rs.getBigDecimal("salary_max"),
                trimmed(rs.getString("salary_currency")),
                rs.getString("salary_period"),
                rs.getString("description_text"),
                rs.getString("status"),
                instant(rs, "posted_at"),
                instant(rs, "first_seen_at"),
                instant(rs, "last_seen_at"),
                rs.getString("source_name"),
                rs.getString("application_url"),
                rs.getInt("source_count"),
                rs.getBoolean("saved"),
                parseSkills(rs.getString("skills")));
    }

    private DetailRow mapDetail(ResultSet rs) throws SQLException {
        return new DetailRow(
                rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("company_name"),
                rs.getString("location_text"), rs.getString("work_mode"), rs.getString("employment_type"),
                rs.getString("experience_level"), rs.getBigDecimal("min_experience_years"),
                rs.getBigDecimal("max_experience_years"), rs.getBigDecimal("salary_min"),
                rs.getBigDecimal("salary_max"), trimmed(rs.getString("salary_currency")),
                rs.getString("salary_period"), rs.getString("description_text"), rs.getString("status"),
                instant(rs, "posted_at"), instant(rs, "first_seen_at"), instant(rs, "last_seen_at"),
                rs.getBoolean("saved"), parseSkills(rs.getString("skills")));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column) == null ? null : rs.getTimestamp(column).toInstant();
    }

    private static String trimmed(String value) {
        return value == null ? null : value.trim();
    }

    private static List<String> parseSkills(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> skills = new ArrayList<>();
        for (String skill : value.split("\\n")) {
            if (!skill.isBlank()) {
                skills.add(skill);
            }
        }
        return List.copyOf(skills);
    }

    private record DetailRow(
            UUID id,
            String title,
            String companyName,
            String location,
            String workMode,
            String employmentType,
            String experienceLevel,
            java.math.BigDecimal minExperienceYears,
            java.math.BigDecimal maxExperienceYears,
            java.math.BigDecimal salaryMin,
            java.math.BigDecimal salaryMax,
            String salaryCurrency,
            String salaryPeriod,
            String description,
            String status,
            Instant postedAt,
            Instant firstSeenAt,
            Instant lastSeenAt,
            boolean saved,
            List<String> skills) {
    }
}
