package com.jobpilot.candidate.repository;

import com.jobpilot.candidate.domain.CandidateProfileEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CandidateProfileRepository extends JpaRepository<CandidateProfileEntity, UUID> {

    @Query("SELECT p FROM CandidateProfileEntity p JOIN FETCH p.user WHERE p.user.id = :userId")
    Optional<CandidateProfileEntity> findByUserId(@Param("userId") UUID userId);

    boolean existsByUserId(UUID userId);
}
