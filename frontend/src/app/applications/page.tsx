"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { ApplicationStatusBadge } from "@/components/ui/application-status-badge";
import { DataTable, type TableColumn } from "@/components/ui/data-table";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import {
  APPLICATION_STATUSES,
  getApplicationAnalytics,
  getApplications,
  type ApplicationAnalytics,
  type ApplicationStatus,
  type TrackedApplication,
} from "@/features/applications/applications-api";
import { ApiError } from "@/lib/api-client";

type StatusFilter = "ALL" | ApplicationStatus;
type TrackerView = "LIST" | "KANBAN";

export default function ApplicationsPage() {
  const [applications, setApplications] = useState<TrackedApplication[]>([]);
  const [analytics, setAnalytics] = useState<ApplicationAnalytics | null>(null);
  const [statusFilter, setStatusFilter] = useState<StatusFilter>("ALL");
  const [trackerView, setTrackerView] = useState<TrackerView>("LIST");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [retry, setRetry] = useState(0);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [records, summary] = await Promise.all([
        getApplications(),
        getApplicationAnalytics(),
      ]);
      setApplications(records);
      setAnalytics(summary);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : "Application records could not be loaded.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load, retry]);

  const filtered = useMemo(
    () => statusFilter === "ALL"
      ? applications
      : applications.filter((application) => application.status === statusFilter),
    [applications, statusFilter],
  );

  const columns: TableColumn<TrackedApplication>[] = [
    {
      key: "role",
      header: "Role & company",
      render: (application) => (
        <div>
          <Link
            href={`/applications/${application.id}`}
            className="font-medium text-slate-100 hover:text-blue-300"
          >
            {application.jobTitle}
          </Link>
          <p className="text-xs text-slate-400">{application.companyName}</p>
        </div>
      ),
    },
    {
      key: "status",
      header: "Stage",
      render: (application) => (
        <ApplicationStatusBadge status={application.status} />
      ),
    },
    {
      key: "dates",
      header: "Important dates",
      render: (application) => (
        <div className="space-y-1 text-xs text-slate-300">
          <p>Applied: {formatDate(application.appliedAt)}</p>
          <p>Interview: {formatDate(application.interviewAt)}</p>
          <p>Assessment due: {formatDate(application.assessmentDeadline)}</p>
        </div>
      ),
    },
    {
      key: "followUp",
      header: "Follow-up",
      render: (application) => (
        <span className="text-xs text-slate-300">
          {formatDate(application.followUpAt)}
        </span>
      ),
    },
    {
      key: "notes",
      header: "Notes",
      render: (application) => (
        <p
          className="max-w-xs truncate text-xs text-slate-400"
          title={application.notes ?? ""}
        >
          {application.notes || "No notes"}
        </p>
      ),
    },
    {
      key: "details",
      header: "Details",
      className: "text-right",
      render: (application) => (
        <Link
          href={`/applications/${application.id}`}
          className="text-xs font-medium text-blue-300 hover:text-blue-200"
        >
          Open tracker
        </Link>
      ),
    },
  ];

  return (
    <AppShell
      title="Application tracker"
      subtitle="Track each stage and record dates after you update the employer's application site."
      showMockBanner={false}
      actions={
        <Link
          href="/jobs"
          className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500 sm:text-sm"
        >
          Find jobs
        </Link>
      }
    >
      {error ? (
        <ErrorState
          title="Could not load applications"
          message={error}
          onRetry={() => setRetry((value) => value + 1)}
        />
      ) : null}

      {loading ? (
        <LoadingState label="Loading applications..." rows={2} />
      ) : (
        <>
          {analytics ? <AnalyticsCards analytics={analytics} /> : null}

          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap gap-2" role="tablist" aria-label="Filter by application status">
              <StatusTab
                active={statusFilter === "ALL"}
                label={`All (${applications.length})`}
                onClick={() => setStatusFilter("ALL")}
              />
              {APPLICATION_STATUSES.map((status) => (
                <StatusTab
                  key={status}
                  active={statusFilter === status}
                  label={`${statusLabel(status)} (${analytics?.byStatus[status] ?? 0})`}
                  onClick={() => setStatusFilter(status)}
                />
              ))}
            </div>
            <div className="flex gap-2" aria-label="Application view">
              {(["LIST", "KANBAN"] as const).map((view) => (
                <button
                  key={view}
                  type="button"
                  aria-pressed={trackerView === view}
                  onClick={() => setTrackerView(view)}
                  className={`rounded-md border px-3 py-1.5 text-xs font-medium ${
                    trackerView === view
                      ? "border-blue-500/40 bg-blue-600/20 text-blue-200"
                      : "border-slate-700 text-slate-400 hover:text-white"
                  }`}
                >
                  {view === "LIST" ? "List" : "Kanban"}
                </button>
              ))}
            </div>
          </div>

          {applications.length === 0 ? (
            <EmptyState
              title="No applications tracked yet"
              description="Save a job to your tracker from its details page. It will stay SAVED until you update it."
              action={
                <Link
                  href="/jobs"
                  className="rounded-lg bg-blue-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-blue-500"
                >
                  Browse jobs
                </Link>
              }
            />
          ) : trackerView === "LIST" ? (
            <DataTable
              caption="Your job applications"
              columns={columns}
              rows={filtered}
              emptyMessage="No applications in this stage."
            />
          ) : (
            <KanbanBoard applications={filtered} />
          )}
        </>
      )}
    </AppShell>
  );
}

function AnalyticsCards({ analytics }: { analytics: ApplicationAnalytics }) {
  const cards = [
    { label: "Tracked", value: analytics.total },
    { label: "Active", value: analytics.active },
    { label: "Interviews", value: analytics.interview },
    { label: "Offers", value: analytics.offers },
    { label: "Offer rate of decided outcomes", value: `${analytics.offerRate}%` },
  ];

  return (
    <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5" aria-label="Application analytics">
      {cards.map((card) => (
        <div key={card.label} className="rounded-xl border border-slate-800 bg-[#0f172a] p-4">
          <p className="text-xs text-slate-400">{card.label}</p>
          <p className="mt-2 text-2xl font-semibold text-white tabular-nums">
            {card.value}
          </p>
        </div>
      ))}
    </section>
  );
}

function StatusTab({
  active,
  label,
  onClick,
}: {
  active: boolean;
  label: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={active}
      onClick={onClick}
      className={`rounded-full border px-3 py-1 text-xs font-medium ${
        active
          ? "border-blue-500/40 bg-blue-600/20 text-blue-200"
          : "border-slate-700 bg-[#0a1122] text-slate-400 hover:text-slate-100"
      }`}
    >
      {label}
    </button>
  );
}

function KanbanBoard({ applications }: { applications: TrackedApplication[] }) {
  return (
    <div className="grid gap-4 xl:grid-cols-4">
      {APPLICATION_STATUSES.map((status) => {
        const cards = applications.filter((application) => application.status === status);
        return (
          <section
            key={status}
            className="min-w-0 rounded-xl border border-slate-800 bg-[#0a1122] p-3"
            aria-label={`${statusLabel(status)} applications`}
          >
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-sm font-semibold text-slate-100">
                {statusLabel(status)}
              </h2>
              <span className="text-xs tabular-nums text-slate-400">{cards.length}</span>
            </div>
            <div className="space-y-3">
              {cards.map((application) => (
                <article
                  key={application.id}
                  className="rounded-lg border border-slate-700 bg-[#0f172a] p-3"
                >
                  <Link
                    href={`/applications/${application.id}`}
                    className="font-medium text-slate-100 hover:text-blue-300"
                  >
                    {application.jobTitle}
                  </Link>
                  <p className="mt-1 text-xs text-slate-400">{application.companyName}</p>
                  <p className="mt-3 text-xs text-slate-400">
                    {application.interviewAt
                      ? `Interview ${formatDate(application.interviewAt)}`
                      : application.assessmentDeadline
                        ? `Assessment due ${formatDate(application.assessmentDeadline)}`
                        : `Updated ${formatDate(application.updatedAt)}`}
                  </p>
                  <div className="mt-3">
                    <ApplicationStatusBadge status={application.status} />
                  </div>
                </article>
              ))}
              {cards.length === 0 ? (
                <p className="rounded-md border border-dashed border-slate-800 px-3 py-4 text-center text-xs text-slate-500">
                  No applications
                </p>
              ) : null}
            </div>
          </section>
        );
      })}
    </div>
  );
}

function statusLabel(status: ApplicationStatus) {
  return status.charAt(0) + status.slice(1).toLowerCase();
}

function formatDate(value: string | null) {
  if (!value) return "Not set";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Not set"
    : new Intl.DateTimeFormat(undefined, { dateStyle: "medium" }).format(date);
}
