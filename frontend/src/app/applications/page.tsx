"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { ApplicationStatusBadge } from "@/components/ui/application-status-badge";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { DataTable, type TableColumn } from "@/components/ui/data-table";
import { MatchScoreIndicator } from "@/components/ui/match-score-indicator";
import { useWorkspace } from "@/features/workspace/mock-store";
import type { ApplicationStatus, MockApplication } from "@/types/workspace";

const ALL_STATUSES: ApplicationStatus[] = [
  "SAVED",
  "APPLIED",
  "SCREENING",
  "INTERVIEW",
  "OFFER",
  "REJECTED",
  "WITHDRAWN",
];

export default function ApplicationsPage() {
  const { applications, updateApplicationStatus, deleteApplication } =
    useWorkspace();
  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [pendingRemove, setPendingRemove] = useState<MockApplication | null>(
    null,
  );

  const filtered = useMemo(() => {
    if (statusFilter === "ALL") {
      return applications;
    }
    return applications.filter((app) => app.status === statusFilter);
  }, [applications, statusFilter]);

  const columns: TableColumn<MockApplication>[] = [
    {
      key: "role",
      header: "Role & company",
      render: (row) => (
        <div>
          <Link
            href={`/jobs/${row.jobId}`}
            className="font-medium text-slate-100 hover:text-blue-300"
          >
            {row.jobTitle}
          </Link>
          <p className="text-xs text-slate-400">
            {row.company} · {row.source}
          </p>
        </div>
      ),
    },
    {
      key: "match",
      header: "Match",
      render: (row) => <MatchScoreIndicator score={row.matchScore} size="sm" />,
    },
    {
      key: "status",
      header: "Stage",
      render: (row) => (
        <div className="flex flex-col gap-1.5 sm:flex-row sm:items-center">
          <ApplicationStatusBadge status={row.status} />
          <label className="sr-only" htmlFor={`stage-${row.id}`}>
            Update stage for {row.jobTitle}
          </label>
          <select
            id={`stage-${row.id}`}
            value={row.status}
            onChange={(e) =>
              updateApplicationStatus(
                row.id,
                e.target.value as ApplicationStatus,
              )
            }
            className="rounded-md border border-slate-700 bg-[#0a1122] px-2 py-1 text-xs text-slate-200 focus:border-blue-500 focus:outline-none"
          >
            {ALL_STATUSES.map((status) => (
              <option key={status} value={status}>
                {status}
              </option>
            ))}
          </select>
        </div>
      ),
    },
    {
      key: "dates",
      header: "Applied / follow-up",
      render: (row) => (
        <div className="text-xs text-slate-300">
          <p>Applied: {row.appliedAt}</p>
          <p className="text-slate-400">Follow-up: {row.followUpAt}</p>
        </div>
      ),
    },
    {
      key: "notes",
      header: "Notes",
      render: (row) => (
        <p className="max-w-xs truncate text-xs text-slate-400" title={row.notes}>
          {row.notes}
        </p>
      ),
    },
    {
      key: "actions",
      header: "Actions",
      className: "text-right",
      render: (row) => (
        <button
          type="button"
          onClick={() => setPendingRemove(row)}
          className="rounded-md border border-rose-500/30 bg-rose-500/10 px-2.5 py-1 text-xs font-medium text-rose-300 hover:bg-rose-500/20"
        >
          Remove
        </button>
      ),
    },
  ];

  return (
    <AppShell
      title="Application tracker"
      subtitle="Manage stages, notes, and follow-up dates (mock UI data)"
      actions={
        <Link
          href="/jobs"
          className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500 sm:text-sm"
        >
          Find more jobs
        </Link>
      }
    >
      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Filter by stage">
        <button
          type="button"
          onClick={() => setStatusFilter("ALL")}
          className={`rounded-full border px-3 py-1 text-xs font-medium transition ${
            statusFilter === "ALL"
              ? "border-blue-500/40 bg-blue-600/20 text-blue-200"
              : "border-slate-700 bg-[#0a1122] text-slate-400 hover:text-slate-100"
          }`}
        >
          All ({applications.length})
        </button>
        {ALL_STATUSES.map((status) => {
          const count = applications.filter((a) => a.status === status).length;
          return (
            <button
              key={status}
              type="button"
              onClick={() => setStatusFilter(status)}
              className={`rounded-full border px-3 py-1 text-xs font-medium transition ${
                statusFilter === status
                  ? "border-blue-500/40 bg-blue-600/20 text-blue-200"
                  : "border-slate-700 bg-[#0a1122] text-slate-400 hover:text-slate-100"
              }`}
            >
              {status} ({count})
            </button>
          );
        })}
      </div>

      <DataTable
        caption="Tracked sample job applications"
        columns={columns}
        rows={filtered}
        emptyMessage="No applications in this stage."
      />

      <ConfirmDialog
        open={Boolean(pendingRemove)}
        title="Remove application?"
        description={`Remove "${pendingRemove?.jobTitle ?? ""}" at ${pendingRemove?.company ?? ""} from the local sample tracker?`}
        confirmLabel="Remove"
        destructive
        onCancel={() => setPendingRemove(null)}
        onConfirm={() => {
          if (pendingRemove) {
            deleteApplication(pendingRemove.id);
          }
          setPendingRemove(null);
        }}
      />
    </AppShell>
  );
}
