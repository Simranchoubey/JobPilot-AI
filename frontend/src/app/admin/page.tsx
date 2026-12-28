"use client";

import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { DataTable, type TableColumn } from "@/components/ui/data-table";
import { ErrorState, LoadingState } from "@/components/ui/states";
import {
  createAdminSource,
  deleteAdminSource,
  getAdminApiErrors,
  getAdminDashboard,
  getAdminIngestionLogs,
  markJobForReview,
  triggerAllIngestions,
  triggerSourceIngestion,
  updateSourceEnabled,
  type AdminApiError,
  type AdminDashboard,
  type AdminIngestionLog,
  type AdminSourceHealth,
} from "@/features/admin/admin-api";
import { ApiError, apiRequest } from "@/lib/api-client";

interface AdminCheckResponse {
  status: string;
  role: string;
  email: string;
}

interface JobRiskSignal {
  code: string;
  category: string;
  severity: string;
  description: string;
  evidence: string;
  source: string;
}

interface JobRiskAssessment {
  assessmentId: string;
  jobId: string;
  title: string;
  companyName: string;
  applicationUrl: string;
  riskScore: number;
  riskLevel: "LOW" | "MEDIUM" | "HIGH" | "NEEDS_REVIEW";
  signals: JobRiskSignal[];
  evidence: string[];
  recommendedAction: string;
  verificationStatus: "VERIFIED" | "NOT_VERIFIED" | "UNAVAILABLE";
  reviewStatus: "UNREVIEWED" | "CONFIRMED_SAFE" | "CONFIRMED_SUSPICIOUS" | "DISMISSED";
  notes: string | null;
  assessedAt: string;
}

interface UnassessedJob {
  jobId: string;
  title: string;
  companyName: string;
  applicationUrl: string;
}

type AdminOperation =
  | { kind: "toggle"; source: AdminSourceHealth }
  | { kind: "ingest"; source: AdminSourceHealth };

export default function AdminDashboardPage() {
  const [adminCheck, setAdminCheck] = useState<AdminCheckResponse | null>(null);
  const [checkError, setCheckError] = useState<string | null>(null);
  const [checking, setChecking] = useState(true);
  const [dashboard, setDashboard] = useState<AdminDashboard | null>(null);
  const [dashboardError, setDashboardError] = useState<string | null>(null);
  const [dashboardLoading, setDashboardLoading] = useState(false);
  const [riskAssessments, setRiskAssessments] = useState<JobRiskAssessment[]>([]);
  const [unassessedJobs, setUnassessedJobs] = useState<UnassessedJob[]>([]);
  const [riskError, setRiskError] = useState<string | null>(null);
  const [riskLoading, setRiskLoading] = useState(false);
  const [riskActionId, setRiskActionId] = useState<string | null>(null);
  const [reviewNotes, setReviewNotes] = useState<Record<string, string>>({});
  const [reviewReasons, setReviewReasons] = useState<Record<string, string>>({});
  const [pendingOperation, setPendingOperation] = useState<AdminOperation | null>(null);
  const [operationError, setOperationError] = useState<string | null>(null);
  const [newCompanyName, setNewCompanyName] = useState("");
  const [newSourceType, setNewSourceType] = useState("GREENHOUSE");
  const [newBoardIdentifier, setNewBoardIdentifier] = useState("");
  const [newBaseUrl, setNewBaseUrl] = useState("");
  const [newCountry, setNewCountry] = useState("");
  const [creatingSource, setCreatingSource] = useState(false);
  const [syncingAll, setSyncingAll] = useState(false);
  const [sourceFeedback, setSourceFeedback] = useState<string | null>(null);
  const [operationMessage, setOperationMessage] = useState<string | null>(null);
  const [operationBusy, setOperationBusy] = useState(false);
  const [showAllLogs, setShowAllLogs] = useState(false);
  const [ingestionLogs, setIngestionLogs] = useState<AdminIngestionLog[]>([]);
  const [loadingLogs, setLoadingLogs] = useState(false);
  const [showAllErrors, setShowAllErrors] = useState(false);
  const [apiErrors, setApiErrors] = useState<AdminApiError[]>([]);
  const [loadingErrors, setLoadingErrors] = useState(false);

  const verifyAdmin = useCallback(async () => {
    setChecking(true);
    setCheckError(null);
    try {
      setAdminCheck(await apiRequest<AdminCheckResponse>("/api/admin/access-check"));
    } catch (error) {
      setAdminCheck(null);
      setCheckError(
        error instanceof ApiError
          ? error.message
          : "Unable to verify administrator access with the backend.",
      );
    } finally {
      setChecking(false);
    }
  }, []);

  const refreshDashboard = useCallback(async () => {
    setDashboardLoading(true);
    setDashboardError(null);
    setDashboard(null);
    setShowAllLogs(false);
    setShowAllErrors(false);
    try {
      const current = await getAdminDashboard();
      setDashboard(current);
      setIngestionLogs(current.recentIngestion);
      setApiErrors(current.recentApiErrors);
    } catch (error) {
      setDashboardError(
        error instanceof ApiError
          ? error.message
          : "Live administrator metrics could not be loaded.",
      );
    } finally {
      setDashboardLoading(false);
    }
  }, []);

  const loadRiskWorkflow = useCallback(async () => {
    setRiskLoading(true);
    setRiskError(null);
    try {
      const [assessments, pendingJobs] = await Promise.all([
        apiRequest<JobRiskAssessment[]>("/api/admin/job-risk-assessments"),
        apiRequest<UnassessedJob[]>("/api/admin/job-risk-assessments/unassessed-jobs"),
      ]);
      setRiskAssessments(assessments);
      setUnassessedJobs(pendingJobs);
    } catch (error) {
      setRiskError(
        error instanceof ApiError ? error.message : "Unable to load job risk reviews.",
      );
    } finally {
      setRiskLoading(false);
    }
  }, []);

  useEffect(() => {
    void verifyAdmin();
  }, [verifyAdmin]);

  useEffect(() => {
    if (!adminCheck) return;
    void refreshDashboard();
    void loadRiskWorkflow();
  }, [adminCheck, loadRiskWorkflow, refreshDashboard]);

  async function loadAllIngestionLogs() {
    setLoadingLogs(true);
    setOperationError(null);
    try {
      setIngestionLogs(await getAdminIngestionLogs());
      setShowAllLogs(true);
    } catch (error) {
      setOperationError(
        error instanceof ApiError ? error.message : "Ingestion logs could not be loaded.",
      );
    } finally {
      setLoadingLogs(false);
    }
  }

  async function loadAllApiErrors() {
    setLoadingErrors(true);
    setOperationError(null);
    try {
      setApiErrors(await getAdminApiErrors());
      setShowAllErrors(true);
    } catch (error) {
      setOperationError(
        error instanceof ApiError ? error.message : "API error records could not be loaded.",
      );
    } finally {
      setLoadingErrors(false);
    }
  }

  async function confirmOperation() {
    if (!pendingOperation) return;
    setOperationBusy(true);
    setOperationError(null);
    setOperationMessage(null);
    try {
      if (pendingOperation.kind === "toggle") {
        await updateSourceEnabled(
          pendingOperation.source.id,
          !pendingOperation.source.enabled,
        );
        setOperationMessage(
          `${pendingOperation.source.name} ${pendingOperation.source.enabled ? "disabled" : "enabled"}.`,
        );
      } else {
        const run = await triggerSourceIngestion(pendingOperation.source.id);
        setOperationMessage(
          `Ingestion queued for ${pendingOperation.source.name}. Run ID: ${run.logId}`,
        );
      }
      setPendingOperation(null);
      await refreshDashboard();
    } catch (error) {
      setOperationError(
        error instanceof ApiError
          ? error.message
          : "The administrator operation could not be completed.",
      );
    } finally {
      setOperationBusy(false);
    }
  }

  async function assessJob(jobId: string) {
    setRiskActionId(jobId);
    setRiskError(null);
    try {
      await apiRequest<JobRiskAssessment>(
        `/api/admin/job-risk-assessments/${encodeURIComponent(jobId)}/assess`,
        { method: "POST" },
      );
      await Promise.all([loadRiskWorkflow(), refreshDashboard()]);
    } catch (error) {
      setRiskError(error instanceof ApiError ? error.message : "Unable to assess this job.");
    } finally {
      setRiskActionId(null);
    }
  }

  async function reviewAssessment(
    assessmentId: string,
    reviewStatus: "CONFIRMED_SAFE" | "CONFIRMED_SUSPICIOUS" | "DISMISSED",
  ) {
    setRiskActionId(assessmentId);
    setRiskError(null);
    try {
      await apiRequest<JobRiskAssessment>(
        `/api/admin/job-risk-assessments/${encodeURIComponent(assessmentId)}/review`,
        {
          method: "PATCH",
          body: JSON.stringify({
            reviewStatus,
            notes: reviewNotes[assessmentId] ?? "",
          }),
        },
      );
      await Promise.all([loadRiskWorkflow(), refreshDashboard()]);
    } catch (error) {
      setRiskError(
        error instanceof ApiError ? error.message : "Unable to save the review decision.",
      );
    } finally {
      setRiskActionId(null);
    }
  }

  async function flagJobForReview(job: UnassessedJob) {
    const notes = reviewReasons[job.jobId]?.trim();
    if (!notes) {
      setRiskError(`Add a review note for ${job.title} before marking it for review.`);
      return;
    }
    setRiskActionId(job.jobId);
    setRiskError(null);
    try {
      await markJobForReview(job.jobId, notes);
      setReviewReasons((current) => ({ ...current, [job.jobId]: "" }));
      await Promise.all([loadRiskWorkflow(), refreshDashboard()]);
    } catch (error) {
      setRiskError(
        error instanceof ApiError ? error.message : "Unable to mark this job for review.",
      );
    } finally {
      setRiskActionId(null);
    }
  }

  const sourceColumns: TableColumn<AdminSourceHealth>[] = [
    {
      key: "source",
      header: "Source",
      render: (source) => (
        <div>
          <p className="font-medium text-slate-100">{source.name}</p>
          <p className="font-mono text-xs text-slate-400">
            {source.sourceType}{source.boardIdentifier ? ` · ${source.boardIdentifier}` : ""}
          </p>
          {source.requiresCredentials ? (
            <span className="mt-1 inline-block rounded border border-amber-500/30 bg-amber-500/10 px-1.5 py-0.5 text-[10px] font-medium text-amber-200">
              API credentials required
            </span>
          ) : null}
        </div>
      ),
    },
    {
      key: "health",
      header: "Connector health",
      render: (source) => (
        <div>
          <HealthBadge health={source.health} />
          <p className="mt-1 text-xs text-slate-400">
            {source.latestRunStatus ?? "No ingestion run recorded"}
          </p>
          {source.latestErrorSummary ? (
            <p className="mt-1 max-w-xs text-xs text-rose-300">{source.latestErrorSummary}</p>
          ) : null}
        </div>
      ),
    },
    {
      key: "counts",
      header: "Jobs / active / new 24h",
      render: (source) => (
        <span className="font-mono text-xs tabular-nums text-slate-200">
          {source.jobCount} / {source.activeJobCount} / {source.newJobs24Hours}
        </span>
      ),
    },
    {
      key: "synced",
      header: "Last successful sync",
      render: (source) => (
        <span className="text-xs text-slate-400">{formatDate(source.lastSyncedAt)}</span>
      ),
    },
    {
      key: "actions",
      header: "Admin actions",
      className: "text-right",
      render: (source) => (
        <div className="flex flex-wrap justify-end gap-2">
          <button
            type="button"
            onClick={() => setPendingOperation({ kind: "toggle", source })}
            disabled={operationBusy}
            className="rounded-md border border-slate-700 px-2.5 py-1 text-xs font-medium text-slate-200 hover:bg-slate-800 disabled:opacity-50"
          >
            {source.enabled ? "Disable" : "Enable"}
          </button>
          <button
            type="button"
            onClick={() => setPendingOperation({ kind: "ingest", source })}
            disabled={operationBusy || !source.enabled || !source.connectorAvailable}
            title={
              !source.connectorAvailable
                ? "No ingestion connector is registered for this source type."
                : !source.enabled
                  ? "Enable this source before starting ingestion."
                  : undefined
            }
            className="rounded-md border border-sky-500/40 px-2.5 py-1 text-xs font-medium text-sky-200 hover:bg-sky-500/10 disabled:opacity-40"
          >
            Ingest now
          </button>
          <button
            type="button"
            disabled={operationBusy}
            onClick={async () => {
              setOperationError(null);
              setSourceFeedback(null);
              try {
                await deleteAdminSource(source.id);
                setSourceFeedback(`Deleted source ${source.name}.`);
                await refreshDashboard();
              } catch (cause) {
                setOperationError(
                  cause instanceof ApiError ? cause.message : "Could not delete source.",
                );
              }
            }}
            className="rounded-md border border-rose-500/30 px-2.5 py-1 text-xs font-medium text-rose-300 hover:bg-rose-500/10 disabled:opacity-40"
          >
            Delete
          </button>
        </div>
      ),
    },
  ];

  const ingestionColumns: TableColumn<AdminIngestionLog>[] = [
    {
      key: "source",
      header: "Source",
      render: (log) => (
        <div>
          <p className="text-slate-100">{log.sourceName}</p>
          <p className="font-mono text-xs text-slate-400">{log.sourceType}</p>
        </div>
      ),
    },
    {
      key: "trigger",
      header: "Trigger",
      render: (log) => <span className="font-mono text-xs text-slate-300">{log.triggerType}</span>,
    },
    {
      key: "status",
      header: "Status",
      render: (log) => <HealthBadge health={log.status} />,
    },
    {
      key: "counts",
      header: "Fetched / new / dup / errors",
      render: (log) => (
        <span className="font-mono text-xs tabular-nums text-slate-300">
          {log.fetched} / {log.created} / {log.duplicates} / {log.errors}
        </span>
      ),
    },
    {
      key: "started",
      header: "Started",
      render: (log) => (
        <div className="text-xs text-slate-400">
          <p>{formatDate(log.startedAt)}</p>
          {log.errorSummary ? <p className="mt-1 max-w-sm text-rose-300">{log.errorSummary}</p> : null}
        </div>
      ),
    },
  ];

  const apiErrorColumns: TableColumn<AdminApiError>[] = [
    {
      key: "request",
      header: "Request",
      render: (error) => (
        <div>
          <p className="font-mono text-xs text-slate-200">{error.method} {error.path}</p>
          <p className="mt-1 text-xs text-slate-400">{error.userEmail ?? "Unauthenticated request"}</p>
        </div>
      ),
    },
    {
      key: "status",
      header: "HTTP status",
      render: (error) => (
        <span className="font-mono text-sm text-rose-300">{error.statusCode}</span>
      ),
    },
    {
      key: "time",
      header: "Occurred",
      render: (error) => <span className="text-xs text-slate-400">{formatDate(error.occurredAt)}</span>,
    },
  ];

  const auditColumns = [
    {
      key: "action",
      header: "Action",
      render: (action: AdminDashboard["recentAdminActions"][number]) => (
        <div>
          <p className="font-medium text-slate-100">{humanize(action.actionType)}</p>
          <p className="text-xs text-slate-400">
            {action.entityType}{action.entityId ? ` · ${action.entityId}` : ""}
          </p>
        </div>
      ),
    },
    {
      key: "actor",
      header: "Administrator",
      render: (action: AdminDashboard["recentAdminActions"][number]) => (
        <span className="text-xs text-slate-300">{action.actorEmail}</span>
      ),
    },
    {
      key: "time",
      header: "Occurred",
      render: (action: AdminDashboard["recentAdminActions"][number]) => (
        <span className="text-xs text-slate-400">{formatDate(action.occurredAt)}</span>
      ),
    },
  ] satisfies TableColumn<AdminDashboard["recentAdminActions"][number]>[];

  return (
    <AppShell
      title="Admin dashboard"
      subtitle="Live platform, ingestion, and review data from the JobPilot database."
      requiredRole="ADMIN"
      actions={
        <button
          type="button"
          disabled={dashboardLoading || checking || !adminCheck}
          onClick={() => void refreshDashboard()}
          className="rounded-lg border border-slate-700 px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800 disabled:opacity-50"
        >
          {dashboardLoading ? "Refreshing..." : "Refresh"}
        </button>
      }
    >
      <section aria-label="Administrator access">
        {checking ? (
          <LoadingState label="Verifying administrator role..." rows={1} />
        ) : checkError ? (
          <ErrorState message={checkError} onRetry={() => void verifyAdmin()} />
        ) : adminCheck ? (
          <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-200">
            Backend verified this account as an administrator:{" "}
            <span className="font-medium">{adminCheck.email}</span>.
          </div>
        ) : null}
      </section>

      {operationError ? <p role="alert" className="text-sm text-rose-300">{operationError}</p> : null}
      {operationMessage ? <p role="status" className="text-sm text-emerald-300">{operationMessage}</p> : null}

      {dashboardError ? (
        <ErrorState
          title="Live dashboard data unavailable"
          message={dashboardError}
          onRetry={() => void refreshDashboard()}
        />
      ) : dashboardLoading && !dashboard ? (
        <LoadingState label="Loading live platform metrics..." rows={4} />
      ) : dashboard ? (
        <>
          <section aria-label="Platform metrics" className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <MetricCard label="Registered users" value={dashboard.metrics.registeredUsers} detail="Non-deleted accounts" />
            <MetricCard label="Active jobs" value={dashboard.metrics.activeJobs} detail={`${dashboard.metrics.newJobs24Hours} added in the last 24 hours`} />
            <MetricCard label="Duplicate records" value={dashboard.metrics.duplicateRecords} detail="Duplicate listings recorded by ingestion" />
            <MetricCard label="Expired jobs" value={dashboard.metrics.expiredJobs} detail="Current database status" />
            <MetricCard label="Ingestion failures" value={dashboard.metrics.failedIngestionRuns30Days} detail="Failed or partial runs in 30 days" />
            <MetricCard label="Suspicious reports" value={dashboard.metrics.suspiciousReports} detail={`${dashboard.metrics.pendingRiskReviews} await admin review`} />
            <MetricCard label="API errors" value={dashboard.metrics.apiErrors24Hours} detail="HTTP 4xx and 5xx responses in 24 hours" />
            <MetricCard label="Jobs marked for review" value={dashboard.metrics.jobsMarkedForReview} detail="Jobs currently in NEEDS_REVIEW status" />
          </section>

          <section className="grid gap-5 xl:grid-cols-2">
            <DailyIngestionChart activity={dashboard.dailyActivity} />
            <SourceJobsChart sources={dashboard.sources} />
          </section>

          <section aria-label="Platform usage" className="space-y-3">
            <div>
              <h2 className="text-base font-semibold text-white">Platform usage</h2>
              <p className="mt-1 text-xs text-slate-400">Current totals from registered accounts and product records.</p>
            </div>
            <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
              <MetricCard label="Active accounts" value={dashboard.usage.activeUsers} />
              <MetricCard label="New users (30d)" value={dashboard.usage.newUsers30Days} />
              <MetricCard label="Tracked applications" value={dashboard.usage.trackedApplications} />
              <MetricCard label="Saved jobs" value={dashboard.usage.savedJobs} />
              <MetricCard label="Resumes" value={dashboard.usage.resumes} />
            </div>
          </section>

          <section className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="text-base font-semibold text-white">Job source connectors</h2>
                <p className="mt-1 text-xs text-slate-400">Connector health is based on the latest stored ingestion run. No run is shown as unknown.</p>
              </div>
              <button
                type="button"
                disabled={syncingAll}
                onClick={async () => {
                  setSyncingAll(true);
                  setOperationError(null);
                  setSourceFeedback(null);
                  try {
                    const triggered = await triggerAllIngestions();
                    setSourceFeedback(`Triggered synchronization for ${triggered.length} enabled source(s).`);
                    await refreshDashboard();
                  } catch (cause) {
                    setOperationError(
                      cause instanceof ApiError ? cause.message : "Could not trigger synchronization.",
                    );
                  } finally {
                    setSyncingAll(false);
                  }
                }}
                className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500 disabled:opacity-50"
              >
                {syncingAll ? "Syncing..." : "Sync all enabled sources"}
              </button>
            </div>

            {sourceFeedback ? (
              <p className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-200">
                {sourceFeedback}
              </p>
            ) : null}

            <form
              onSubmit={async (event) => {
                event.preventDefault();
                if (!newCompanyName.trim()) {
                  setOperationError("Company name is required.");
                  return;
                }
                setCreatingSource(true);
                setOperationError(null);
                setSourceFeedback(null);
                try {
                  const created = await createAdminSource({
                    companyName: newCompanyName.trim(),
                    sourceType: newSourceType,
                    boardIdentifier: newBoardIdentifier.trim() || undefined,
                    baseUrl: newBaseUrl.trim() || undefined,
                    country: newCountry.trim() || undefined,
                    enabled: true,
                    syncIntervalMinutes: 60,
                  });
                  setNewCompanyName("");
                  setNewBoardIdentifier("");
                  setNewBaseUrl("");
                  setNewCountry("");
                  setSourceFeedback(`Added source ${created.name} (${created.sourceType}).`);
                  await refreshDashboard();
                } catch (cause) {
                  setOperationError(
                    cause instanceof ApiError ? cause.message : "Could not create job source.",
                  );
                } finally {
                  setCreatingSource(false);
                }
              }}
              className="grid gap-3 rounded-xl border border-slate-800 bg-[#0f172a] p-4 sm:grid-cols-2 lg:grid-cols-6"
            >
              <input
                type="text"
                value={newCompanyName}
                onChange={(e) => setNewCompanyName(e.target.value)}
                placeholder="Company name (e.g. Stripe)"
                className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs text-slate-100 placeholder-slate-500"
              />
              <select
                value={newSourceType}
                onChange={(e) => setNewSourceType(e.target.value)}
                className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs text-slate-100"
              >
                <option value="GREENHOUSE">GREENHOUSE</option>
                <option value="LEVER">LEVER</option>
                <option value="ASHBY">ASHBY</option>
                <option value="WORKDAY">WORKDAY</option>
                <option value="SMARTRECRUITERS">SMARTRECRUITERS</option>
                <option value="PERSONIO">PERSONIO</option>
                <option value="PINPOINT">PINPOINT</option>
                <option value="RECRUITEE">RECRUITEE</option>
                <option value="WORKABLE">WORKABLE</option>
                <option value="TEAMTAILOR">TEAMTAILOR (API Key Required)</option>
                <option value="LINKEDIN">LINKEDIN (API Key Required)</option>
              </select>
              <input
                type="text"
                value={newBoardIdentifier}
                onChange={(e) => setNewBoardIdentifier(e.target.value)}
                placeholder="Board token / tenant/site"
                className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs text-slate-100 placeholder-slate-500"
              />
              <input
                type="url"
                value={newBaseUrl}
                onChange={(e) => setNewBaseUrl(e.target.value)}
                placeholder="Career site URL (optional)"
                className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs text-slate-100 placeholder-slate-500"
              />
              <input
                type="text"
                value={newCountry}
                onChange={(e) => setNewCountry(e.target.value)}
                placeholder="Country (optional)"
                className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs text-slate-100 placeholder-slate-500"
              />
              <button
                type="submit"
                disabled={creatingSource}
                className="rounded-lg border border-slate-600 bg-slate-800 px-3 py-2 text-xs font-medium text-white hover:bg-slate-700 disabled:opacity-50"
              >
                {creatingSource ? "Adding..." : "Add source"}
              </button>
            </form>

            <DataTable
              caption="Database job source connectors"
              columns={sourceColumns}
              rows={dashboard.sources}
              emptyMessage="No job sources are configured in the database."
            />
          </section>

          <section className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="text-base font-semibold text-white">Recent ingestion activity</h2>
                <p className="mt-1 text-xs text-slate-400">Stored connector runs, including their created, duplicate, and error counts.</p>
              </div>
              {showAllLogs ? (
                <button
                  type="button"
                  onClick={() => {
                    setShowAllLogs(false);
                    setIngestionLogs(dashboard.recentIngestion);
                  }}
                  className="text-xs font-medium text-sky-300 hover:text-sky-200"
                >
                  Show recent
                </button>
              ) : (
                <button
                  type="button"
                  disabled={loadingLogs}
                  onClick={() => void loadAllIngestionLogs()}
                  className="text-xs font-medium text-sky-300 hover:text-sky-200 disabled:opacity-50"
                >
                  {loadingLogs ? "Loading..." : "Load up to 100 logs"}
                </button>
              )}
            </div>
            <DataTable
              caption="Recent database ingestion activity"
              columns={ingestionColumns}
              rows={ingestionLogs}
              emptyMessage="No ingestion runs have been recorded."
            />
          </section>

          <section className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="text-base font-semibold text-white">API errors</h2>
                <p className="mt-1 text-xs text-slate-400">HTTP error responses recorded by the backend. Request bodies are not stored.</p>
              </div>
              {showAllErrors ? (
                <button
                  type="button"
                  onClick={() => {
                    setShowAllErrors(false);
                    setApiErrors(dashboard.recentApiErrors);
                  }}
                  className="text-xs font-medium text-sky-300 hover:text-sky-200"
                >
                  Show recent
                </button>
              ) : (
                <button
                  type="button"
                  disabled={loadingErrors}
                  onClick={() => void loadAllApiErrors()}
                  className="text-xs font-medium text-sky-300 hover:text-sky-200 disabled:opacity-50"
                >
                  {loadingErrors ? "Loading..." : "Load up to 100 errors"}
                </button>
              )}
            </div>
            <DataTable
              caption="Recorded backend API errors"
              columns={apiErrorColumns}
              rows={apiErrors}
              emptyMessage="No API errors have been recorded."
            />
          </section>

          <section className="space-y-3">
            <h2 className="text-base font-semibold text-white">Recent administrator actions</h2>
            <DataTable
              caption="Recent administrator audit log"
              columns={auditColumns}
              rows={dashboard.recentAdminActions}
              emptyMessage="No sensitive administrator actions have been recorded."
            />
          </section>
        </>
      ) : null}

      <section className="space-y-4" aria-label="Suspicious job review">
        <div>
          <h2 className="text-base font-semibold text-white">Suspicious job review</h2>
          <p className="mt-1 text-sm text-slate-400">
            Risk signals prioritize human checks. They do not prove that a company is fraudulent.
          </p>
        </div>
        {riskError ? <ErrorState message={riskError} onRetry={() => void loadRiskWorkflow()} /> : null}
        {riskLoading ? (
          <LoadingState label="Loading suspicious job reports..." rows={2} />
        ) : (
          <>
            <div className="space-y-3">
              <h3 className="text-sm font-medium text-slate-200">
                Awaiting human decision ({riskAssessments.length})
              </h3>
              {riskAssessments.length === 0 ? (
                <p className="rounded-lg border border-slate-800 px-4 py-3 text-sm text-slate-400">
                  No assessed jobs are waiting for review.
                </p>
              ) : (
                riskAssessments.map((assessment) => (
                  <article
                    key={assessment.assessmentId}
                    className="space-y-4 rounded-xl border border-slate-800 bg-[#0f172a] p-5"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div>
                        <h4 className="font-medium text-white">{assessment.title} · {assessment.companyName}</h4>
                        <a
                          href={assessment.applicationUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="mt-1 block break-all text-xs text-sky-300 underline"
                        >
                          {assessment.applicationUrl}
                        </a>
                      </div>
                      <p className="text-sm text-slate-200">{assessment.riskLevel} · {assessment.riskScore}/100</p>
                    </div>
                    <p className="text-sm text-slate-300">{assessment.recommendedAction}</p>
                    <p className="text-xs text-slate-400">
                      Company verification: {assessment.verificationStatus}. Assessed {formatDate(assessment.assessedAt)}.
                    </p>
                    {assessment.signals.length ? (
                      <ul className="space-y-2">
                        {assessment.signals.map((signal, index) => (
                          <li key={`${signal.code}-${index}`} className="rounded-lg border border-slate-700 p-3 text-sm">
                            <p className="text-slate-200">
                              {signal.description} <span className="text-xs text-slate-400">({signal.severity}, {signal.source})</span>
                            </p>
                            <blockquote className="mt-1 border-l-2 border-slate-600 pl-2 text-xs text-slate-400">
                              {signal.evidence}
                            </blockquote>
                          </li>
                        ))}
                      </ul>
                    ) : (
                      <p className="text-sm text-slate-400">No suspicious signals found. Identity verification may still be unavailable.</p>
                    )}
                    <label className="block text-xs text-slate-400">
                      Review notes
                      <textarea
                        value={reviewNotes[assessment.assessmentId] ?? ""}
                        onChange={(event) => setReviewNotes((current) => ({
                          ...current,
                          [assessment.assessmentId]: event.target.value,
                        }))}
                        maxLength={4000}
                        rows={2}
                        className="mt-1 w-full rounded-md border border-slate-700 bg-slate-900 p-2 text-sm text-slate-100"
                      />
                    </label>
                    <div className="flex flex-wrap gap-2">
                      {([
                        ["CONFIRMED_SAFE", "Confirm safe"],
                        ["CONFIRMED_SUSPICIOUS", "Confirm suspicious"],
                        ["DISMISSED", "Dismiss"],
                      ] as const).map(([reviewStatus, label]) => (
                        <button
                          key={reviewStatus}
                          type="button"
                          disabled={riskActionId === assessment.assessmentId}
                          onClick={() => void reviewAssessment(assessment.assessmentId, reviewStatus)}
                          className="rounded-md border border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-slate-800 disabled:opacity-50"
                        >
                          {label}
                        </button>
                      ))}
                    </div>
                  </article>
                ))
              )}
            </div>
            <div className="space-y-3">
              <h3 className="text-sm font-medium text-slate-200">Active jobs not yet assessed ({unassessedJobs.length})</h3>
              {unassessedJobs.map((job) => (
                <article key={job.jobId} className="space-y-3 rounded-lg border border-slate-800 px-4 py-3">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <p className="text-sm text-slate-100">{job.title} · {job.companyName}</p>
                      <p className="mt-1 break-all text-xs text-slate-400">{job.applicationUrl}</p>
                    </div>
                    <button
                      type="button"
                      disabled={riskActionId === job.jobId}
                      onClick={() => void assessJob(job.jobId)}
                      className="rounded-md border border-sky-500/40 px-3 py-1.5 text-xs font-medium text-sky-200 hover:bg-sky-500/10 disabled:opacity-50"
                    >
                      {riskActionId === job.jobId ? "Assessing..." : "Assess"}
                    </button>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <label className="sr-only" htmlFor={`review-reason-${job.jobId}`}>Reason to mark {job.title} for review</label>
                    <input
                      id={`review-reason-${job.jobId}`}
                      value={reviewReasons[job.jobId] ?? ""}
                      onChange={(event) => setReviewReasons((current) => ({
                        ...current,
                        [job.jobId]: event.target.value,
                      }))}
                      maxLength={4000}
                      placeholder="Why should this job be reviewed?"
                      className="min-w-60 flex-1 rounded-md border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-100"
                    />
                    <button
                      type="button"
                      disabled={riskActionId === job.jobId}
                      onClick={() => void flagJobForReview(job)}
                      className="rounded-md border border-amber-500/40 px-3 py-1.5 text-xs font-medium text-amber-200 hover:bg-amber-500/10 disabled:opacity-50"
                    >
                      Mark for review
                    </button>
                  </div>
                </article>
              ))}
              {unassessedJobs.length === 0 ? (
                <p className="rounded-lg border border-slate-800 px-4 py-3 text-sm text-slate-400">No active jobs are waiting for assessment.</p>
              ) : null}
            </div>
          </>
        )}
      </section>

      <ConfirmDialog
        open={Boolean(pendingOperation)}
        title={
          pendingOperation?.kind === "ingest"
            ? "Start source ingestion?"
            : `${pendingOperation?.source.enabled ? "Disable" : "Enable"} this source?`
        }
        description={
          pendingOperation?.kind === "ingest"
            ? `Start an ingestion run for ${pendingOperation.source.name}? The run will be recorded in the ingestion log.`
            : `Change the database enabled state for ${pendingOperation?.source.name ?? "this source"}?`
        }
        confirmLabel={pendingOperation?.kind === "ingest" ? "Start ingestion" : "Confirm"}
        onCancel={() => setPendingOperation(null)}
        onConfirm={() => void confirmOperation()}
      />
    </AppShell>
  );
}

function MetricCard({
  label,
  value,
  detail,
}: {
  label: string;
  value: number;
  detail?: string;
}) {
  return (
    <article className="rounded-xl border border-slate-800 bg-[#0f172a] p-4">
      <p className="text-xs text-slate-400">{label}</p>
      <p className="mt-2 text-2xl font-semibold text-white tabular-nums">{value.toLocaleString()}</p>
      {detail ? <p className="mt-1 text-xs text-slate-500">{detail}</p> : null}
    </article>
  );
}

function HealthBadge({ health }: { health: string }) {
  const color =
    health === "HEALTHY" || health === "SUCCEEDED"
      ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-300"
      : health === "RUNNING" || health === "STARTED"
        ? "border-sky-500/30 bg-sky-500/10 text-sky-300"
        : health === "DEGRADED" || health === "PARTIAL"
          ? "border-amber-500/30 bg-amber-500/10 text-amber-300"
          : health === "FAILED"
            ? "border-rose-500/30 bg-rose-500/10 text-rose-300"
            : "border-slate-700 bg-slate-800 text-slate-300";
  return <span className={`inline-flex rounded-full border px-2.5 py-0.5 text-xs font-medium ${color}`}>{health}</span>;
}

function DailyIngestionChart({
  activity,
}: {
  activity: AdminDashboard["dailyActivity"];
}) {
  const maxCreated = Math.max(...activity.map((day) => day.created), 0);
  return (
    <section
      role="img"
      aria-label="Daily new jobs from ingestion logs over the last 14 days"
      className="rounded-xl border border-slate-800 bg-[#0f172a] p-5"
    >
      <h2 className="text-base font-semibold text-white">New jobs collected by day</h2>
      <p className="mt-1 text-xs text-slate-400">Created-job counts from stored ingestion runs, last 14 days (UTC).</p>
      {maxCreated === 0 ? (
        <p className="mt-5 text-sm text-slate-400">No jobs were recorded as created in this period.</p>
      ) : null}
      <div className="mt-5 flex h-36 items-end gap-1.5">
        {activity.map((day) => {
          const height = maxCreated === 0 ? 2 : Math.max(3, (day.created / maxCreated) * 112);
          return (
            <div key={day.day} className="flex min-w-0 flex-1 flex-col items-center justify-end">
              <span className="mb-1 text-[9px] tabular-nums text-slate-400">{day.created || ""}</span>
              <div
                title={`${day.day}: ${day.created} created, ${day.duplicates} duplicates, ${day.errors} errors`}
                className="w-full rounded-t bg-sky-500/80"
                style={{ height: `${height}px` }}
              />
              <span className="mt-2 text-[9px] text-slate-500">{day.day.slice(5)}</span>
            </div>
          );
        })}
      </div>
    </section>
  );
}

function SourceJobsChart({
  sources,
}: {
  sources: AdminDashboard["sources"];
}) {
  const maxJobs = Math.max(...sources.map((source) => source.jobCount), 0);
  return (
    <section
      role="img"
      aria-label="Jobs collected by configured source"
      className="rounded-xl border border-slate-800 bg-[#0f172a] p-5"
    >
      <h2 className="text-base font-semibold text-white">Jobs collected by source</h2>
      <p className="mt-1 text-xs text-slate-400">Distinct canonical jobs linked to each configured source.</p>
      {sources.length === 0 ? <p className="mt-5 text-sm text-slate-400">No sources are configured.</p> : null}
      <ul className="mt-5 space-y-3">
        {sources.map((source) => (
          <li key={source.id} className="grid grid-cols-[minmax(6rem,9rem)_1fr_3rem] items-center gap-3">
            <span className="truncate text-xs text-slate-300" title={source.name}>{source.name}</span>
            <div className="h-2 overflow-hidden rounded-full bg-slate-800">
              <div
                className="h-full rounded-full bg-indigo-400"
                style={{ width: `${maxJobs === 0 ? 0 : (source.jobCount / maxJobs) * 100}%` }}
              />
            </div>
            <span className="text-right font-mono text-xs tabular-nums text-slate-300">{source.jobCount}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}

function formatDate(value: string | null) {
  if (!value) return "Not recorded";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Not recorded"
    : new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(date);
}

function humanize(value: string) {
  return value.toLowerCase().replaceAll("_", " ");
}
