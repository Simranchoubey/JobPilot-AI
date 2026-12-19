package com.jobpilot.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.CandidateSkillEntity;
import com.jobpilot.candidate.domain.SkillCategory;
import com.jobpilot.candidate.domain.SkillEntity;
import com.jobpilot.candidate.domain.SkillProficiency;
import com.jobpilot.candidate.dto.CandidateSkillItemRequest;
import com.jobpilot.candidate.repository.CandidateSkillRepository;
import com.jobpilot.candidate.repository.SkillRepository;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.NotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CandidateSkillsServiceTest {

    @Mock
    private CandidateSkillRepository candidateSkillRepository;

    @Mock
    private SkillRepository skillRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CandidateSkillsService service;

    @Test
    void toSlugNormalizesNamesAndPreservesTechnicalSymbols() {
        assertThat(CandidateSkillsService.toSlug("  Spring Boot  ")).isEqualTo("spring-boot");
        assertThat(CandidateSkillsService.toSlug("C++")).isEqualTo("c++");
        assertThat(CandidateSkillsService.toSlug("C#")).isEqualTo("c#");
        assertThat(CandidateSkillsService.toSlug("Node.js")).isEqualTo("node.js");
    }

    @Test
    void toSlugRejectsBlankOrSymbolOnlyNames() {
        assertThatThrownBy(() -> CandidateSkillsService.toSlug("   "))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> CandidateSkillsService.toSlug("!!!"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> CandidateSkillsService.toSlug("+++"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> CandidateSkillsService.toSlug(null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void replaceSkillsDeduplicatesByNormalizedSlugAndDefaultsProficiency() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity("skills@example.com", "hash", UserRole.CANDIDATE);
        SkillEntity javaSkill = new SkillEntity("Java", "java", SkillCategory.LANGUAGE);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(skillRepository.findBySlug("java")).thenReturn(Optional.of(javaSkill));
        when(candidateSkillRepository.findAllByUserIdOrderBySkillName(userId)).thenReturn(List.of());

        List<CandidateSkillItemRequest> items = List.of(
                new CandidateSkillItemRequest("Java", SkillCategory.LANGUAGE, SkillProficiency.BEGINNER, BigDecimal.ONE),
                new CandidateSkillItemRequest("  java ", SkillCategory.LANGUAGE, null, new BigDecimal("2.0"))
        );

        service.replaceSkills(userId, items);

        verify(candidateSkillRepository).deleteAllByUserId(userId);
        verify(candidateSkillRepository).flush();

        ArgumentCaptor<CandidateSkillEntity> captor = ArgumentCaptor.forClass(CandidateSkillEntity.class);
        verify(candidateSkillRepository, times(1)).save(captor.capture());
        CandidateSkillEntity saved = captor.getValue();
        assertThat(saved.getSkill().getSlug()).isEqualTo("java");
        assertThat(saved.getProficiency()).isEqualTo(SkillProficiency.INTERMEDIATE);
        assertThat(saved.getYearsExperience()).isEqualByComparingTo("2.0");
    }

    @Test
    void addOrUpdateSkillUpdatesExistingLinkWithoutCreatingDuplicate() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity("update@example.com", "hash", UserRole.CANDIDATE);
        SkillEntity skill = new SkillEntity("PostgreSQL", "postgresql", SkillCategory.DATABASE);
        CandidateSkillEntity existing = new CandidateSkillEntity(
                user, skill, SkillProficiency.BEGINNER, BigDecimal.ONE);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(skillRepository.findBySlug("postgresql")).thenReturn(Optional.of(skill));
        when(candidateSkillRepository.findByUserIdAndSkillId(userId, skill.getId()))
                .thenReturn(Optional.of(existing));
        when(candidateSkillRepository.save(existing)).thenReturn(existing);

        var response = service.addOrUpdateSkill(
                userId,
                new CandidateSkillItemRequest(
                        "PostgreSQL", SkillCategory.DATABASE, SkillProficiency.ADVANCED, new BigDecimal("3.5"))
        );

        assertThat(response.name()).isEqualTo("PostgreSQL");
        assertThat(response.proficiency()).isEqualTo(SkillProficiency.ADVANCED);
        assertThat(response.yearsExperience()).isEqualByComparingTo("3.5");
        verify(skillRepository, never()).save(any());
    }

    @Test
    void removeSkillThrowsNotFoundWhenSkillMissingForUser() {
        UUID userId = UUID.randomUUID();
        UUID skillId = UUID.randomUUID();
        when(candidateSkillRepository.deleteByUserIdAndSkillId(userId, skillId)).thenReturn(0);

        assertThatThrownBy(() -> service.removeSkill(userId, skillId))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Skill not found");
    }

    @Test
    void searchSkillNamesTrimsQueryAndCapsResults() {
        when(skillRepository.searchByName("java")).thenReturn(List.of(
                new SkillEntity("Java", "java", SkillCategory.LANGUAGE),
                new SkillEntity("JavaScript", "javascript", SkillCategory.LANGUAGE)
        ));

        List<String> results = service.searchSkillNames("  java  ");
        assertThat(results).containsExactly("Java", "JavaScript");
    }
}
