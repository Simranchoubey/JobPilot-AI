package com.jobpilot.candidate.service;

import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.EmploymentType;
import com.jobpilot.candidate.domain.ExperienceLevel;
import com.jobpilot.candidate.domain.JobPreferenceEntity;
import com.jobpilot.candidate.domain.WorkMode;
import com.jobpilot.candidate.dto.JobPreferencesRequest;
import com.jobpilot.candidate.dto.JobPreferencesResponse;
import com.jobpilot.candidate.repository.JobPreferenceRepository;
import com.jobpilot.common.error.NotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobPreferenceService {

    private final JobPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;

    public JobPreferenceService(
            JobPreferenceRepository preferenceRepository,
            UserRepository userRepository) {
        this.preferenceRepository = preferenceRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public JobPreferencesResponse getPreferences(UUID userId) {
        return preferenceRepository.findByUserId(userId)
                .map(this::toResponse)
                .orElseGet(() -> new JobPreferencesResponse(
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        null,
                        "INR",
                        false,
                        List.of(),
                        null
                ));
    }

    @Transactional
    public JobPreferencesResponse upsertPreferences(UUID userId, JobPreferencesRequest request) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User account not found."));

        JobPreferenceEntity entity = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> new JobPreferenceEntity(user));

        entity.setDesiredRoles(cleanStrings(request.desiredRoles()));
        entity.setPreferredLocations(cleanStrings(request.preferredLocations()));
        entity.setWorkModes(cleanEnumNames(request.workModes()));
        entity.setEmploymentTypes(cleanEnumNames(request.employmentTypes()));
        entity.setExperienceLevels(cleanEnumNames(request.experienceLevels()));
        entity.setMinSalary(request.minSalary());
        entity.setSalaryCurrency(normalizeCurrency(request.salaryCurrency()));
        entity.setOpenToRelocation(request.openToRelocation());
        entity.setExcludedCompanies(cleanStrings(request.excludedCompanies()));

        return toResponse(preferenceRepository.saveAndFlush(entity));
    }

    private JobPreferencesResponse toResponse(JobPreferenceEntity entity) {
        return new JobPreferencesResponse(
                entity.getDesiredRoles(),
                entity.getPreferredLocations(),
                entity.getWorkModes().stream().map(WorkMode::valueOf).toList(),
                entity.getEmploymentTypes().stream().map(EmploymentType::valueOf).toList(),
                entity.getExperienceLevels().stream().map(ExperienceLevel::valueOf).toList(),
                entity.getMinSalary(),
                entity.getSalaryCurrency() == null ? "INR" : entity.getSalaryCurrency().trim(),
                entity.isOpenToRelocation(),
                entity.getExcludedCompanies(),
                entity.getUpdatedAt()
        );
    }

    private List<String> cleanStrings(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private <E extends Enum<E>> List<String> cleanEnumNames(List<E> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(Enum::name)
                .distinct()
                .toList();
    }

    private String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return "INR";
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }
}
