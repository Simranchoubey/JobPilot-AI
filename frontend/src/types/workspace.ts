export type WorkMode = "REMOTE" | "HYBRID" | "ONSITE";
export type EmploymentType = "FULL_TIME" | "INTERNSHIP" | "CONTRACT" | "PART_TIME";
export type ExperienceLevel = "INTERN" | "ENTRY" | "MID" | "SENIOR";
export type EligibilityVerdict =
  | "ELIGIBLE"
  | "PARTIALLY_ELIGIBLE"
  | "INELIGIBLE"
  | "NEEDS_REVIEW";
export type RiskLevel = "LOW" | "MEDIUM" | "HIGH" | "NEEDS_REVIEW";
export type ApplicationStatus =
  | "SAVED"
  | "APPLIED"
  | "ASSESSMENT"
  | "INTERVIEW"
  | "OFFER"
  | "REJECTED"
  | "WITHDRAWN"
  | "EXPIRED";

export interface SourceLink {
  id: string;
  sourceName: string;
  url: string;
  isPrimary: boolean;
  attribution: string;
}

export interface EligibilityCriterion {
  label: string;
  expected: string;
  actual: string;
  passed: boolean | null;
}

export interface RiskSignal {
  code: string;
  severity: RiskLevel;
  description: string;
}

export interface MockJob {
  id: string;
  title: string;
  company: string;
  location: string;
  workMode: WorkMode;
  employmentType: EmploymentType;
  experienceLevel: ExperienceLevel;
  salaryLabel: string;
  postedLabel: string;
  primarySource: string;
  matchScore: number;
  semanticScore: number;
  skillScore: number;
  experienceScore: number;
  matchedSkills: string[];
  missingSkills: string[];
  allSkills: string[];
  eligibility: EligibilityVerdict;
  eligibilityCriteria: EligibilityCriterion[];
  riskLevel: RiskLevel;
  riskSignals: RiskSignal[];
  summary: string;
  descriptionParagraphs: string[];
  requirements: string[];
  applyUrl: string;
  sourceLinks: SourceLink[];
  recommendationReasons: string[];
}

export interface MockResume {
  id: string;
  title: string;
  filename: string;
  sizeLabel: string;
  uploadedAt: string;
  parseStatus: "PARSED" | "PENDING" | "FAILED";
  isPrimary: boolean;
  skills: string[];
  suggestionsCount: number;
  highlights: string[];
}

export interface MockApplication {
  id: string;
  jobId: string;
  jobTitle: string;
  company: string;
  source: string;
  status: ApplicationStatus;
  matchScore: number;
  appliedAt: string;
  followUpAt: string;
  notes: string;
  applyUrl: string;
}

export interface MockSourceConfig {
  id: string;
  name: string;
  type: "GREENHOUSE" | "LEVER" | "ASHBY" | "MANUAL";
  board: string;
  enabled: boolean;
  lastSynced: string;
  activeJobs: number;
  status: "HEALTHY" | "DEGRADED" | "PAUSED";
}

export interface MockIngestionLog {
  id: string;
  source: string;
  trigger: "SCHEDULED" | "MANUAL_ADMIN" | "USER_SUBMISSION";
  status: "SUCCEEDED" | "PARTIAL" | "FAILED";
  fetched: number;
  created: number;
  duplicates: number;
  errors: number;
  ranAt: string;
}
