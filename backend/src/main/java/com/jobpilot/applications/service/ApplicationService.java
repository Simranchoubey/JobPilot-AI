package com.jobpilot.applications.service;

import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.applications.dto.ApplicationAnalyticsResponse;
import com.jobpilot.applications.dto.ApplicationEventResponse;
import com.jobpilot.applications.dto.ApplicationResponse;
import com.jobpilot.applications.dto.CreateApplicationRequest;
import com.jobpilot.applications.dto.UpdateApplicationRequest;
import com.jobpilot.applications.repository.ApplicationRepository;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.ConflictException;
import com.jobpilot.common.error.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {

    private final ApplicationRepository repository;

    public ApplicationService(ApplicationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(UUID userId) {
        return repository.findAll(userId);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse get(UUID userId, UUID applicationId) {
        ApplicationResponse application = repository.findDetail(userId, applicationId);
        if (application == null) {
            throw new NotFoundException("Application record not found.");
        }
        return application;
    }

    @Transactional(readOnly = true)
    public List<ApplicationEventResponse> history(UUID userId, UUID applicationId) {
        if (repository.findById(userId, applicationId) == null) {
            throw new NotFoundException("Application record not found.");
        }
        return repository.findHistory(userId, applicationId);
    }

    @Transactional(readOnly = true)
    public ApplicationAnalyticsResponse analytics(UUID userId) {
        Map<ApplicationStatus, Long> counts = repository.countByStatus(userId);
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long offers = counts.get(ApplicationStatus.OFFER);
        long rejections = counts.get(ApplicationStatus.REJECTED);
        long concluded = offers + rejections;
        BigDecimal offerRate = concluded == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(offers * 100.0 / concluded).setScale(1, RoundingMode.HALF_UP);
        return new ApplicationAnalyticsResponse(
                total,
                counts.get(ApplicationStatus.SAVED) + counts.get(ApplicationStatus.APPLIED)
                        + counts.get(ApplicationStatus.ASSESSMENT) + counts.get(ApplicationStatus.INTERVIEW),
                counts.get(ApplicationStatus.INTERVIEW),
                offers,
                rejections,
                offerRate,
                counts);
    }

    @Transactional
    public ApplicationResponse create(UUID userId, CreateApplicationRequest request) {
        if (!repository.jobExists(request.jobId())) {
            throw new NotFoundException("Job listing not found.");
        }
        ApplicationStatus status = request.status() == null
                ? ApplicationStatus.SAVED : request.status();
        ApplicationSubmissionPolicy.requireConfirmation(null, status, request.submissionConfirmed());

        Instant now = Instant.now();
        Instant appliedAt = status == ApplicationStatus.APPLIED
                ? valueOr(request.appliedAt(), now) : request.appliedAt();
        Instant outcomeAt = hasOutcome(status) ? now : null;
        UUID applicationId;
        try {
            applicationId = repository.create(
                    userId, request.jobId(), status, appliedAt, request.followUpAt(),
                    request.assessmentDeadline(), request.interviewAt(), request.notes(),
                    request.outcomeNotes(), outcomeAt);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("This job is already in your application tracker.");
        }

        Map<String, Object> createdDetails = new LinkedHashMap<>();
        createdDetails.put("status", status.name());
        if (status == ApplicationStatus.APPLIED) {
            createdDetails.put("submissionConfirmed", true);
        }
        repository.insertEvent(
                applicationId, userId, "CREATED", null, status, createdDetails);

        ApplicationResponse application = repository.findById(userId, applicationId);
        repository.insertNotification(
                userId,
                applicationId,
                status == ApplicationStatus.APPLIED ? "Application marked as applied" : "Application tracking started",
                status == ApplicationStatus.APPLIED
                        ? application.jobTitle() + " was marked APPLIED after you confirmed submission on the employer's site."
                        : application.jobTitle() + " was added to your application tracker.",
                Map.of("status", status.name()));
        recordInitialMilestones(userId, application, request, outcomeAt);
        return get(userId, applicationId);
    }

    @Transactional
    public ApplicationResponse update(
            UUID userId,
            UUID applicationId,
            UpdateApplicationRequest request) {
        ApplicationResponse current = repository.findById(userId, applicationId);
        if (current == null) {
            throw new NotFoundException("Application record not found.");
        }
        ApplicationStatus status = request.status() == null ? current.status() : request.status();
        ApplicationSubmissionPolicy.requireConfirmation(
                current.status(), status, request.submissionConfirmed());

        Instant appliedAt = request.appliedAt() == null
                ? current.appliedAt()
                : request.appliedAt();
        if (status == ApplicationStatus.APPLIED && appliedAt == null) {
            appliedAt = Instant.now();
        }
        List<String> changedDetails = new ArrayList<>();
        Instant followUpAt = request.followUpAt() == null
                ? current.followUpAt() : request.followUpAt();
        if (Boolean.TRUE.equals(request.clearFollowUpAt())) {
            followUpAt = null;
            if (current.followUpAt() != null) changedDetails.add("cleared:followUpAt");
        }
        var assessmentDeadline = request.assessmentDeadline() == null
                ? current.assessmentDeadline() : request.assessmentDeadline();
        if (Boolean.TRUE.equals(request.clearAssessmentDeadline())) {
            assessmentDeadline = null;
            if (current.assessmentDeadline() != null) changedDetails.add("cleared:assessmentDeadline");
        }
        Instant interviewAt = request.interviewAt() == null
                ? current.interviewAt() : request.interviewAt();
        if (Boolean.TRUE.equals(request.clearInterviewAt())) {
            interviewAt = null;
            if (current.interviewAt() != null) changedDetails.add("cleared:interviewAt");
        }
        String notes = request.notes() == null ? current.notes() : request.notes();
        String outcomeNotes = request.outcomeNotes() == null
                ? current.outcomeNotes()
                : request.outcomeNotes();
        if (Boolean.TRUE.equals(request.clearOutcomeNotes())) {
            outcomeNotes = null;
            if (current.outcomeNotes() != null) changedDetails.add("cleared:outcomeNotes");
        }
        boolean statusChanged = status != current.status();
        boolean notesChanged = !Objects.equals(notes, current.notes());
        if (!Objects.equals(appliedAt, current.appliedAt())) {
            changedDetails.add("updated:appliedAt");
        }
        if (notesChanged && (notes == null || notes.isBlank())) {
            changedDetails.add("cleared:notes");
        }
        boolean outcomeChanged = !Objects.equals(outcomeNotes, current.outcomeNotes());
        Instant outcomeAt = hasOutcome(status)
                ? (statusChanged || outcomeChanged
                        ? Instant.now()
                        : current.outcomeAt())
                : current.outcomeAt();

        repository.update(
                userId, applicationId, status, appliedAt, followUpAt, assessmentDeadline,
                interviewAt, notes, outcomeNotes, outcomeAt);

        if (statusChanged) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("submissionConfirmed", status == ApplicationStatus.APPLIED);
            if (appliedAt != null && status == ApplicationStatus.APPLIED) {
                details.put("appliedAt", appliedAt.toString());
            }
            repository.insertEvent(
                    applicationId, userId, "STATUS_CHANGED", current.status(), status, details);
            String body = status == ApplicationStatus.APPLIED
                    ? current.jobTitle() + " was marked APPLIED after you confirmed submission on the employer's site."
                    : current.jobTitle() + " moved to " + status.name() + ".";
            String title = hasOutcome(status)
                    ? (status == ApplicationStatus.OFFER ? "Offer outcome recorded" : "Rejection outcome recorded")
                    : "Application stage updated";
            notify(userId, applicationId, title, body, Map.of("status", status.name()));
        }
        if (!Objects.equals(current.interviewAt(), interviewAt) && interviewAt != null) {
            recordDateEvent(
                    applicationId, userId, "INTERVIEW_SCHEDULED", status, "interviewAt", interviewAt.toString());
            notify(userId, applicationId, "Interview date recorded",
                    current.jobTitle() + " has an interview scheduled for " + interviewAt + ".",
                    Map.of("interviewAt", interviewAt.toString()));
        }
        if (!Objects.equals(current.assessmentDeadline(), assessmentDeadline) && assessmentDeadline != null) {
            recordDateEvent(applicationId, userId, "ASSESSMENT_DEADLINE_SET",
                    status, "assessmentDeadline", assessmentDeadline.toString());
            notify(userId, applicationId, "Assessment deadline recorded",
                    current.jobTitle() + " has an assessment deadline on " + assessmentDeadline + ".",
                    Map.of("assessmentDeadline", assessmentDeadline.toString()));
        }
        if (!Objects.equals(current.followUpAt(), followUpAt) && followUpAt != null) {
            recordDateEvent(applicationId, userId, "FOLLOW_UP_SET", status, "followUpAt", followUpAt.toString());
            notify(userId, applicationId, "Follow-up date recorded",
                    current.jobTitle() + " has a follow-up reminder date of " + followUpAt + ".",
                    Map.of("followUpAt", followUpAt.toString()));
        }
        if (notesChanged && notes != null && !notes.isBlank()) {
            recordTextEvent(applicationId, userId, "NOTE_ADDED", status, "notes", notes);
        }
        if (hasOutcome(status) && (statusChanged || outcomeChanged)) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("status", status.name());
            details.put("outcomeNotes", outcomeNotes);
            details.put("outcomeAt", outcomeAt.toString());
            repository.insertEvent(
                    applicationId, userId, "OUTCOME_RECORDED", current.status(), status, details);
            if (!statusChanged) {
                notify(userId, applicationId, status == ApplicationStatus.OFFER
                                ? "Offer outcome recorded" : "Rejection outcome recorded",
                        current.jobTitle() + " outcome recorded as " + status.name() + ".",
                        Map.of("status", status.name()));
            }
        }
        if (!changedDetails.isEmpty()) {
            repository.insertEvent(
                    applicationId, userId, "DETAILS_UPDATED", current.status(), status,
                    Map.of("changes", changedDetails));
        }
        return get(userId, applicationId);
    }

    private void recordInitialMilestones(
            UUID userId,
            ApplicationResponse application,
            CreateApplicationRequest request,
            Instant outcomeAt) {
        if (request.interviewAt() != null) {
            recordDateEvent(application.id(), userId, "INTERVIEW_SCHEDULED",
                    application.status(), "interviewAt", request.interviewAt().toString());
            notify(userId, application.id(), "Interview date recorded",
                    application.jobTitle() + " has an interview scheduled for " + request.interviewAt() + ".",
                    Map.of("interviewAt", request.interviewAt().toString()));
        }
        if (request.assessmentDeadline() != null) {
            recordDateEvent(application.id(), userId, "ASSESSMENT_DEADLINE_SET",
                    application.status(), "assessmentDeadline", request.assessmentDeadline().toString());
            notify(userId, application.id(), "Assessment deadline recorded",
                    application.jobTitle() + " has an assessment deadline on " + request.assessmentDeadline() + ".",
                    Map.of("assessmentDeadline", request.assessmentDeadline().toString()));
        }
        if (request.followUpAt() != null) {
            recordDateEvent(application.id(), userId, "FOLLOW_UP_SET",
                    application.status(), "followUpAt", request.followUpAt().toString());
            notify(userId, application.id(), "Follow-up date recorded",
                    application.jobTitle() + " has a follow-up reminder date of " + request.followUpAt() + ".",
                    Map.of("followUpAt", request.followUpAt().toString()));
        }
        if (request.notes() != null && !request.notes().isBlank()) {
            recordTextEvent(application.id(), userId, "NOTE_ADDED",
                    application.status(), "notes", request.notes());
        }
        if (hasOutcome(application.status())) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("status", application.status().name());
            details.put("outcomeNotes", request.outcomeNotes());
            details.put("outcomeAt", outcomeAt.toString());
            repository.insertEvent(application.id(), userId, "OUTCOME_RECORDED",
                    null, application.status(), details);
            notify(userId, application.id(), application.status() == ApplicationStatus.OFFER
                            ? "Offer outcome recorded" : "Rejection outcome recorded",
                    application.jobTitle() + " outcome recorded as " + application.status().name() + ".",
                    Map.of("status", application.status().name()));
        }
    }

    private void recordDateEvent(
            UUID applicationId,
            UUID userId,
            String eventType,
            ApplicationStatus status,
            String field,
            String value) {
        repository.insertEvent(
                applicationId, userId, eventType, null, status, Map.of(field, value));
    }

    private void recordTextEvent(
            UUID applicationId,
            UUID userId,
            String eventType,
            ApplicationStatus status,
            String field,
            String value) {
        repository.insertEvent(
                applicationId, userId, eventType, null, status, Map.of(field, value));
    }

    private void notify(
            UUID userId,
            UUID applicationId,
            String title,
            String body,
            Map<String, Object> metadata) {
        repository.insertNotification(userId, applicationId, title, body, metadata);
    }

    private static boolean hasOutcome(ApplicationStatus status) {
        return status == ApplicationStatus.OFFER || status == ApplicationStatus.REJECTED;
    }

    private static Instant valueOr(Instant value, Instant fallback) {
        return value == null ? fallback : value;
    }
}
