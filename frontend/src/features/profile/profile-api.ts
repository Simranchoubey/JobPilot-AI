import { apiRequest } from "@/lib/api-client";
import type {
  CandidateFullProfileResponse,
  CandidateProfileRequest,
  CandidateProfileResponse,
  CandidateSkillItemRequest,
  CandidateSkillResponse,
  JobPreferencesRequest,
  JobPreferencesResponse,
} from "@/types/profile";

export function fetchFullProfile(): Promise<CandidateFullProfileResponse> {
  return apiRequest<CandidateFullProfileResponse>("/api/candidate/profile");
}

export function createProfile(
  payload: CandidateProfileRequest,
): Promise<CandidateProfileResponse> {
  return apiRequest<CandidateProfileResponse>("/api/candidate/profile", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function updateProfile(
  payload: CandidateProfileRequest,
): Promise<CandidateProfileResponse> {
  return apiRequest<CandidateProfileResponse>("/api/candidate/profile", {
    method: "PUT",
    body: JSON.stringify(payload),
  });
}

export function fetchSkills(): Promise<CandidateSkillResponse[]> {
  return apiRequest<CandidateSkillResponse[]>("/api/candidate/skills");
}

export function addOrUpdateSkill(
  payload: CandidateSkillItemRequest,
): Promise<CandidateSkillResponse> {
  return apiRequest<CandidateSkillResponse>("/api/candidate/skills", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function removeSkill(skillId: string): Promise<void> {
  return apiRequest<void>(`/api/candidate/skills/${skillId}`, {
    method: "DELETE",
  });
}

export function searchSkillCatalog(query: string): Promise<string[]> {
  const params = new URLSearchParams({ q: query });
  return apiRequest<string[]>(`/api/candidate/skills/catalog?${params.toString()}`);
}

export function fetchPreferences(): Promise<JobPreferencesResponse> {
  return apiRequest<JobPreferencesResponse>("/api/candidate/preferences");
}

export function savePreferences(
  payload: JobPreferencesRequest,
): Promise<JobPreferencesResponse> {
  return apiRequest<JobPreferencesResponse>("/api/candidate/preferences", {
    method: "PUT",
    body: JSON.stringify(payload),
  });
}
