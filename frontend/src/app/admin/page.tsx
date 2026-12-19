"use client";

import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { DataTable, type TableColumn } from "@/components/ui/data-table";
import { ErrorState, LoadingState } from "@/components/ui/states";
import { MOCK_INGESTION_LOGS } from "@/data/mock-data";
import { useWorkspace } from "@/features/workspace/mock-store";
import { ApiError, apiRequest } from "@/lib/api-client";
import type { MockIngestionLog, MockSourceConfig } from "@/types/workspace";

interface AdminCheckResponse {
  status: string;
  role: string;
  email: string;
}

export default function AdminDashboardPage() {
  const { jobs, sources, toggleSourceEnabled } = useWorkspace();
  const [adminCheck, setAdminCheck] = useState<AdminCheckResponse | null>(null);
  const [checkError, setCheckError] = useState<string | null>(null);
  const [checking, setChecking] = useState(true);
  const [pendingToggle, setPendingToggle] = useState<MockSourceConfig | null>(
    null,
  );

  const verifyAdmin = useCallback(async () => {
    setChecking(true);
    setCheckError(null);
    try {
      const data = await apiRequest<AdminCheckResponse>(
        "/api/admin/access-check",
      );
      setAdminCheck(data);
    } catch (err) {
      setCheckError(
        err instanceof ApiError
          ? err.message
          : "Unable to verify admin access against the backend.",
      );
    } finally {
      setChecking(false);
    }
  }, []);

  useEffect(() => {
    void verifyAdmin();
  }, [verifyAdmin]);

  const flaggedJobs = jobs.filter((job) => job.riskLevel !== "LOW");

  const sourceColumns: TableColumn<MockSourceConfig>[] = [
    {
      key: "name",
      header: "Source",
      render: (row) => (
        <div>
          <p className="font-medium text-slate-100">{row.name}</p>
          <p className="font-mono text-xs text-slate-400">{row.board}</p>
        </div>
      ),
    },
    {
      key: "type",
      header: "Connector",
      render: (row) => (
        <span className="font-mono text-xs text-slate-300">{row.type}</span>
      ),
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <span
          className={`inline-flex rounded-full border px-2.5 py-0.5 text-xs font-medium ${
            row.status === "HEALTHY"
              ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-300"
              : row.status === "DEGRADED"
                ? "border-amber-500/30 bg-amber-500/10 text-amber-300"
                : "border-slate-700 bg-slate-800 text-slate-300"
          }`}
        >
          {row.status}
        </span>
      ),
    },
    {
      key: "jobs",
      header: "Sample jobs",
      render: (row) => (
        <span className="tabular-nums text-slate-200">{row.activeJobs}</span>
      ),
    },
    {
      key: "synced",
      header: "Last sync",
      render: (row) => (
        <span className="text-xs text-slate-400">{row.lastSynced}</span>
      ),
    },
    {
      key: "action",
      header: "Action",
      className: "text-right",
      render: (row) => (
        <button
          type="button"
          onClick={() => setPendingToggle(row)}
          className="rounded-md border border-slate-700 px-2.5 py-1 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          {row.enabled ? "Pause" : "Enable"}
        </button>
      ),
    },
  ];

  const logColumns: TableColumn<MockIngestionLog>[] = [
    {
      key: "source",
      header: "Source",
      render: (row) => <span className="text-slate-100">{row.source}</span>,
    },
    {
      key: "trigger",
      header: "Trigger",
      render: (row) => (
        <span className="font-mono text-xs text-slate-400">{row.trigger}</span>
      ),
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <span
          className={`inline-flex rounded-full border px-2 py-0.5 text-xs font-medium ${
            row.status === "SUCCEEDED"
              ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-300"
              : row.status === "PARTIAL"
                ? "border-amber-500/30 bg-amber-500/10 text-amber-300"
                : "border-rose-500/30 bg-rose-500/10 text-rose-300"
          }`}
        >
          {row.status}
        </span>
      ),
    },
    {
      key: "counts",
      header: "Fetched / New / Dup / Err",
      render: (row) => (
        <span className="font-mono text-xs text-slate-300 tabular-nums">
          {row.fetched} / {row.created} / {row.duplicates} / {row.errors}
        </span>
      ),
    },
    {
      key: "ranAt",
      header: "Timestamp",
      render: (row) => (
        <span className="text-xs text-slate-400">{row.ranAt}</span>
      ),
    },
  ];

  return (
    <AppShell
      title="Admin dashboard"
      subtitle="RBAC verified via backend · ingestion and risk tables use sample data"
      requiredRole="ADMIN"
    >
      <section aria-label="Live RBAC verification">
        {checking ? (
          <LoadingState label="Verifying ADMIN role..." rows={1} />
        ) : checkError ? (
          <ErrorState message={checkError} onRetry={() => void verifyAdmin()} />
        ) : adminCheck ? (
          <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-200">
            Live backend RBAC verified for{" "}
            <span className="font-medium">{adminCheck.email}</span> (role{" "}
            <span className="font-mono">{adminCheck.role}</span>).
          </div>
        ) : null}
      </section>

      <section className="grid gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
          <p className="text-xs text-slate-400">Configured sources (sample)</p>
          <p className="mt-2 text-2xl font-semibold text-white tabular-nums">
            {sources.length}
          </p>
        </div>
        <div className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
          <p className="text-xs text-slate-400">Sample ingestion runs</p>
          <p className="mt-2 text-2xl font-semibold text-white tabular-nums">
            {MOCK_INGESTION_LOGS.length}
          </p>
        </div>
        <div className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
          <p className="text-xs text-slate-400">Flagged sample jobs</p>
          <p className="mt-2 text-2xl font-semibold text-rose-300 tabular-nums">
            {flaggedJobs.length}
          </p>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-base font-semibold text-white">
          Job source connectors (sample)
        </h2>
        <DataTable
          caption="Sample job source connector configurations"
          columns={sourceColumns}
          rows={sources}
        />
      </section>

      <section className="space-y-3">
        <h2 className="text-base font-semibold text-white">
          Recent ingestion logs (sample)
        </h2>
        <DataTable
          caption="Sample ingestion logs"
          columns={logColumns}
          rows={MOCK_INGESTION_LOGS}
        />
      </section>

      <ConfirmDialog
        open={Boolean(pendingToggle)}
        title={
          pendingToggle?.enabled
            ? "Pause sample source?"
            : "Enable sample source?"
        }
        description={`Toggle "${pendingToggle?.name ?? ""}" inside the local UI preview state?`}
        confirmLabel={pendingToggle?.enabled ? "Pause" : "Enable"}
        onCancel={() => setPendingToggle(null)}
        onConfirm={() => {
          if (pendingToggle) {
            toggleSourceEnabled(pendingToggle.id);
          }
          setPendingToggle(null);
        }}
      />
    </AppShell>
  );
}
