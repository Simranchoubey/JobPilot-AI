package com.jobpilot.candidate.api;

import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.candidate.dto.CandidateFullProfileResponse;
import com.jobpilot.candidate.dto.CandidateProfileRequest;
import com.jobpilot.candidate.dto.CandidateProfileResponse;
import com.jobpilot.candidate.dto.CandidateSkillItemRequest;
import com.jobpilot.candidate.dto.CandidateSkillResponse;
import com.jobpilot.candidate.dto.CandidateSkillsUpdateRequest;
import com.jobpilot.candidate.dto.JobPreferencesRequest;
import com.jobpilot.candidate.dto.JobPreferencesResponse;
import com.jobpilot.candidate.service.CandidateProfileService;
import com.jobpilot.candidate.service.CandidateSkillsService;
import com.jobpilot.candidate.service.JobPreferenceService;
import com.jobpilot.common.error.AuthenticationFailedException;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/candidate")
public class CandidateProfileController {

    private final CandidateProfileService profileService;
    private final CandidateSkillsService skillsService;
    private final JobPreferenceService preferenceService;

    public CandidateProfileController(
            CandidateProfileService profileService,
            CandidateSkillsService skillsService,
            JobPreferenceService preferenceService) {
        this.profileService = profileService;
        this.skillsService = skillsService;
        this.preferenceService = preferenceService;
    }

    @GetMapping("/profile")
    public CandidateFullProfileResponse getMyProfile(
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return profileService.getMyFullProfile(requireUserId(principal));
    }

    @PostMapping("/profile")
    public ResponseEntity<CandidateProfileResponse> createProfile(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateProfileRequest request) {
        CandidateProfileResponse created = profileService.createProfile(requireUserId(principal), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/profile")
    public CandidateProfileResponse updateProfile(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateProfileRequest request) {
        return profileService.updateProfile(requireUserId(principal), request);
    }

    @GetMapping("/{userId}/profile")
    public CandidateFullProfileResponse getProfileByUserId(
            @PathVariable UUID userId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return profileService.getProfileForOwner(userId, requireUserId(principal));
    }

    @GetMapping("/skills")
    public List<CandidateSkillResponse> getSkills(
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return skillsService.listSkills(requireUserId(principal));
    }

    @PutMapping("/skills")
    public List<CandidateSkillResponse> replaceSkills(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateSkillsUpdateRequest request) {
        return skillsService.replaceSkills(requireUserId(principal), request.skills());
    }

    @PostMapping("/skills")
    public CandidateSkillResponse addOrUpdateSkill(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CandidateSkillItemRequest request) {
        return skillsService.addOrUpdateSkill(requireUserId(principal), request);
    }

    @DeleteMapping("/skills/{skillId}")
    public ResponseEntity<Void> removeSkill(
            @PathVariable UUID skillId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        skillsService.removeSkill(requireUserId(principal), skillId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/skills/catalog")
    public List<String> searchSkillCatalog(
            @RequestParam(name = "q", required = false, defaultValue = "") String query) {
        return skillsService.searchSkillNames(query);
    }

    @GetMapping("/preferences")
    public JobPreferencesResponse getPreferences(
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return preferenceService.getPreferences(requireUserId(principal));
    }

    @PutMapping("/preferences")
    public JobPreferencesResponse upsertPreferences(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody JobPreferencesRequest request) {
        return preferenceService.upsertPreferences(requireUserId(principal), request);
    }

    private UUID requireUserId(AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return principal.userId();
    }
}
