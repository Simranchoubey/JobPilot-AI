package com.jobpilot.admin.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AdminDashboardRepository {

    private final JdbcTemplate jdbc;

    public AdminDashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardCounts dashboardCounts() {
        return jdbc.queryForObject("""
                SELECT
                    (SELECT COUNT(*) FROM users WHERE account_status <> 'DELETED') AS registered_users,
                    (SELECT COUNT(*) FROM users WHERE account_status = 'ACTIVE') AS active_users,
                    (SELECT COUNT(*) FROM jobs WHERE status = 'ACTIVE') AS active_jobs,
                    (SELECT COUNT(*) FROM jobs
                     WHERE created_at >= NOW() - INTERVAL '24 hours') AS new_jobs_24_hours,
                    (SELECT COALESCE(SUM(duplicate_count), 0) FROM ingestion_logs) AS duplicate_records,
                    (SELECT COUNT(*) FROM jobs WHERE status = 'EXPIRED') AS expired_jobs,
                    (SELECT COUNT(*) FROM ingestion_logs
                     WHERE started_at >= NOW() - INTERVAL '30 days'
                       AND status IN ('FAILED', 'PARTIAL')) AS failed_ingestion_runs_30_days,
                    (SELECT COUNT(*) FROM job_risk_assessments
                     WHERE risk_level IN ('HIGH', 'NEEDS_REVIEW')) AS suspicious_reports,
                    (SELECT COUNT(*) FROM job_risk_assessments
                     WHERE review_status = 'UNREVIEWED') AS pending_risk_reviews,
                    (SELECT COUNT(*) FROM api_error_logs
                     WHERE occurred_at >= NOW() - INTERVAL '24 hours') AS api_errors_24_hours,
                    (SELECT COUNT(*) FROM jobs WHERE status = 'NEEDS_REVIEW') AS jobs_marked_for_review,
                    (SELECT COUNT(*) FROM applications) AS tracked_applications,
                    (SELECT COUNT(*) FROM saved_jobs) AS saved_jobs,
                    (SELECT COUNT(*) FROM resumes) AS resumes,
                    (SELECT COUNT(*) FROM users
                     WHERE account_status <> 'DELETED'
                       AND created_at >= NOW() - INTERVAL '30 days') AS new_users_30_days
                """, (rs, rowNum) -> new DashboardCounts(
                rs.getLong("registered_users"),
                rs.getLong("active_users"),
                rs.getLong("active_jobs"),
                rs.getLong("new_jobs_24_hours"),
                rs.getLong("duplicate_records"),
                rs.getLong("expired_jobs"),
                rs.getLong("failed_ingestion_runs_30_days"),
                rs.getLong("suspicious_reports"),
                rs.getLong("pending_risk_reviews"),
                rs.getLong("api_errors_24_hours"),
                rs.getLong("jobs_marked_for_review"),
                rs.getLong("tracked_applications"),
                rs.getLong("saved_jobs"),
                rs.getLong("resumes"),
                rs.getLong("new_users_30_days")));
    }

    public List<SourceRow> findSources() {
        return jdbc.query("""
                SELECT s.id, s.code, s.name, s.source_type, s.board_identifier, s.is_enabled,
                       s.last_synced_at,
                       COUNT(DISTINCT l.job_id) AS source_job_count,
                       COUNT(DISTINCT l.job_id) FILTER (WHERE j.status = 'ACTIVE') AS active_job_count,
                       COUNT(DISTINCT j.id) FILTER (
                           WHERE j.created_at >= NOW() - INTERVAL '24 hours'
                       ) AS new_job_count_24_hours,
                       latest.started_at AS latest_run_at,
                       latest.status AS latest_run_status,
                       latest.error_summary AS latest_error_summary
                FROM job_sources s
                LEFT JOIN source_job_links l ON l.job_source_id = s.id
                LEFT JOIN jobs j ON j.id = l.job_id
                LEFT JOIN LATERAL (
                    SELECT started_at, status, error_summary
                    FROM ingestion_logs
                    WHERE job_source_id = s.id
                    ORDER BY started_at DESC, id DESC
                    LIMIT 1
                ) latest ON TRUE
                GROUP BY s.id, latest.started_at, latest.status, latest.error_summary
                ORDER BY s.name, s.id
                """, (rs, rowNum) -> new SourceRow(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("source_type"),
                rs.getString("board_identifier"),
                rs.getBoolean("is_enabled"),
                instant(rs, "last_synced_at"),
                rs.getLong("source_job_count"),
                rs.getLong("active_job_count"),
                rs.getLong("new_job_count_24_hours"),
                instant(rs, "latest_run_at"),
                rs.getString("latest_run_status"),
                rs.getString("latest_error_summary")));
    }

    public List<DailyIngestionRow> findDailyIngestion() {
        return jdbc.query("""
                SELECT (started_at AT TIME ZONE 'UTC')::date AS activity_day,
                       SUM(fetched_count) AS fetched,
                       SUM(created_count) AS created,
                       SUM(duplicate_count) AS duplicates,
                       SUM(error_count) AS errors
                FROM ingestion_logs
                WHERE (started_at AT TIME ZONE 'UTC')::date >=
                      (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date - 13
                GROUP BY (started_at AT TIME ZONE 'UTC')::date
                ORDER BY activity_day
                """, (rs, rowNum) -> new DailyIngestionRow(
                rs.getObject("activity_day", LocalDate.class),
                rs.getLong("fetched"),
                rs.getLong("created"),
                rs.getLong("duplicates"),
                rs.getLong("errors")));
    }

    public List<IngestionLogRow> findIngestionLogs(int limit) {
        return jdbc.query("""
                SELECT l.id, s.name AS source_name, s.source_type, s.board_identifier,
                       l.trigger_type, l.status, l.fetched_count, l.created_count,
                       l.updated_count, l.duplicate_count, l.review_required_count,
                       l.error_count, l.error_summary, l.started_at, l.finished_at
                FROM ingestion_logs l
                JOIN job_sources s ON s.id = l.job_source_id
                ORDER BY l.started_at DESC, l.id DESC
                LIMIT ?
                """, (rs, rowNum) -> new IngestionLogRow(
                rs.getObject("id", UUID.class),
                rs.getString("source_name"),
                rs.getString("source_type"),
                rs.getString("board_identifier"),
                rs.getString("trigger_type"),
                rs.getString("status"),
                rs.getLong("fetched_count"),
                rs.getLong("created_count"),
                rs.getLong("updated_count"),
                rs.getLong("duplicate_count"),
                rs.getLong("review_required_count"),
                rs.getLong("error_count"),
                rs.getString("error_summary"),
                instant(rs, "started_at"),
                instant(rs, "finished_at")), limit);
    }

    public List<ApiErrorRow> findApiErrors(int limit) {
        return jdbc.query("""
                SELECT e.id, e.request_method, e.request_path, e.status_code,
                       e.occurred_at, u.email
                FROM api_error_logs e
                LEFT JOIN users u ON u.id = e.user_id
                ORDER BY e.occurred_at DESC, e.id DESC
                LIMIT ?
                """, (rs, rowNum) -> new ApiErrorRow(
                rs.getObject("id", UUID.class),
                rs.getString("request_method"),
                rs.getString("request_path"),
                rs.getInt("status_code"),
                instant(rs, "occurred_at"),
                rs.getString("email")), limit);
    }

    public List<AuditRow> findRecentAdminActions(int limit) {
        return jdbc.query("""
                SELECT id, actor_email, action_type, entity_type, entity_id, occurred_at
                FROM admin_audit_logs
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """, (rs, rowNum) -> new AuditRow(
                rs.getObject("id", UUID.class),
                rs.getString("actor_email"),
                rs.getString("action_type"),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                instant(rs, "occurred_at")), limit);
    }

    public SourceRow findSource(UUID sourceId) {
        List<SourceRow> sources = jdbc.query("""
                SELECT s.id, s.code, s.name, s.source_type, s.board_identifier, s.is_enabled,
                       s.last_synced_at, 0 AS source_job_count, 0 AS active_job_count,
                       0 AS new_job_count_24_hours, NULL::timestamptz AS latest_run_at,
                       NULL::varchar AS latest_run_status, NULL::text AS latest_error_summary
                FROM job_sources s
                WHERE s.id = ?
                """, (rs, rowNum) -> new SourceRow(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name"),
                rs.getString("source_type"), rs.getString("board_identifier"),
                rs.getBoolean("is_enabled"), instant(rs, "last_synced_at"),
                rs.getLong("source_job_count"), rs.getLong("active_job_count"),
                rs.getLong("new_job_count_24_hours"), instant(rs, "latest_run_at"),
                rs.getString("latest_run_status"), rs.getString("latest_error_summary")), sourceId);
        return sources.isEmpty() ? null : sources.getFirst();
    }

    public int updateSourceEnabled(UUID sourceId, boolean enabled) {
        return jdbc.update(
                "UPDATE job_sources SET is_enabled = ? WHERE id = ?",
                enabled, sourceId);
    }

    public UUID createSource(
            String code,
            String name,
            String sourceType,
            String boardIdentifier,
            String baseUrl,
            String country,
            boolean enabled,
            Integer syncIntervalMinutes) {
        return jdbc.queryForObject("""
                INSERT INTO job_sources (
                    code, name, source_type, board_identifier, base_url, country,
                    is_enabled, sync_interval_minutes
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class,
                code, name, sourceType, boardIdentifier, baseUrl, country,
                enabled, syncIntervalMinutes);
    }

    public int updateSourceDetails(
            UUID sourceId,
            String name,
            String sourceType,
            String boardIdentifier,
            String baseUrl,
            String country,
            boolean enabled,
            Integer syncIntervalMinutes) {
        return jdbc.update("""
                UPDATE job_sources
                SET name = ?,
                    source_type = ?,
                    board_identifier = ?,
                    base_url = ?,
                    country = ?,
                    is_enabled = ?,
                    sync_interval_minutes = ?
                WHERE id = ?
                """, name, sourceType, boardIdentifier, baseUrl, country, enabled, syncIntervalMinutes, sourceId);
    }

    public int deleteSource(UUID sourceId) {
        return jdbc.update("DELETE FROM job_sources WHERE id = ?", sourceId);
    }

    public JobRow findJob(UUID jobId) {
        List<JobRow> jobs = jdbc.query("""
                SELECT id, title, company_name, status
                FROM jobs
                WHERE id = ?
                """, (rs, rowNum) -> new JobRow(
                rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getString("company_name"), rs.getString("status")), jobId);
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    public int markJobForReview(UUID jobId) {
        return jdbc.update("""
                UPDATE jobs
                SET status = 'NEEDS_REVIEW'
                WHERE id = ? AND status IN ('ACTIVE', 'CLOSED', 'FLAGGED')
                """, jobId);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record DashboardCounts(
            long registeredUsers,
            long activeUsers,
            long activeJobs,
            long newJobs24Hours,
            long duplicateRecords,
            long expiredJobs,
            long failedIngestionRuns30Days,
            long suspiciousReports,
            long pendingRiskReviews,
            long apiErrors24Hours,
            long jobsMarkedForReview,
            long trackedApplications,
            long savedJobs,
            long resumes,
            long newUsers30Days) {
    }

    public record SourceRow(
            UUID id,
            String code,
            String name,
            String sourceType,
            String boardIdentifier,
            boolean enabled,
            Instant lastSyncedAt,
            long jobCount,
            long activeJobCount,
            long newJobs24Hours,
            Instant latestRunAt,
            String latestRunStatus,
            String latestErrorSummary) {
    }

    public record DailyIngestionRow(
            LocalDate day,
            long fetched,
            long created,
            long duplicates,
            long errors) {
    }

    public record IngestionLogRow(
            UUID id,
            String sourceName,
            String sourceType,
            String boardIdentifier,
            String triggerType,
            String status,
            long fetched,
            long created,
            long updated,
            long duplicates,
            long reviewRequired,
            long errors,
            String errorSummary,
            Instant startedAt,
            Instant finishedAt) {
    }

    public record ApiErrorRow(
            UUID id,
            String method,
            String path,
            int statusCode,
            Instant occurredAt,
            String userEmail) {
    }

    public record AuditRow(
            UUID id,
            String actorEmail,
            String actionType,
            String entityType,
            UUID entityId,
            Instant occurredAt) {
    }

    public record JobRow(UUID id, String title, String companyName, String status) {
    }
}
