package com.jobpilot.jobs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.jobs.dto.JobLinkSubmissionResponse;
import com.jobpilot.jobs.dto.SubmitJobLinkRequest;
import com.jobpilot.jobs.repository.JobLinkSubmissionRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobLinkSubmissionServiceTest {

    @Mock
    private JobLinkSubmissionRepository repository;

    private JobLinkSubmissionService service;

    @org.junit.jupiter.api.BeforeEach
    void createService() {
        service = new JobLinkSubmissionService(new JobLinkUrlValidator(), repository);
    }

    @Test
    void persistsLinkAndRequestsManualDetailsWhenNoneWereProvided() {
        UUID userId = UUID.randomUUID();
        JobLinkSubmissionResponse saved = new JobLinkSubmissionResponse(
                UUID.randomUUID(), "AWAITING_USER_DETAILS", "LinkedIn",
                "https://linkedin.com/jobs/view/1", "Add details", null, Instant.now());
        when(repository.create(org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.eq("LinkedIn"),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.contains("unavailable")))
                .thenReturn(saved);

        JobLinkSubmissionResponse response = service.submit(userId,
                new SubmitJobLinkRequest("https://linkedin.com/jobs/view/1", null, null, null, null));

        assertThat(response.status()).isEqualTo("AWAITING_USER_DETAILS");
        verify(repository).create(org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.eq("LinkedIn"),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.contains("unavailable"));
    }

    @Test
    void rejectsUnsupportedHostsBeforePersistence() {
        assertThatThrownBy(() -> service.submit(UUID.randomUUID(),
                new SubmitJobLinkRequest("https://attacker.example/redirect", null, null, null, null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void createsSubmissionWhenUserSuppliesCanonicalJobDetails() {
        UUID userId = UUID.randomUUID();
        JobLinkSubmissionResponse saved = new JobLinkSubmissionResponse(
                UUID.randomUUID(), "SUBMITTED", "Foundit",
                "https://foundit.in/job/123", "Job details saved.", UUID.randomUUID(), Instant.now());
        when(repository.create(org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.eq("Foundit"),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.contains("submitted")))
                .thenReturn(saved);

        JobLinkSubmissionResponse response = service.submit(userId, new SubmitJobLinkRequest(
                "https://foundit.in/job/123", "Engineer", "Example Co", "Remote", "Build software"));

        assertThat(response.status()).isEqualTo("SUBMITTED");
        assertThat(response.jobId()).isNotNull();
    }
}
