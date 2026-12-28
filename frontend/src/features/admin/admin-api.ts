import { apiRequest } from "@/lib/api-client";

export interface AdminMetrics {
  registeredUsers: number;
  activeJobs: number;
  newJobs24Hours: number;
  duplicateRecords: number;
  expiredJobs: number;
  failedIngestionRuns30Days: number;
  suspiciousReports: number;
  pendingRiskReviews: number;
  apiErrors24Hours: number;
  jobsMarkedForReview: number;
}

export interface PlatformUsage {
  activeUsers: number;
  trackedApplications: number;
  savedJobs: number;
  resumes: number;
  newUsers30Days: number;
}

export interface AdminSourceHealth {
  id: string;
  code: string;
  name: string;
  sourceType: string;
  boardIdentifier: string | null;
  enabled: boolean;
  connectorAvailable: boolean;
  jobCount: number;
  activeJobCount: number;
  newJobs24Hours: number;
  lastSyncedAt: string | null;
  latestRunAt: string | null;
  latestRunStatus: "STARTED" | "SUCCEEDED" | "PARTIAL" | "FAILED" | null;
  health: "PAUSED" | "RUNNING" | "HEALTHY" | "DEGRADED" | "UNKNOWN";
  latestErrorSummary: string | null;
  requiresCredentials?: boolean;
}

export interface DailyIngestionActivity {
  day: string;
  fetched: number;
  created: number;
  duplicates: number;
  errors: number;
}

export interface AdminIngestionLog {
  id: string;
  sourceName: string;
  sourceType: string;
  boardIdentifier: string | null;
  triggerType: string;
  status: "STARTED" | "SUCCEEDED" | "PARTIAL" | "FAILED";
  fetched: number;
  created: number;
  updated: number;
  duplicates: number;
  reviewRequired: number;
  errors: number;
  errorSummary: string | null;
  startedAt: string;
  finishedAt: string | null;
}

export interface AdminApiError {
  id: string;
  method: string;
  path: string;
  statusCode: number;
  occurredAt: string;
  userEmail: string | null;
}

export interface AdminAction {
  id: string;
  actorEmail: string;
  actionType: string;
  entityType: string;
  entityId: string | null;
  occurredAt: string;
}

export interface AdminDashboard {
  metrics: AdminMetrics;
  usage: PlatformUsage;
  sources: AdminSourceHealth[];
  dailyActivity: DailyIngestionActivity[];
  recentIngestion: AdminIngestionLog[];
  recentApiErrors: AdminApiError[];
  recentAdminActions: AdminAction[];
}

export interface AdminJobReview {
  jobId: string;
  title: string;
  companyName: string;
  status: string;
}

export interface IngestionTriggered {
  logId: string;
  status: string;
}

export function getAdminDashboard(): Promise<AdminDashboard> {
  return apiRequest<AdminDashboard>("/api/admin/dashboard");
}

export function getAdminIngestionLogs(limit = 100): Promise<AdminIngestionLog[]> {
  return apiRequest<AdminIngestionLog[]>(`/api/admin/ingestion-logs?limit=${limit}`);
}

export function getAdminApiErrors(limit = 100): Promise<AdminApiError[]> {
  return apiRequest<AdminApiError[]>(`/api/admin/api-errors?limit=${limit}`);
}

export function updateSourceEnabled(
  sourceId: string,
  enabled: boolean,
): Promise<{ sourceId: string; enabled: boolean }> {
  return apiRequest(`/api/admin/sources/${encodeURIComponent(sourceId)}`, {
    method: "PATCH",
    body: JSON.stringify({ enabled }),
  });
}

export function triggerSourceIngestion(sourceId: string): Promise<IngestionTriggered> {
  return apiRequest(
    `/api/admin/sources/${encodeURIComponent(sourceId)}/ingestions`,
    { method: "POST" },
  );
}

export function markJobForReview(
  jobId: string,
  notes: string,
): Promise<AdminJobReview> {
  return apiRequest(
    `/api/admin/jobs/${encodeURIComponent(jobId)}/mark-for-review`,
    {
      method: "POST",
      body: JSON.stringify({ notes }),
    },
  );
}

export interface UpsertAdminSourceInput {
  companyName: string;
  sourceType: string;
  boardIdentifier?: string;
  baseUrl?: string;
  country?: string;
  enabled?: boolean;
  syncIntervalMinutes?: number;
}

export function createAdminSource(
  input: UpsertAdminSourceInput,
): Promise<AdminSourceHealth> {
  return apiRequest<AdminSourceHealth>("/api/admin/sources", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export function deleteAdminSource(sourceId: string): Promise<void> {
  return apiRequest<void>(`/api/admin/sources/${encodeURIComponent(sourceId)}`, {
    method: "DELETE",
  });
}

export function triggerAllIngestions(): Promise<IngestionTriggered[]> {
  return apiRequest<IngestionTriggered[]>("/api/admin/ingestions/trigger-all", {
    method: "POST",
  });
}
