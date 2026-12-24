"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { DiscoveryJobCard } from "@/components/ui/discovery-job-card";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import { getSavedJobs, setJobSaved } from "@/features/jobs/jobs-api";
import type { JobPage, JobSummary } from "@/types/jobs";

const PAGE_SIZE = 10;

export default function SavedJobsPage() {
  const [results, setResults] = useState<JobPage | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [savingJobId, setSavingJobId] = useState<string | null>(null);
  const [refresh, setRefresh] = useState(0);

  const loadSavedJobs = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResults(await getSavedJobs(page, PAGE_SIZE));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not load saved jobs.");
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void loadSavedJobs();
  }, [loadSavedJobs, refresh]);

  async function removeSavedJob(job: JobSummary) {
    setSavingJobId(job.id);
    setError(null);
    try {
      await setJobSaved(job.id, false);
      setResults((previous) => previous
        ? {
            ...previous,
            content: previous.content.filter((item) => item.id !== job.id),
            totalElements: Math.max(0, previous.totalElements - 1),
          }
        : previous);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not remove the saved job.");
    } finally {
      setSavingJobId(null);
    }
  }

  return (
    <AppShell
      title="Saved jobs"
      subtitle={`${results?.totalElements ?? 0} saved live listings`}
      showMockBanner={false}
    >
      {error ? (
        <ErrorState
          title="Could not load saved jobs"
          message={error}
          onRetry={() => setRefresh((value) => value + 1)}
        />
      ) : null}
      {loading ? <LoadingState label="Loading saved jobs..." rows={3} /> : null}
      {!loading && !error && results?.content.length === 0 ? (
        <EmptyState
          title="No saved jobs"
          description="Save a live listing from Discover jobs to compare it here."
          action={
            <Link
              href="/jobs"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
            >
              Browse live jobs
            </Link>
          }
        />
      ) : null}
      {!loading && !error && results && results.content.length > 0 ? (
        <>
          <div className="space-y-4">
            {results.content.map((job) => (
              <DiscoveryJobCard
                key={job.id}
                job={job}
                saving={savingJobId === job.id}
                onToggleSave={removeSavedJob}
              />
            ))}
          </div>
          {results.totalPages > 1 ? (
            <nav aria-label="Saved job pages" className="flex items-center justify-between border-t border-slate-800 pt-4">
              <button
                type="button"
                disabled={page === 0}
                onClick={() => setPage((value) => value - 1)}
                className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 disabled:opacity-40"
              >
                Previous
              </button>
              <span className="text-xs text-slate-300">Page {page + 1} of {results.totalPages}</span>
              <button
                type="button"
                disabled={page + 1 >= results.totalPages}
                onClick={() => setPage((value) => value + 1)}
                className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 disabled:opacity-40"
              >
                Next
              </button>
            </nav>
          ) : null}
        </>
      ) : null}
    </AppShell>
  );
}
