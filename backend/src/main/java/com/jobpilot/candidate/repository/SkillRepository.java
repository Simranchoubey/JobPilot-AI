package com.jobpilot.candidate.repository;

import com.jobpilot.candidate.domain.SkillEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillRepository extends JpaRepository<SkillEntity, UUID> {

    Optional<SkillEntity> findBySlug(String slug);

    @Query("SELECT s FROM SkillEntity s WHERE LOWER(s.name) = LOWER(:name)")
    Optional<SkillEntity> findByNameIgnoreCase(@Param("name") String name);

    @Query("""
        SELECT s FROM SkillEntity s
        WHERE LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
        ORDER BY s.name ASC
    """)
    List<SkillEntity> searchByName(@Param("query") String query);
}
