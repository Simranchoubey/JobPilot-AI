package com.jobpilot.applications.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.applications.dto.ApplicationResponse;
import com.jobpilot.applications.dto.UpdateApplicationRequest;
import com.jobpilot.applications.repository.ApplicationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository repository;

    @InjectMocks
    private ApplicationService service;

    @Test
    void recordsConfirmedExternalSubmissionInHistoryAndNotification() {
        UUID userId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        ApplicationResponse saved = application(applicationId, ApplicationStatus.SAVED);
        ApplicationResponse applied = application(applicationId, ApplicationStatus.APPLIED);
        when(repository.findById(userId, applicationId)).thenReturn(saved);
        when(repository.findDetail(userId, applicationId)).thenReturn(applied);

        service.update(userId, applicationId, new UpdateApplicationRequest(
                ApplicationStatus.APPLIED, true, null, null, null, null,
                null, null, null, null, null, null));

        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("STATUS_CHANGED"),
                eq(ApplicationStatus.SAVED), eq(ApplicationStatus.APPLIED),
                argThat(details -> Boolean.TRUE.equals(details.get("submissionConfirmed"))));
        verify(repository).insertNotification(
                eq(userId), eq(applicationId), eq("Application stage updated"),
                argThat(body -> body.contains("confirmed submission on the employer's site")),
                anyMap());
    }

    @Test
    void recordsMilestoneDatesAndCandidateNotes() {
        UUID userId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        ApplicationResponse saved = application(applicationId, ApplicationStatus.SAVED);
        when(repository.findById(userId, applicationId)).thenReturn(saved);
        when(repository.findDetail(userId, applicationId)).thenReturn(saved);
        Instant followUpAt = Instant.parse("2027-01-03T10:00:00Z");
        Instant interviewAt = Instant.parse("2027-01-05T14:00:00Z");
        LocalDate assessmentDeadline = LocalDate.parse("2027-01-04");

        service.update(userId, applicationId, new UpdateApplicationRequest(
                null, null, null, followUpAt, false, assessmentDeadline, false,
                interviewAt, false, "Hiring manager emailed.", null, false));

        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("FOLLOW_UP_SET"),
                isNull(), eq(ApplicationStatus.SAVED),
                argThat(details -> details.get("followUpAt").equals(followUpAt.toString())));
        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("ASSESSMENT_DEADLINE_SET"),
                isNull(), eq(ApplicationStatus.SAVED),
                argThat(details -> details.get("assessmentDeadline").equals(assessmentDeadline.toString())));
        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("INTERVIEW_SCHEDULED"),
                isNull(), eq(ApplicationStatus.SAVED),
                argThat(details -> details.get("interviewAt").equals(interviewAt.toString())));
        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("NOTE_ADDED"),
                isNull(), eq(ApplicationStatus.SAVED),
                argThat(details -> details.get("notes").equals("Hiring manager emailed.")));
        verify(repository, org.mockito.Mockito.times(3)).insertNotification(
                eq(userId), eq(applicationId), any(String.class), any(String.class), anyMap());
    }

    @Test
    void recordsOfferOutcomeAndCandidateNotes() {
        UUID userId = UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        ApplicationResponse applied = application(applicationId, ApplicationStatus.APPLIED);
        ApplicationResponse offer = application(applicationId, ApplicationStatus.OFFER);
        when(repository.findById(userId, applicationId)).thenReturn(applied);
        when(repository.findDetail(userId, applicationId)).thenReturn(offer);

        service.update(userId, applicationId, new UpdateApplicationRequest(
                ApplicationStatus.OFFER, null, null, null, null, null,
                null, null, null, null, "Verbal offer pending paperwork.", false));

        verify(repository).insertEvent(
                eq(applicationId), eq(userId), eq("OUTCOME_RECORDED"),
                eq(ApplicationStatus.APPLIED), eq(ApplicationStatus.OFFER),
                argThat(details -> details.get("outcomeNotes")
                        .equals("Verbal offer pending paperwork.")));
        verify(repository).insertNotification(
                eq(userId), eq(applicationId), eq("Offer outcome recorded"),
                argThat(body -> body.contains("OFFER")),
                anyMap());
    }

    private static ApplicationResponse application(UUID id, ApplicationStatus status) {
        Instant now = Instant.parse("2027-01-01T10:00:00Z");
        return new ApplicationResponse(
                id, UUID.randomUUID(), "Backend Engineer", "Acme Systems",
                "https://careers.acme.example/apply", status, null, null, null, null,
                null, null, null, now, now, List.of());
    }
}
