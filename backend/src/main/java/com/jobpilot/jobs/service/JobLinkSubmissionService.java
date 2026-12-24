package com.jobpilot.jobs.service;

import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.NotFoundException;
import com.jobpilot.jobs.dto.JobLinkSubmissionResponse;
import com.jobpilot.jobs.dto.SubmitJobDetailsRequest;
import com.jobpilot.jobs.dto.SubmitJobLinkRequest;
import com.jobpilot.jobs.repository.JobLinkSubmissionRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class JobLinkSubmissionService {

    private static final String DETAILS_REQUEST_MESSAGE =
            "Automatic extraction is unavailable. Add the job title, company, and description manually.";

    private final JobLinkUrlValidator urlValidator;
    private final JobLinkSubmissionRepository repository;

    public JobLinkSubmissionService(
            JobLinkUrlValidator urlValidator,
            JobLinkSubmissionRepository repository) {
        this.urlValidator = urlValidator;
        this.repository = repository;
    }

    public JobLinkSubmissionResponse submit(UUID userId, SubmitJobLinkRequest request) {
        String platform = urlValidator.validateAndGetPlatform(request.url());
        boolean hasDetails = present(request.title()) && present(request.companyName())
                && present(request.description());
        return repository.create(userId, platform, request,
                hasDetails ? "Job details have been submitted." : DETAILS_REQUEST_MESSAGE);
    }

    public JobLinkSubmissionResponse addDetails(
            UUID userId, UUID submissionId, SubmitJobDetailsRequest request) {
        JobLinkSubmissionResponse response = repository.addDetails(submissionId, userId, request);
        if (response == null) {
            throw new NotFoundException("Job link submission not found.");
        }
        return response;
    }

    public JobLinkSubmissionResponse get(UUID userId, UUID submissionId) {
        JobLinkSubmissionResponse response = repository.get(submissionId, userId);
        if (response == null) {
            throw new NotFoundException("Job link submission not found.");
        }
        return response;
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
