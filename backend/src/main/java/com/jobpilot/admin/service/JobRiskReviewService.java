package com.jobpilot.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.NotFoundException;
import com.jobpilot.insights.service.JobPilotAiClient;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobRiskReviewService {

    private static final Set<String> REVIEW_STATUSES =
            Set.of("UNREVIEWED", "CONFIRMED_SAFE", "CONFIRMED_SUSPICIOUS", "DISMISSED");

    private final JdbcTemplate jdbc;
    private final JobPilotAiClient aiClient;
    private final ObjectMapper objectMapper;
    private final AdminAuditLogService auditLogService;

    public JobRiskReviewService(
            JdbcTemplate jdbc,
            JobPilotAiClient aiClient,
            ObjectMapper objectMapper,
            AdminAuditLogService auditLogService) {
        this.jdbc = jdbc;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<JobRiskAssessmentResponse> findAssessments(String requestedStatus) {
        String status = requestedStatus.strip().toUpperCase(Locale.ROOT);
        if (!REVIEW_STATUSES.contains(status)) {
            throw new BadRequestException("Unsupported job risk review status.");
        }
        return jdbc.query("""
                SELECT r.id AS assessment_id, r.job_id, j.title, j.company_name, j.canonical_apply_url,
                       r.risk_score, r.risk_level, r.signals::text, r.evidence::text,
                       r.recommended_action, r.verification_status, r.review_status, r.notes,
                       r.assessed_at
                FROM job_risk_assessments r
                JOIN jobs j ON j.id = r.job_id
                WHERE r.review_status = ?
                ORDER BY CASE r.risk_level WHEN 'HIGH' THEN 0 WHEN 'NEEDS_REVIEW' THEN 1
                          WHEN 'MEDIUM' THEN 2 ELSE 3 END, r.assessed_at ASC
                LIMIT 200
                """, this::mapAssessment, status);
    }

    @Transactional(readOnly = true)
    public List<UnassessedJobResponse> findUnassessedJobs() {
        return jdbc.query("""
                SELECT j.id, j.title, j.company_name, j.canonical_apply_url, j.created_at
                FROM jobs j
                LEFT JOIN job_risk_assessments r ON r.job_id = j.id
                WHERE r.id IS NULL AND j.status = 'ACTIVE'
                ORDER BY j.created_at DESC
                LIMIT 100
                """, (rs, rowNum) -> new UnassessedJobResponse(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("company_name"),
                rs.getString("canonical_apply_url"),
                rs.getTimestamp("created_at").toInstant()));
    }

    @Transactional
    public JobRiskAssessmentResponse assess(UUID jobId, UUID adminId, String adminEmail) {
        JobForAssessment job = jdbc.query("""
                SELECT j.id, j.title, j.company_name, j.description_text, j.canonical_apply_url,
                       j.normalized_company_name, j.metadata::text
                FROM jobs j
                WHERE j.id = ?
                """, rs -> rs.next() ? mapJob(rs) : null, jobId);
        if (job == null) {
            throw new NotFoundException("Job listing not found.");
        }

        JsonNode metadata = parseJson(job.metadata());
        String companyDomain = metadataText(metadata, "companyDomain", "company_domain", "companyWebsite");
        int repeatedReports = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM jobs prior_job
                JOIN job_risk_assessments prior_risk ON prior_risk.job_id = prior_job.id
                WHERE prior_job.id <> ?
                  AND prior_job.normalized_company_name = ?
                  AND prior_risk.review_status = 'CONFIRMED_SUSPICIOUS'
                """, Integer.class, job.id(), job.normalizedCompanyName());

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", job.title());
        request.put("company_name", job.companyName());
        request.put("description", job.description());
        request.put("application_url", job.applicationUrl());
        request.put("company_domain", companyDomain);
        request.put("company_domain_verified", null);
        request.put("repeated_suspicious_reports", repeatedReports);
        JsonNode result = aiClient.post("/suspicious-jobs/assess", request);

        String signals = json(result.path("signals"));
        String evidence = json(result.path("evidence"));
        boolean aiAssisted = false;
        for (JsonNode signal : result.path("signals")) {
            if ("AI_ASSISTED".equals(signal.path("source").asText())) {
                aiAssisted = true;
                break;
            }
        }
        String source = aiAssisted ? "HYBRID" : "RULE_ENGINE";
        jdbc.update("""
                INSERT INTO job_risk_assessments (
                    job_id, risk_level, risk_score, assessment_source, signals, evidence,
                    recommended_action, verification_status, review_status,
                    reviewed_by_user_id, reviewed_at, notes, assessed_at
                ) VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?, 'UNREVIEWED', NULL, NULL, NULL, ?)
                ON CONFLICT (job_id) DO UPDATE SET
                    risk_level = EXCLUDED.risk_level,
                    risk_score = EXCLUDED.risk_score,
                    assessment_source = EXCLUDED.assessment_source,
                    signals = EXCLUDED.signals,
                    evidence = EXCLUDED.evidence,
                    recommended_action = EXCLUDED.recommended_action,
                    verification_status = EXCLUDED.verification_status,
                    review_status = 'UNREVIEWED',
                    reviewed_by_user_id = NULL,
                    reviewed_at = NULL,
                    notes = NULL,
                    assessed_at = EXCLUDED.assessed_at
                """, job.id(), result.path("risk_level").asText(),
                result.path("risk_score").decimalValue(), source, signals, evidence,
                result.path("recommended_action").asText(),
                result.path("verification_status").asText(),
                java.sql.Timestamp.from(Instant.parse(result.path("assessment_timestamp").asText())));
        auditLogService.record(
                adminId, adminEmail, "JOB_RISK_ASSESSED", "JOB", job.id(),
                Map.of("riskLevel", result.path("risk_level").asText()));
        return findAssessmentByJob(job.id());
    }

    @Transactional
    public JobRiskAssessmentResponse review(
            UUID assessmentId,
            UUID reviewerId,
            String reviewerEmail,
            String requestedStatus,
            String notes) {
        String reviewStatus = requestedStatus.strip().toUpperCase(Locale.ROOT);
        if (!REVIEW_STATUSES.contains(reviewStatus) || "UNREVIEWED".equals(reviewStatus)) {
            throw new BadRequestException(
                    "Review status must be CONFIRMED_SAFE, CONFIRMED_SUSPICIOUS, or DISMISSED.");
        }
        int changed = jdbc.update("""
                UPDATE job_risk_assessments
                SET review_status = ?, reviewed_by_user_id = ?, reviewed_at = NOW(), notes = ?
                WHERE id = ?
                """, reviewStatus, reviewerId, notes, assessmentId);
        if (changed == 0) {
            throw new NotFoundException("Job risk assessment not found.");
        }
        UUID jobId = jdbc.queryForObject(
                "SELECT job_id FROM job_risk_assessments WHERE id = ?", UUID.class, assessmentId);
        Map<String, Object> auditDetails = new LinkedHashMap<>();
        auditDetails.put("reviewStatus", reviewStatus);
        if (notes != null && !notes.isBlank()) {
            auditDetails.put("notes", notes);
        }
        auditLogService.record(
                reviewerId, reviewerEmail, "JOB_RISK_REVIEWED", "JOB", jobId, auditDetails);
        return findAssessmentByJob(jobId);
    }

    private JobRiskAssessmentResponse findAssessmentByJob(UUID jobId) {
        return jdbc.query("""
                SELECT r.id AS assessment_id, r.job_id, j.title, j.company_name, j.canonical_apply_url,
                       r.risk_score, r.risk_level, r.signals::text, r.evidence::text,
                       r.recommended_action, r.verification_status, r.review_status, r.notes,
                       r.assessed_at
                FROM job_risk_assessments r
                JOIN jobs j ON j.id = r.job_id
                WHERE r.job_id = ?
                """, rs -> rs.next() ? mapAssessment(rs, 0) : null, jobId);
    }

    private JobRiskAssessmentResponse mapAssessment(ResultSet rs, int rowNum) throws SQLException {
        return new JobRiskAssessmentResponse(
                rs.getObject("assessment_id", UUID.class),
                rs.getObject("job_id", UUID.class),
                rs.getString("title"),
                rs.getString("company_name"),
                rs.getString("canonical_apply_url"),
                rs.getBigDecimal("risk_score"),
                rs.getString("risk_level"),
                parseJson(rs.getString("signals")),
                parseJson(rs.getString("evidence")),
                rs.getString("recommended_action"),
                rs.getString("verification_status"),
                rs.getString("review_status"),
                rs.getString("notes"),
                rs.getTimestamp("assessed_at").toInstant());
    }

    private JobForAssessment mapJob(ResultSet rs) throws SQLException {
        return new JobForAssessment(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("company_name"),
                rs.getString("description_text"),
                rs.getString("canonical_apply_url"),
                rs.getString("normalized_company_name"),
                rs.getString("metadata"));
    }

    private JsonNode parseJson(String text) {
        try {
            return objectMapper.readTree(text);
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Stored job risk assessment JSON is invalid.", exception);
        }
    }

    private String json(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Could not serialize job risk assessment.", exception);
        }
    }

    private static String metadataText(JsonNode metadata, String... names) {
        for (String name : names) {
            JsonNode value = metadata.get(name);
            if (value != null && value.isTextual() && !value.asText().isBlank()) {
                return value.asText().strip();
            }
        }
        return null;
    }

    public record JobRiskAssessmentResponse(
            UUID assessmentId,
            UUID jobId,
            String title,
            String companyName,
            String applicationUrl,
            java.math.BigDecimal riskScore,
            String riskLevel,
            JsonNode signals,
            JsonNode evidence,
            String recommendedAction,
            String verificationStatus,
            String reviewStatus,
            String notes,
            Instant assessedAt) {
    }

    public record UnassessedJobResponse(
            UUID jobId,
            String title,
            String companyName,
            String applicationUrl,
            Instant createdAt) {
    }

    private record JobForAssessment(
            UUID id,
            String title,
            String companyName,
            String description,
            String applicationUrl,
            String normalizedCompanyName,
            String metadata) {
    }
}
