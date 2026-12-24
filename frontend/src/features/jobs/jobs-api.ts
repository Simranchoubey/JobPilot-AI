import { apiRequest } from "@/lib/api-client";
import type {
  JobDetails,
  JobFilterOptions,
  JobPage,
  JobSearchFilters,
  JobSummary,
  JobLinkSubmission,
  SubmitJobDetailsRequest,
  SubmitJobLinkRequest,
  RecommendationPage,
} from "@/types/jobs";

export function searchJobs(
  filters: JobSearchFilters,
  sort: string,
  page: number,
  size = 10,
): Promise<JobPage> {
  const params = new URLSearchParams({
    sort,
    page: String(page),
    size: String(size),
    status: filters.status,
  });

  const textFilters: [keyof JobSearchFilters, string][] = [
    ["keyword", "keyword"],
    ["title", "title"],
    ["company", "company"],
    ["location", "location"],
    ["employmentType", "employmentType"],
    ["workMode", "workMode"],
    ["experienceLevel", "experienceLevel"],
    ["minSalary", "minSalary"],
    ["maxSalary", "maxSalary"],
    ["salaryCurrency", "salaryCurrency"],
    ["postedAfter", "postedAfter"],
    ["postedBefore", "postedBefore"],
    ["source", "source"],
  ];
  textFilters.forEach(([key, parameter]) => {
    const value = filters[key];
    if (typeof value === "string" && value.trim()) {
      params.set(parameter, value.trim());
    }
  });
  filters.skills.forEach((skill) => params.append("skills", skill));

  return apiRequest<JobPage>(`/api/jobs?${params.toString()}`);
}

export function getJobFilterOptions(): Promise<JobFilterOptions> {
  return apiRequest<JobFilterOptions>("/api/jobs/filters");
}

export function getRecentJobs(limit = 6): Promise<JobSummary[]> {
  return apiRequest<JobSummary[]>(`/api/jobs/recent?limit=${limit}`);
}

export function getSavedJobs(page = 0, size = 20): Promise<JobPage> {
  return apiRequest<JobPage>(`/api/jobs/saved?page=${page}&size=${size}`);
}

export function getRecommendations(page = 0, size = 20): Promise<RecommendationPage> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  return apiRequest<RecommendationPage>(`/api/v1/recommendations?${params.toString()}`);
}

export function getJobDetails(jobId: string): Promise<JobDetails> {
  return apiRequest<JobDetails>(`/api/jobs/${encodeURIComponent(jobId)}`);
}

export function setJobSaved(jobId: string, saved: boolean): Promise<void> {
  const method = saved ? "PUT" : "DELETE";
  return apiRequest<void>(`/api/jobs/${encodeURIComponent(jobId)}/saved`, { method });
}

export function submitJobLink(request: SubmitJobLinkRequest): Promise<JobLinkSubmission> {
  return apiRequest<JobLinkSubmission>("/api/v1/jobs/submit-link", {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function submitJobDetails(
  submissionId: string,
  request: SubmitJobDetailsRequest,
): Promise<JobLinkSubmission> {
  return apiRequest<JobLinkSubmission>(
    `/api/v1/jobs/submit-link/${encodeURIComponent(submissionId)}/details`,
    {
      method: "POST",
      body: JSON.stringify(request),
    },
  );
}
