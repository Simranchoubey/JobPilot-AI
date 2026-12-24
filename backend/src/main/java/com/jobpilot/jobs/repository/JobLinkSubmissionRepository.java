package com.jobpilot.jobs.repository;

import com.jobpilot.ingestion.JobDuplicateDetectionService;
import com.jobpilot.jobs.dto.JobLinkSubmissionResponse;
import com.jobpilot.jobs.dto.SubmitJobDetailsRequest;
import com.jobpilot.jobs.dto.SubmitJobLinkRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JobLinkSubmissionRepository {

    private final JdbcTemplate jdbc;

    public JobLinkSubmissionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public JobLinkSubmissionResponse create(
            UUID userId, String platform, SubmitJobLinkRequest request, String message) {
        UUID sourceId = sourceId(platform);
        UUID submissionId = jdbc.queryForObject("""
                INSERT INTO job_link_submissions (
                    submitted_by_user_id, original_url, platform, title, company_name,
                    location_text, description_text
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class, userId, request.url().strip(), platform,
                clean(request.title()), clean(request.companyName()), clean(request.location()),
                clean(request.description()));
        UUID jobId = completeDetails(request.title(), request.companyName(), request.description())
                ? createCanonicalJob(userId, sourceId, platform, request.url().strip(),
                        request.title().strip(), request.companyName().strip(),
                        clean(request.location()), request.description().strip(), submissionId)
                : null;
        return read(submissionId, userId, message, jobId);
    }

    @Transactional
    public JobLinkSubmissionResponse addDetails(
            UUID submissionId, UUID userId, SubmitJobDetailsRequest request) {
        Submission submission = findSubmission(submissionId, userId);
        if (submission == null) {
            return null;
        }
        UUID sourceId = sourceId(submission.platform());
        jdbc.update("""
                UPDATE job_link_submissions
                SET title = ?, company_name = ?, location_text = ?, description_text = ?
                WHERE id = ? AND submitted_by_user_id = ?
                """, request.title().strip(), request.companyName().strip(), clean(request.location()),
                request.description().strip(), submissionId, userId);
        UUID jobId = createCanonicalJob(userId, sourceId, submission.platform(), submission.originalUrl(),
                request.title().strip(), request.companyName().strip(),
                clean(request.location()), request.description().strip(), submissionId);
        return read(submissionId, userId, "Job details saved.", jobId);
    }

    @Transactional(readOnly = true)
    public JobLinkSubmissionResponse get(UUID submissionId, UUID userId) {
        return read(submissionId, userId, null, null);
    }

    private UUID createCanonicalJob(
            UUID userId,
            UUID sourceId,
            String platform,
            String url,
            String title,
            String company,
            String location,
            String description,
            UUID submissionId) {
        String canonicalUrl = JobDuplicateDetectionService.canonicalizeApplicationUrl(url);
        UUID existingJob = jdbc.query("""
                SELECT job_id FROM source_job_links
                WHERE job_source_id = ? AND canonical_url = ?
                """, rs -> rs.next() ? rs.getObject("job_id", UUID.class) : null, sourceId, canonicalUrl);
        UUID jobId = existingJob;
        if (jobId == null) {
            String normalizedTitle = JobDuplicateDetectionService.normalizeJobTitle(title);
            String normalizedCompany = JobDuplicateDetectionService.normalizeCompanyName(company);
            String normalizedLocation = JobDuplicateDetectionService.normalizeJobTitle(location);
            String fingerprint = sha256(String.join("\u0000",
                    normalizedCompany, normalizedTitle, normalizedLocation, canonicalUrl));
            jobId = jdbc.queryForObject("""
                    INSERT INTO jobs (
                        title, company_name, normalized_title, normalized_company_name,
                        normalized_location, location_text, work_mode, employment_type,
                        experience_level, description_text, canonical_apply_url, primary_source_id,
                        submitted_by_user_id, content_fingerprint, status
                    ) VALUES (?, ?, ?, ?, ?, ?, 'UNKNOWN', 'UNKNOWN', 'UNKNOWN', ?, ?, ?, ?, ?, 'ACTIVE')
                    RETURNING id
                    """, UUID.class, title, company, normalizedTitle, normalizedCompany,
                    normalizedLocation, location == null ? "" : location, description,
                    url, sourceId, userId, fingerprint);
            jdbc.update("""
                    INSERT INTO source_job_links (
                        job_id, job_source_id, external_job_id, external_url, canonical_url,
                        apply_url, source_attribution, is_primary, submitted_by_user_id
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?)
                    """, jobId, sourceId, sha256(canonicalUrl), url, canonicalUrl, url,
                    platform + " user-submitted listing", userId);
        }
        jdbc.update("""
                UPDATE job_link_submissions
                SET job_id = ?, status = 'SUBMITTED'
                WHERE id = ? AND submitted_by_user_id = ?
                """, jobId, submissionId, userId);
        return jobId;
    }

    private UUID sourceId(String platform) {
        String code = "user-link-" + platform.toLowerCase(Locale.ROOT);
        return jdbc.queryForObject("""
                INSERT INTO job_sources (code, name, source_type)
                VALUES (?, ?, 'USER_SUBMITTED')
                ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name
                RETURNING id
                """, UUID.class, code, platform);
    }

    private Submission findSubmission(UUID id, UUID userId) {
        return jdbc.query("""
                SELECT original_url, platform FROM job_link_submissions
                WHERE id = ? AND submitted_by_user_id = ?
                """, rs -> rs.next()
                ? new Submission(rs.getString("original_url"), rs.getString("platform"))
                : null, id, userId);
    }

    private JobLinkSubmissionResponse read(UUID id, UUID userId, String message, UUID fallbackJobId) {
        return jdbc.query("""
                SELECT id, status, platform, original_url, job_id, created_at
                FROM job_link_submissions
                WHERE id = ? AND submitted_by_user_id = ?
                """, rs -> rs.next() ? map(rs, message, fallbackJobId) : null, id, userId);
    }

    private static JobLinkSubmissionResponse map(ResultSet rs, String message, UUID fallbackJobId)
            throws SQLException {
        String status = rs.getString("status");
        String responseMessage = message == null
                ? ("AWAITING_USER_DETAILS".equals(status)
                        ? "Automatic extraction is unavailable. Add the job title, company, and description manually."
                        : "Job details have been submitted.")
                : message;
        UUID jobId = rs.getObject("job_id", UUID.class);
        return new JobLinkSubmissionResponse(
                rs.getObject("id", UUID.class), status, rs.getString("platform"),
                rs.getString("original_url"), responseMessage,
                jobId == null ? fallbackJobId : jobId, rs.getTimestamp("created_at").toInstant());
    }

    private static boolean completeDetails(String title, String company, String description) {
        return present(title) && present(company) && present(description);
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record Submission(String originalUrl, String platform) {
    }
}
