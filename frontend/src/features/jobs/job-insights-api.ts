import { apiRequest } from "@/lib/api-client";
import type {
  CandidateInsightsRequest,
  InternshipEligibilityResponse,
  SkillGapResponse,
} from "@/types/job-insights";

export function analyzeJobSkillGaps(
  jobId: string,
  request: CandidateInsightsRequest,
): Promise<SkillGapResponse> {
  return apiRequest<SkillGapResponse>(
    `/api/jobs/${encodeURIComponent(jobId)}/skill-gaps/analyze`,
    { method: "POST", body: JSON.stringify(request) },
  );
}

export function evaluateInternshipEligibility(
  jobId: string,
  request: CandidateInsightsRequest,
): Promise<InternshipEligibilityResponse> {
  return apiRequest<InternshipEligibilityResponse>(
    `/api/jobs/${encodeURIComponent(jobId)}/internship-eligibility/evaluate`,
    { method: "POST", body: JSON.stringify(request) },
  );
}
