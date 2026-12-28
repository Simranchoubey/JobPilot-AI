package com.jobpilot.applications.service;

import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.common.error.BadRequestException;

public final class ApplicationSubmissionPolicy {

    private ApplicationSubmissionPolicy() {
    }

    public static void requireConfirmation(
            ApplicationStatus currentStatus,
            ApplicationStatus requestedStatus,
            Boolean submissionConfirmed) {
        if (requestedStatus == ApplicationStatus.APPLIED
                && currentStatus != ApplicationStatus.APPLIED
                && !Boolean.TRUE.equals(submissionConfirmed)) {
            throw new BadRequestException(
                    "Confirm that you submitted the application on the employer's site before marking it APPLIED.");
        }
    }
}
