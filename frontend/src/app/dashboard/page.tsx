"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { DiscoveryJobCard } from "@/components/ui/discovery-job-card";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import { useAuth } from "@/features/auth/auth-context";
import {
  getApplicationAnalytics,
  type ApplicationAnalytics,
} from "@/features/applications/applications-api";
import { getRecentJobs, getSavedJobs, setJobSaved } from "@/features/jobs/jobs-api";
import type { JobSummary } from "@/types/jobs";

export default function DashboardPage() {
  const { user } = useAuth();
  const [recentJobs, setRecentJobs] = useState<JobSummary[]>([]);
  const [savedJobs, setSavedJobs] = useState<JobSummary[]>([]);
  const [savedJobCount, setSavedJobCount] = useState(0);
  const [analytics, setAnalytics] = useState<ApplicationAnalytics | null>(null);
  const [loadingJobs, setLoadingJobs] = useState(true);
  const [jobsError, setJobsError] = useState<string | null>(null);
  const [refresh, setRefresh] = useState(0);

  const loadLiveJobs = useCallback(async () => {
    setLoadingJobs(true);
    setJobsError(null);
    try {
      const [recentResult, savedResult, analyticsResult] = await Promise.allSettled([
        getRecentJobs(4),
        getSavedJobs(0, 3),
        getApplicationAnalytics(),
      ]);
      if (recentResult.status === "rejected") {
        throw recentResult.reason;
      }
      if (savedResult.status === "rejected") {
        throw savedResult.reason;
      }
      setRecentJobs(recentResult.value);
      setSavedJobs(savedResult.value.content);
      setSavedJobCount(savedResult.value.totalElements);
      if (analyticsResult.status === "fulfilled") {
        setAnalytics(analyticsResult.value);
      }
    } catch (error) {
      setJobsError(error instanceof Error ? error.message : "Could not load live jobs.");
    } finally {
      setLoadingJobs(false);
    }
  }, []);

  useEffect(() => {
    void loadLiveJobs();
  }, [loadLiveJobs, refresh]);

  async function toggleSave(job: JobSummary) {
    try {
      await setJobSaved(job.id, !job.saved);
      setRecentJobs((previous) => previous.map((item) =>
        item.id === job.id ? { ...item, saved: !job.saved } : item));
      setSavedJobs((previous) => job.saved
        ? previous.filter((item) => item.id !== job.id)
        : [{ ...job, saved: true }, ...previous].slice(0, 3));
      setSavedJobCount((count) => Math.max(0, count + (job.saved ? -1 : 1)));
    } catch (error) {
      setJobsError(error instanceof Error ? error.message : "Could not update saved jobs.");
    }
  }

  const kpis = [
    {
      label: "Tracked applications",
      value: analytics?.total ?? 0,
      note: "Live from application tracker",
    },
    {
      label: "Saved jobs",
      value: savedJobCount,
      note: "Bookmarked live listings",
    },
    {
      label: "Recently posted jobs",
      value: recentJobs.length,
      note: "Live from connected sources",
    },
    {
      label: "Active interviews",
      value: analytics?.interview ?? 0,
      note: "Scheduled interview stages",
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
      showMockBanner={false}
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
                Recently posted jobs
              </h2>
            <Link
              href="/jobs"
              className="text-xs font-medium text-blue-400 hover:text-blue-300"
            >
              Browse all jobs →
            </Link>
          </div>
          {jobsError ? (
            <ErrorState
              title="Could not load live jobs"
              message={jobsError}
              onRetry={() => setRefresh((value) => value + 1)}
            />
          ) : loadingJobs ? (
            <LoadingState label="Loading recent jobs..." rows={2} />
          ) : recentJobs.length === 0 ? (
            <EmptyState
              title="No recent live listings"
              description="New jobs will appear here after connected sources publish listings."
            />
          ) : (
            <div className="space-y-4">
              {recentJobs.map((job) => (
                <DiscoveryJobCard
                  key={job.id}
                  job={job}
                  onToggleSave={toggleSave}
                />
              ))}
            </div>
          )}
        </section>

        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-white">
              Saved jobs
            </h2>
            <Link
              href="/saved"
              className="text-xs font-medium text-blue-400 hover:text-blue-300"
            >
              View saved →
            </Link>
          </div>
          {jobsError ? null : loadingJobs ? (
            <LoadingState label="Loading saved jobs..." rows={1} />
          ) : savedJobs.length === 0 ? (
            <EmptyState
              title="No saved jobs yet"
              description="Save a live listing from Discover jobs to keep it here."
            />
          ) : (
            <div className="space-y-2.5 rounded-xl border border-slate-800 bg-[#0f172a] p-4">
              {savedJobs.map((job) => (
                <div key={job.id} className="rounded-lg border border-slate-800 bg-[#0a1122] p-3">
                  <Link
                    href={`/jobs/${job.id}`}
                    className="block truncate text-sm font-medium text-slate-100 hover:text-blue-300"
                  >
                    {job.title}
                  </Link>
                  <p className="mt-1 truncate text-xs text-slate-400">{job.companyName}</p>
                </div>
              ))}
            </div>
          )}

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
