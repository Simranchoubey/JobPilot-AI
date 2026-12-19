package com.jobpilot.candidate.service;

import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.CandidateProfileEntity;
import com.jobpilot.candidate.dto.CandidateFullProfileResponse;
import com.jobpilot.candidate.dto.CandidateProfileRequest;
import com.jobpilot.candidate.dto.CandidateProfileResponse;
import com.jobpilot.candidate.repository.CandidateProfileRepository;
import com.jobpilot.common.error.ConflictException;
import com.jobpilot.common.error.NotFoundException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CandidateProfileService {

    private final CandidateProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final CandidateSkillsService skillsService;
    private final JobPreferenceService preferenceService;

    public CandidateProfileService(
            CandidateProfileRepository profileRepository,
            UserRepository userRepository,
            CandidateSkillsService skillsService,
            JobPreferenceService preferenceService) {
        this.profileRepository = profileRepository;
        this.userRepository = userRepository;
        this.skillsService = skillsService;
        this.preferenceService = preferenceService;
    }

    @Transactional(readOnly = true)
    public CandidateFullProfileResponse getMyFullProfile(UUID authenticatedUserId) {
        CandidateProfileEntity profile = profileRepository.findByUserId(authenticatedUserId)
                .orElseThrow(() -> new NotFoundException("Candidate profile has not been created yet."));
        return new CandidateFullProfileResponse(
                toResponse(profile),
                skillsService.listSkills(authenticatedUserId),
                preferenceService.getPreferences(authenticatedUserId)
        );
    }

    @Transactional(readOnly = true)
    public CandidateFullProfileResponse getProfileForOwner(UUID targetUserId, UUID authenticatedUserId) {
        if (!targetUserId.equals(authenticatedUserId)) {
            throw new AccessDeniedException("You cannot access another candidate's profile.");
        }
        return getMyFullProfile(authenticatedUserId);
    }

    @Transactional
    public CandidateProfileResponse createProfile(UUID authenticatedUserId, CandidateProfileRequest request) {
        if (profileRepository.existsByUserId(authenticatedUserId)) {
            throw new ConflictException("Candidate profile already exists.");
        }
        UserEntity user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new NotFoundException("User account not found."));

        CandidateProfileEntity entity = new CandidateProfileEntity(user, request.fullName().trim());
        applyFields(entity, request);
        CandidateProfileEntity saved = profileRepository.saveAndFlush(entity);
        return toResponse(saved);
    }

    @Transactional
    public CandidateProfileResponse updateProfile(UUID authenticatedUserId, CandidateProfileRequest request) {
        UserEntity user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new NotFoundException("User account not found."));

        CandidateProfileEntity entity = profileRepository.findByUserId(authenticatedUserId)
                .orElseGet(() -> new CandidateProfileEntity(user, request.fullName().trim()));
        applyFields(entity, request);
        CandidateProfileEntity saved = profileRepository.saveAndFlush(entity);
        return toResponse(saved);
    }

    private void applyFields(CandidateProfileEntity entity, CandidateProfileRequest req) {
        entity.setFullName(req.fullName().trim());
        entity.setHeadline(trimToNull(req.headline()));
        entity.setPhone(trimToNull(req.phone()));
        entity.setLocationCity(trimToNull(req.locationCity()));
        entity.setLocationState(trimToNull(req.locationState()));
        entity.setLocationCountry(trimToNull(req.locationCountry()));
        entity.setDegreeLevel(req.degreeLevel());
        entity.setFieldOfStudy(trimToNull(req.educationField()));
        entity.setUniversity(trimToNull(req.college()));
        entity.setGraduationYear(req.graduationYear());
        entity.setCurrentAcademicYear(req.currentAcademicYear());
        entity.setCgpa(req.cgpa());
        entity.setPercentage(req.percentage());
        entity.setExperienceYears(req.experienceYears() == null ? BigDecimal.ZERO : req.experienceYears());
        entity.setWorkAuthorization(trimToNull(req.workAuthorization()));
        entity.setPortfolioUrl(trimToNull(req.portfolioUrl()));
        entity.setGithubUrl(trimToNull(req.githubUrl()));
        entity.setLinkedinUrl(trimToNull(req.linkedinUrl()));
        entity.setBio(trimToNull(req.bio()));
        entity.setInternshipAvailable(req.internshipAvailable());
        if (req.internshipAvailable()) {
            entity.setInternshipMinDurationMonths(req.internshipMinDurationMonths());
            entity.setInternshipMaxDurationMonths(req.internshipMaxDurationMonths());
        } else {
            entity.setInternshipMinDurationMonths(null);
            entity.setInternshipMaxDurationMonths(null);
        }
    }

    private CandidateProfileResponse toResponse(CandidateProfileEntity entity) {
        return new CandidateProfileResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getUser().getEmail(),
                entity.getFullName(),
                entity.getHeadline(),
                entity.getPhone(),
                entity.getLocationCity(),
                entity.getLocationState(),
                entity.getLocationCountry(),
                entity.getDegreeLevel(),
                entity.getFieldOfStudy(),
                entity.getUniversity(),
                entity.getGraduationYear(),
                entity.getCurrentAcademicYear(),
                entity.getCgpa(),
                entity.getPercentage(),
                entity.getExperienceYears(),
                entity.getWorkAuthorization(),
                entity.getPortfolioUrl(),
                entity.getGithubUrl(),
                entity.getLinkedinUrl(),
                entity.getBio(),
                entity.isInternshipAvailable(),
                entity.getInternshipMinDurationMonths(),
                entity.getInternshipMaxDurationMonths(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
