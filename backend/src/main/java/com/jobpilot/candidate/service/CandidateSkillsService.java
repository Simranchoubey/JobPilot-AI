package com.jobpilot.candidate.service;

import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.CandidateSkillEntity;
import com.jobpilot.candidate.domain.SkillCategory;
import com.jobpilot.candidate.domain.SkillEntity;
import com.jobpilot.candidate.domain.SkillProficiency;
import com.jobpilot.candidate.dto.CandidateSkillItemRequest;
import com.jobpilot.candidate.dto.CandidateSkillResponse;
import com.jobpilot.candidate.repository.CandidateSkillRepository;
import com.jobpilot.candidate.repository.SkillRepository;
import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.NotFoundException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CandidateSkillsService {

    private final CandidateSkillRepository candidateSkillRepository;
    private final SkillRepository skillRepository;
    private final UserRepository userRepository;

    public CandidateSkillsService(
            CandidateSkillRepository candidateSkillRepository,
            SkillRepository skillRepository,
            UserRepository userRepository) {
        this.candidateSkillRepository = candidateSkillRepository;
        this.skillRepository = skillRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<CandidateSkillResponse> listSkills(UUID userId) {
        return candidateSkillRepository.findAllByUserIdOrderBySkillName(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public List<CandidateSkillResponse> replaceSkills(UUID userId, List<CandidateSkillItemRequest> items) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User account not found."));

        // Deduplicate by normalized slug so duplicate entries in one request do not fail unique constraints.
        Map<String, CandidateSkillItemRequest> deduplicated = new LinkedHashMap<>();
        for (CandidateSkillItemRequest item : items) {
            String cleanName = item.name().trim();
            String slug = toSlug(cleanName);
            deduplicated.put(slug, item);
        }

        candidateSkillRepository.deleteAllByUserId(userId);
        candidateSkillRepository.flush();

        for (Map.Entry<String, CandidateSkillItemRequest> entry : deduplicated.entrySet()) {
            CandidateSkillItemRequest item = entry.getValue();
            SkillEntity skill = resolveOrCreateSkill(item.name().trim(), entry.getKey(), item.category());
            CandidateSkillEntity link = new CandidateSkillEntity(
                    user,
                    skill,
                    item.proficiency() == null ? SkillProficiency.INTERMEDIATE : item.proficiency(),
                    item.yearsExperience()
            );
            candidateSkillRepository.save(link);
        }

        return listSkills(userId);
    }

    @Transactional
    public CandidateSkillResponse addOrUpdateSkill(UUID userId, CandidateSkillItemRequest item) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User account not found."));

        String cleanName = item.name().trim();
        String slug = toSlug(cleanName);
        SkillEntity skill = resolveOrCreateSkill(cleanName, slug, item.category());

        CandidateSkillEntity link = candidateSkillRepository.findByUserIdAndSkillId(userId, skill.getId())
                .orElseGet(() -> new CandidateSkillEntity(user, skill, item.proficiency(), item.yearsExperience()));
        link.setProficiency(item.proficiency() == null ? SkillProficiency.INTERMEDIATE : item.proficiency());
        link.setYearsExperience(item.yearsExperience());
        return toResponse(candidateSkillRepository.save(link));
    }

    @Transactional
    public void removeSkill(UUID userId, UUID skillId) {
        int deleted = candidateSkillRepository.deleteByUserIdAndSkillId(userId, skillId);
        if (deleted == 0) {
            throw new NotFoundException("Skill not found on your profile.");
        }
    }

    @Transactional(readOnly = true)
    public List<String> searchSkillNames(String query) {
        String trimmed = query == null ? "" : query.trim();
        return skillRepository.searchByName(trimmed).stream()
                .limit(20)
                .map(SkillEntity::getName)
                .toList();
    }

    private SkillEntity resolveOrCreateSkill(String cleanName, String slug, SkillCategory category) {
        return skillRepository.findBySlug(slug)
                .or(() -> skillRepository.findByNameIgnoreCase(cleanName))
                .orElseGet(() -> skillRepository.save(new SkillEntity(
                        cleanName,
                        slug,
                        category == null ? SkillCategory.OTHER : category
                )));
    }

    static String toSlug(String name) {
        if (name == null) {
            throw new BadRequestException("Skill name must contain letters or numbers.");
        }
        String normalized = name.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9+#.]+", "-")
                .replaceAll("^-+|-+$", "");
        if (normalized.isEmpty() || !normalized.matches(".*[a-z0-9].*")) {
            throw new BadRequestException("Skill name must contain letters or numbers.");
        }
        return normalized.length() <= 120 ? normalized : normalized.substring(0, 120);
    }

    private CandidateSkillResponse toResponse(CandidateSkillEntity entity) {
        SkillEntity skill = entity.getSkill();
        return new CandidateSkillResponse(
                entity.getId(),
                skill.getId(),
                skill.getName(),
                skill.getSlug(),
                skill.getCategory(),
                entity.getProficiency(),
                entity.getYearsExperience()
        );
    }
}
