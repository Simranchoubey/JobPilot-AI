package com.jobpilot.applications.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.applications.dto.ApplicationEventResponse;
import com.jobpilot.applications.dto.ApplicationResponse;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

@Repository
public class ApplicationRepository {

    private static final String APPLICATION_SELECT = """
            SELECT a.id, a.job_id, j.title, j.company_name, a.external_apply_url,
                   a.status, a.applied_at, a.follow_up_at, a.assessment_deadline,
                   a.interview_at, a.notes, a.outcome_notes, a.outcome_at,
                   a.created_at, a.updated_at
            FROM applications a
            JOIN jobs j ON j.id = a.job_id
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ApplicationRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public boolean jobExists(UUID jobId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE id = ?", Integer.class, jobId);
        return count != null && count > 0;
    }

    public List<ApplicationResponse> findAll(UUID userId) {
        return jdbc.query(APPLICATION_SELECT + """
                WHERE a.user_id = ?
                ORDER BY a.updated_at DESC, a.id
                """, this::mapApplication, userId);
    }

    public ApplicationResponse findById(UUID userId, UUID applicationId) {
        return jdbc.query(APPLICATION_SELECT + """
                WHERE a.user_id = ? AND a.id = ?
                """, rs -> rs.next() ? mapApplication(rs, 0) : null, userId, applicationId);
    }

    public ApplicationResponse findDetail(UUID userId, UUID applicationId) {
        ApplicationResponse application = findById(userId, applicationId);
        if (application == null) {
            return null;
        }
        return withHistory(application, findHistory(userId, applicationId));
    }

    public List<ApplicationEventResponse> findHistory(UUID userId, UUID applicationId) {
        return jdbc.query("""
                SELECT id, event_type, from_status, to_status, occurred_at, details::text
                FROM application_events
                WHERE user_id = ? AND application_id = ?
                ORDER BY occurred_at DESC, id DESC
                """, (rs, rowNum) -> new ApplicationEventResponse(
                rs.getObject("id", UUID.class),
                rs.getString("event_type"),
                rs.getString("from_status"),
                rs.getString("to_status"),
                instant(rs, "occurred_at"),
                readJson(rs.getString("details"))), userId, applicationId);
    }

    public Map<ApplicationStatus, Long> countByStatus(UUID userId) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L);
        }
        jdbc.query("""
                SELECT status, COUNT(*) AS application_count
                FROM applications
                WHERE user_id = ?
                GROUP BY status
                """, (RowCallbackHandler) rs -> counts.put(
                        ApplicationStatus.valueOf(rs.getString("status")),
                        rs.getLong("application_count")), userId);
        return counts;
    }

    public UUID create(
            UUID userId,
            UUID jobId,
            ApplicationStatus status,
            Instant appliedAt,
            Instant followUpAt,
            LocalDate assessmentDeadline,
            Instant interviewAt,
            String notes,
            String outcomeNotes,
            Instant outcomeAt) {
        return jdbc.queryForObject("""
                INSERT INTO applications (
                    user_id, job_id, source_job_link_id, status, applied_at, follow_up_at,
                    external_apply_url, assessment_deadline, interview_at, notes,
                    outcome_notes, outcome_at
                )
                SELECT ?, j.id,
                       (SELECT l.id FROM source_job_links l
                        WHERE l.job_id = j.id
                        ORDER BY l.is_primary DESC, l.last_seen_at DESC LIMIT 1),
                       ?, ?, ?, j.canonical_apply_url, ?, ?, ?, ?, ?
                FROM jobs j
                WHERE j.id = ?
                RETURNING id
                """, UUID.class, userId, status.name(), timestamp(appliedAt), timestamp(followUpAt),
                date(assessmentDeadline), timestamp(interviewAt), notes, outcomeNotes,
                timestamp(outcomeAt), jobId);
    }

    public void update(
            UUID userId,
            UUID applicationId,
            ApplicationStatus status,
            Instant appliedAt,
            Instant followUpAt,
            LocalDate assessmentDeadline,
            Instant interviewAt,
            String notes,
            String outcomeNotes,
            Instant outcomeAt) {
        jdbc.update("""
                UPDATE applications
                SET status = ?, applied_at = ?, follow_up_at = ?, assessment_deadline = ?,
                    interview_at = ?, notes = ?, outcome_notes = ?, outcome_at = ?
                WHERE user_id = ? AND id = ?
                """, status.name(), timestamp(appliedAt), timestamp(followUpAt), date(assessmentDeadline),
                timestamp(interviewAt), notes, outcomeNotes, timestamp(outcomeAt), userId, applicationId);
    }

    public void insertEvent(
            UUID applicationId,
            UUID userId,
            String eventType,
            ApplicationStatus fromStatus,
            ApplicationStatus toStatus,
            Map<String, Object> details) {
        jdbc.update("""
                INSERT INTO application_events (
                    application_id, user_id, actor_user_id, event_type, from_status, to_status, details
                ) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)
                """, applicationId, userId, userId, eventType,
                fromStatus == null ? null : fromStatus.name(),
                toStatus == null ? null : toStatus.name(),
                writeJson(details));
    }

    public void insertNotification(
            UUID userId,
            UUID applicationId,
            String title,
            String body,
            Map<String, Object> metadata) {
        jdbc.update("""
                INSERT INTO notifications (
                    user_id, type, channel, title, body, related_entity_type,
                    related_entity_id, metadata
                ) VALUES (?, 'APPLICATION_UPDATE', 'IN_APP', ?, ?, 'APPLICATION', ?, ?::jsonb)
                """, userId, title, body, applicationId, writeJson(metadata));
    }

    private ApplicationResponse mapApplication(ResultSet rs, int rowNum) throws SQLException {
        return new ApplicationResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("job_id", UUID.class),
                rs.getString("title"),
                rs.getString("company_name"),
                rs.getString("external_apply_url"),
                ApplicationStatus.valueOf(rs.getString("status")),
                instant(rs, "applied_at"),
                instant(rs, "follow_up_at"),
                localDate(rs, "assessment_deadline"),
                instant(rs, "interview_at"),
                rs.getString("notes"),
                rs.getString("outcome_notes"),
                instant(rs, "outcome_at"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"),
                List.of());
    }

    private static ApplicationResponse withHistory(
            ApplicationResponse application,
            List<ApplicationEventResponse> history) {
        return new ApplicationResponse(
                application.id(), application.jobId(), application.jobTitle(), application.companyName(),
                application.applicationUrl(), application.status(), application.appliedAt(),
                application.followUpAt(), application.assessmentDeadline(), application.interviewAt(),
                application.notes(), application.outcomeNotes(), application.outcomeAt(),
                application.createdAt(), application.updatedAt(), history);
    }

    private JsonNode readJson(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored application event details are invalid JSON.", exception);
        }
    }

    private String writeJson(Map<String, Object> details) {
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Application event details could not be serialized.", exception);
        }
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }
}
