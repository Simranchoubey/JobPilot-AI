export interface JobSource {
  id: string;
  sourceName: string;
  sourceType: string;
  url: string;
  applicationUrl: string;
  attribution: string;
  primary: boolean;
}

export interface JobSummary {
  id: string;
  title: string;
  companyName: string;
  location: string | null;
  workMode: string;
  employmentType: string;
  experienceLevel: string;
  minExperienceYears: number | null;
  maxExperienceYears: number | null;
  salaryMin: number | null;
  salaryMax: number | null;
  salaryCurrency: string | null;
  salaryPeriod: string | null;
  description: string;
  status: string;
  postedAt: string | null;
  firstSeenAt: string;
  lastSeenAt: string;
  sourceName: string;
  applicationUrl: string;
  sourceCount: number;
  saved: boolean;
  skills: string[];
}

export interface JobDetails extends Omit<JobSummary, "sourceName" | "applicationUrl" | "sourceCount"> {
  sources: JobSource[];
}

export interface JobPage {
  content: JobSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  sort: string;
}

export interface RecommendationScoreComponent {
  code: string;
  label: string;
  score: number;
  weight: number;
  weightedPoints: number;
  explanation: string;
}

export interface RecommendedJob {
  job: JobSummary;
  score: number;
  explanation: string;
  scoreBreakdown: RecommendationScoreComponent[];
}

export interface RecommendationPage {
  content: RecommendedJob[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  generatedAt: string;
}

export interface JobFilterOptions {
  employmentTypes: string[];
  workModes: string[];
  experienceLevels: string[];
  currencies: string[];
  locations: string[];
  statuses: string[];
  skills: string[];
  sources: { code: string; name: string }[];
}

export interface JobSearchFilters {
  keyword: string;
  title: string;
  company: string;
  location: string;
  employmentType: string;
  workMode: string;
  experienceLevel: string;
  skills: string[];
  minSalary: string;
  maxSalary: string;
  salaryCurrency: string;
  postedAfter: string;
  postedBefore: string;
  source: string;
  status: string;
}

export interface SubmitJobLinkRequest {
  url: string;
  title?: string;
  companyName?: string;
  location?: string;
  description?: string;
}

export interface SubmitJobDetailsRequest {
  title: string;
  companyName: string;
  location?: string;
  description: string;
}

export interface JobLinkSubmission {
  submissionId: string;
  status: "AWAITING_USER_DETAILS" | "SUBMITTED";
  platform: string;
  originalUrl: string;
  message: string;
  jobId: string | null;
  createdAt: string;
}
