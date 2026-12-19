package com.jobpilot.candidate.repository;

import com.jobpilot.candidate.domain.JobPreferenceEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobPreferenceRepository extends JpaRepository<JobPreferenceEntity, UUID> {

    Optional<JobPreferenceEntity> findByUserId(UUID userId);
}
