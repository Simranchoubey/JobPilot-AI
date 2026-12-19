package com.jobpilot.candidate.dto;

import java.util.List;

public record CandidateFullProfileResponse(
        CandidateProfileResponse profile,
        List<CandidateSkillResponse> skills,
        JobPreferencesResponse preferences
) {
}
