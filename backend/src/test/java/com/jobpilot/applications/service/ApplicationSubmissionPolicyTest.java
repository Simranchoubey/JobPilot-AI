package com.jobpilot.applications.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobpilot.applications.domain.ApplicationStatus;
import com.jobpilot.common.error.BadRequestException;
import org.junit.jupiter.api.Test;

class ApplicationSubmissionPolicyTest {

    @Test
    void savedApplicationCanBeCreatedWithoutClaimingExternalSubmission() {
        assertThatCode(() -> ApplicationSubmissionPolicy.requireConfirmation(
                null, ApplicationStatus.SAVED, null))
                .doesNotThrowAnyException();
    }

    @Test
    void movingToAppliedRequiresCandidateConfirmation() {
        assertThatThrownBy(() -> ApplicationSubmissionPolicy.requireConfirmation(
                ApplicationStatus.SAVED, ApplicationStatus.APPLIED, false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("employer's site");
    }

    @Test
    void movingToAppliedAfterCandidateConfirmationIsAllowed() {
        assertThatCode(() -> ApplicationSubmissionPolicy.requireConfirmation(
                ApplicationStatus.SAVED, ApplicationStatus.APPLIED, true))
                .doesNotThrowAnyException();
    }

    @Test
    void editingAnAlreadyAppliedRecordDoesNotAskForConfirmationAgain() {
        assertThatCode(() -> ApplicationSubmissionPolicy.requireConfirmation(
                ApplicationStatus.APPLIED, ApplicationStatus.APPLIED, false))
                .doesNotThrowAnyException();
    }
}
