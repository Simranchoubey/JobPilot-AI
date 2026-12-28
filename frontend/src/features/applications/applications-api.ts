import { apiRequest } from "@/lib/api-client";

export const APPLICATION_STATUSES = [
  "SAVED",
  "APPLIED",
  "ASSESSMENT",
  "INTERVIEW",
  "OFFER",
  "REJECTED",
  "WITHDRAWN",
  "EXPIRED",
] as const;

export type ApplicationStatus = (typeof APPLICATION_STATUSES)[number];

export interface ApplicationHistoryEvent {
  id: string;
  eventType: string;
  fromStatus: string | null;
  toStatus: string | null;
  occurredAt: string;
  details: Record<string, unknown>;
}

export interface TrackedApplication {
  id: string;
  jobId: string;
  jobTitle: string;
  companyName: string;
  applicationUrl: string;
  status: ApplicationStatus;
  appliedAt: string | null;
  followUpAt: string | null;
  assessmentDeadline: string | null;
  interviewAt: string | null;
  notes: string | null;
  outcomeNotes: string | null;
  outcomeAt: string | null;
  createdAt: string;
  updatedAt: string;
  history: ApplicationHistoryEvent[];
}

export interface ApplicationAnalytics {
  total: number;
  active: number;
  interview: number;
  offers: number;
  rejections: number;
  offerRate: number;
  byStatus: Record<ApplicationStatus, number>;
}

export interface CreateApplicationInput {
  jobId: string;
  status?: ApplicationStatus;
  submissionConfirmed?: boolean;
}

export interface UpdateApplicationInput {
  status?: ApplicationStatus;
  submissionConfirmed?: boolean;
  appliedAt?: string;
  followUpAt?: string;
  clearFollowUpAt?: boolean;
  assessmentDeadline?: string;
  clearAssessmentDeadline?: boolean;
  interviewAt?: string;
  clearInterviewAt?: boolean;
  notes?: string;
  outcomeNotes?: string;
  clearOutcomeNotes?: boolean;
}

export function getApplications(): Promise<TrackedApplication[]> {
  return apiRequest<TrackedApplication[]>("/api/applications");
}

export function getApplication(applicationId: string): Promise<TrackedApplication> {
  return apiRequest<TrackedApplication>(
    `/api/applications/${encodeURIComponent(applicationId)}`,
  );
}

export function getApplicationHistory(applicationId: string): Promise<ApplicationHistoryEvent[]> {
  return apiRequest<ApplicationHistoryEvent[]>(
    `/api/applications/${encodeURIComponent(applicationId)}/history`,
  );
}

export function getApplicationAnalytics(): Promise<ApplicationAnalytics> {
  return apiRequest<ApplicationAnalytics>("/api/applications/analytics");
}

export function createApplication(
  input: CreateApplicationInput,
): Promise<TrackedApplication> {
  return apiRequest<TrackedApplication>("/api/applications", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function updateApplication(
  applicationId: string,
  input: UpdateApplicationInput,
): Promise<TrackedApplication> {
  return apiRequest<TrackedApplication>(
    `/api/applications/${encodeURIComponent(applicationId)}`,
    {
      method: "PATCH",
      body: JSON.stringify(input),
    },
  );
}
