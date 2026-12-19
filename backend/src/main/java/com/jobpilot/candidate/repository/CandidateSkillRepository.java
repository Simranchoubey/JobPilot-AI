package com.jobpilot.candidate.repository;

import com.jobpilot.candidate.domain.CandidateSkillEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CandidateSkillRepository extends JpaRepository<CandidateSkillEntity, UUID> {

    @Query("""
        SELECT cs FROM CandidateSkillEntity cs
        JOIN FETCH cs.skill s
        WHERE cs.user.id = :userId
        ORDER BY LOWER(s.name) ASC
    """)
    List<CandidateSkillEntity> findAllByUserIdOrderBySkillName(@Param("userId") UUID userId);

    @Query("""
        SELECT cs FROM CandidateSkillEntity cs
        JOIN FETCH cs.skill
        WHERE cs.user.id = :userId AND cs.skill.id = :skillId
    """)
    Optional<CandidateSkillEntity> findByUserIdAndSkillId(
            @Param("userId") UUID userId,
            @Param("skillId") UUID skillId);

    @Modifying
    @Query("DELETE FROM CandidateSkillEntity cs WHERE cs.user.id = :userId AND cs.skill.id = :skillId")
    int deleteByUserIdAndSkillId(@Param("userId") UUID userId, @Param("skillId") UUID skillId);

    @Modifying
    @Query("DELETE FROM CandidateSkillEntity cs WHERE cs.user.id = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
