export type DegreeLevel =
  | "HIGH_SCHOOL"
  | "DIPLOMA"
  | "BACHELORS"
  | "MASTERS"
  | "PHD"
  | "OTHER";

export type AcademicYear =
  | "YEAR_1"
  | "YEAR_2"
  | "YEAR_3"
  | "YEAR_4"
  | "YEAR_5"
  | "GRADUATED"
  | "OTHER";

export type WorkMode = "ONSITE" | "HYBRID" | "REMOTE";

export type EmploymentType =
  | "FULL_TIME"
  | "PART_TIME"
  | "INTERNSHIP"
  | "CONTRACT"
  | "FELLOWSHIP";

export type ExperienceLevel = "INTERN" | "ENTRY" | "MID" | "SENIOR" | "LEAD";

export type SkillCategory =
  | "LANGUAGE"
  | "FRAMEWORK"
  | "DATABASE"
  | "CLOUD"
  | "TOOL"
  | "CONCEPT"
  | "SOFT_SKILL"
  | "OTHER";

export type SkillProficiency =
  | "BEGINNER"
  | "INTERMEDIATE"
  | "ADVANCED"
  | "EXPERT";

export interface CandidateProfileResponse {
  id: string;
  userId: string;
  email: string;
  fullName: string;
  headline: string | null;
  phone: string | null;
  locationCity: string | null;
  locationState: string | null;
  locationCountry: string | null;
  degreeLevel: DegreeLevel | null;
  educationField: string | null;
  college: string | null;
  graduationYear: number | null;
  currentAcademicYear: AcademicYear | null;
  cgpa: number | null;
  percentage: number | null;
  experienceYears: number | null;
  workAuthorization: string | null;
  portfolioUrl: string | null;
  githubUrl: string | null;
  linkedinUrl: string | null;
  bio: string | null;
  internshipAvailable: boolean;
  internshipMinDurationMonths: number | null;
  internshipMaxDurationMonths: number | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface CandidateProfileRequest {
  fullName: string;
  headline?: string | null;
  phone?: string | null;
  locationCity?: string | null;
  locationState?: string | null;
  locationCountry?: string | null;
  degreeLevel?: DegreeLevel | null;
  educationField?: string | null;
  college?: string | null;
  graduationYear?: number | null;
  currentAcademicYear?: AcademicYear | null;
  cgpa?: number | null;
  percentage?: number | null;
  experienceYears?: number | null;
  workAuthorization?: string | null;
  portfolioUrl?: string | null;
  githubUrl?: string | null;
  linkedinUrl?: string | null;
  bio?: string | null;
  internshipAvailable: boolean;
  internshipMinDurationMonths?: number | null;
  internshipMaxDurationMonths?: number | null;
}

export interface CandidateSkillResponse {
  id: string;
  skillId: string;
  name: string;
  slug: string;
  category: SkillCategory;
  proficiency: SkillProficiency;
  yearsExperience: number | null;
}

export interface CandidateSkillItemRequest {
  name: string;
  category?: SkillCategory | null;
  proficiency?: SkillProficiency | null;
  yearsExperience?: number | null;
}

export interface JobPreferencesResponse {
  desiredRoles: string[];
  preferredLocations: string[];
  workModes: WorkMode[];
  employmentTypes: EmploymentType[];
  experienceLevels: ExperienceLevel[];
  minSalary: number | null;
  salaryCurrency: string;
  openToRelocation: boolean;
  excludedCompanies: string[];
  updatedAt: string | null;
}

export interface JobPreferencesRequest {
  desiredRoles: string[];
  preferredLocations: string[];
  workModes: WorkMode[];
  employmentTypes: EmploymentType[];
  experienceLevels: ExperienceLevel[];
  minSalary?: number | null;
  salaryCurrency?: string | null;
  openToRelocation: boolean;
  excludedCompanies: string[];
}

export interface CandidateFullProfileResponse {
  profile: CandidateProfileResponse;
  skills: CandidateSkillResponse[];
  preferences: JobPreferencesResponse;
}
