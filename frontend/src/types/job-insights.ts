export interface CandidateInsightsRequest {
  resumeText: string;
  confirmedMissingSkills: string[];
  skillInventoryComplete: boolean;
}

export interface SkillGapItem {
  name: string;
  importance: "required" | "preferred" | "nice_to_have" | "unspecified";
  evidence_status:
    | "matched"
    | "confirmed_absent"
    | "not_mentioned"
    | "conflicting_evidence";
  evidence: string | null;
}

export interface SkillGapResponse {
  matched_skills: string[];
  missing_skills: SkillGapItem[];
  important_missing_skills: SkillGapItem[];
  optional_skills: SkillGapItem[];
  suggested_learning_topics: string[];
  project_recommendations: string[];
  note: string;
}

export interface EligibilityReason {
  criterion: string;
  status: "MET" | "NOT_MET" | "NEEDS_VERIFICATION";
  explanation: string;
  evidence: string | null;
}

export interface InternshipEligibilityResponse {
  status: "ELIGIBLE" | "NOT_ELIGIBLE" | "NEEDS_VERIFICATION";
  reasons: EligibilityReason[];
  extracted_requirements: Record<string, unknown>;
  explanation: string;
}
