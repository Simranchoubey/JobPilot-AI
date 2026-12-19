"use client";

import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { ApplicationStatusBadge } from "@/components/ui/application-status-badge";
import { JobCard } from "@/components/ui/job-card";
import { useAuth } from "@/features/auth/auth-context";
import { useWorkspace } from "@/features/workspace/mock-store";

export default function DashboardPage() {
  const { user } = useAuth();
  const { jobs, savedJobIds, applications, resumes, toggleSaveJob } =
    useWorkspace();

  const topMatches = [...jobs]
    .filter((job) => job.riskLevel === "LOW")
    .sort((a, b) => b.matchScore - a.matchScore)
    .slice(0, 2);

  const avgMatch = Math.round(
    topMatches.reduce((sum, item) => sum + item.matchScore, 0) /
      Math.max(1, topMatches.length),
  );

  const kpis = [
    {
      label: "Active applications",
      value: applications.length,
      note: "Sample tracker count",
    },
    {
      label: "Saved jobs",
      value: savedJobIds.length,
      note: "Bookmarked sample roles",
    },
    {
      label: "Top match average",
      value: `${avgMatch}%`,
      note: "From sample match scores",
    },
    {
      label: "Resumes stored",
      value: resumes.length,
      note: "Sample UI versions",
    },
  ];

  return (
    <AppShell
      title="Dashboard"
      subtitle={
        user
          ? `Signed in as ${user.fullName} (${user.role})`
          : "Candidate overview"
      }
      actions={
        <Link
          href="/jobs"
          className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500 sm:text-sm"
        >
          Discover jobs
        </Link>
      }
    >
      <section aria-label="Workspace metrics" className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {kpis.map((kpi) => (
          <div
            key={kpi.label}
            className="rounded-xl border border-slate-800 bg-[#0f172a] p-5"
          >
            <p className="text-xs font-medium text-slate-400">{kpi.label}</p>
            <p className="mt-2 text-2xl font-semibold tracking-tight text-white tabular-nums">
              {kpi.value}
            </p>
            <p className="mt-1 text-[11px] text-slate-500">{kpi.note}</p>
          </div>
        ))}
      </section>

      <div className="grid gap-6 lg:grid-cols-3">
        <section className="space-y-4 lg:col-span-2">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-white">
              Top matches (sample)
            </h2>
            <Link
              href="/recommended"
              className="text-xs font-medium text-blue-400 hover:text-blue-300"
            >
              View all recommendations →
            </Link>
          </div>
          <div className="space-y-4">
            {topMatches.map((job) => (
              <JobCard
                key={job.id}
                job={job}
                saved={savedJobIds.includes(job.id)}
                onToggleSave={toggleSaveJob}
              />
            ))}
          </div>
        </section>

        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-white">
              Pipeline snapshot
            </h2>
            <Link
              href="/applications"
              className="text-xs font-medium text-blue-400 hover:text-blue-300"
            >
              Tracker →
            </Link>
          </div>

          <div className="space-y-2.5 rounded-xl border border-slate-800 bg-[#0f172a] p-4">
            {applications.slice(0, 4).map((app) => (
              <div
                key={app.id}
                className="flex items-start justify-between gap-3 rounded-lg border border-slate-800/80 bg-[#0a1122] p-3"
              >
                <div className="min-w-0">
                  <Link
                    href={`/jobs/${app.jobId}`}
                    className="block truncate text-sm font-medium text-slate-100 hover:text-blue-300"
                  >
                    {app.jobTitle}
                  </Link>
                  <p className="truncate text-xs text-slate-400">
                    {app.company}
                  </p>
                </div>
                <ApplicationStatusBadge status={app.status} />
              </div>
            ))}
          </div>

          {user ? (
            <div className="rounded-xl border border-slate-800 bg-[#0a1122] p-4">
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
                Live authenticated account
              </p>
              <dl className="mt-3 space-y-2 text-xs">
                <div className="flex justify-between gap-2">
                  <dt className="text-slate-500">Email</dt>
                  <dd className="truncate text-slate-200">{user.email}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-slate-500">Role</dt>
                  <dd className="font-mono text-blue-300">{user.role}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-slate-500">Status</dt>
                  <dd className="text-emerald-300">{user.accountStatus}</dd>
                </div>
              </dl>
            </div>
          ) : null}
        </section>
      </div>
    </AppShell>
  );
}
