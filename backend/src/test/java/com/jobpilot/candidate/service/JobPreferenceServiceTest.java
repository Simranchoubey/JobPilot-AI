package com.jobpilot.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.EmploymentType;
import com.jobpilot.candidate.domain.ExperienceLevel;
import com.jobpilot.candidate.domain.JobPreferenceEntity;
import com.jobpilot.candidate.domain.WorkMode;
import com.jobpilot.candidate.dto.JobPreferencesRequest;
import com.jobpilot.candidate.repository.JobPreferenceRepository;
import com.jobpilot.common.error.NotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobPreferenceServiceTest {

    @Mock
    private JobPreferenceRepository preferenceRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private JobPreferenceService service;

    @Test
    void getPreferencesReturnsDefaultsWhenMissing() {
        UUID userId = UUID.randomUUID();
        when(preferenceRepository.findByUserId(userId)).thenReturn(Optional.empty());

        var response = service.getPreferences(userId);

        assertThat(response.desiredRoles()).isEmpty();
        assertThat(response.preferredLocations()).isEmpty();
        assertThat(response.workModes()).isEmpty();
        assertThat(response.employmentTypes()).isEmpty();
        assertThat(response.experienceLevels()).isEmpty();
        assertThat(response.minSalary()).isNull();
        assertThat(response.salaryCurrency()).isEqualTo("INR");
        assertThat(response.openToRelocation()).isFalse();
        assertThat(response.excludedCompanies()).isEmpty();
    }

    @Test
    void upsertPreferencesPreservesAllDtoFieldsAndNormalizesValues() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity("prefs@example.com", "hash", UserRole.CANDIDATE);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(preferenceRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(preferenceRepository.saveAndFlush(any(JobPreferenceEntity.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        JobPreferencesRequest request = new JobPreferencesRequest(
                List.of(" Backend Engineer ", "Backend Engineer", "  ", "Full-Stack Engineer"),
                List.of("Bengaluru", "Remote", "Bengaluru"),
                List.of(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.REMOTE),
                List.of(EmploymentType.INTERNSHIP, EmploymentType.FULL_TIME),
                List.of(ExperienceLevel.INTERN, ExperienceLevel.ENTRY),
                new BigDecimal("45000.00"),
                " usd ",
                true,
                List.of(" Acme Corp ", "Acme Corp")
        );

        var response = service.upsertPreferences(userId, request);

        assertThat(response.desiredRoles()).containsExactly("Backend Engineer", "Full-Stack Engineer");
        assertThat(response.preferredLocations()).containsExactly("Bengaluru", "Remote");
        assertThat(response.workModes()).containsExactly(WorkMode.REMOTE, WorkMode.HYBRID);
        assertThat(response.employmentTypes()).containsExactly(EmploymentType.INTERNSHIP, EmploymentType.FULL_TIME);
        assertThat(response.experienceLevels()).containsExactly(ExperienceLevel.INTERN, ExperienceLevel.ENTRY);
        assertThat(response.minSalary()).isEqualByComparingTo("45000.00");
        assertThat(response.salaryCurrency()).isEqualTo("USD");
        assertThat(response.openToRelocation()).isTrue();
        assertThat(response.excludedCompanies()).containsExactly("Acme Corp");
    }

    @Test
    void upsertPreferencesThrowsWhenUserMissing() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        JobPreferencesRequest request = new JobPreferencesRequest(
                List.of("SWE"), List.of(), List.of(), List.of(), List.of(), null, null, false, List.of());

        assertThatThrownBy(() -> service.upsertPreferences(userId, request))
                .isInstanceOf(NotFoundException.class);
    }
}
