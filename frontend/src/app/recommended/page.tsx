"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { DiscoveryJobCard } from "@/components/ui/discovery-job-card";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import { getRecommendations, setJobSaved } from "@/features/jobs/jobs-api";
import type { JobSummary, RecommendationPage } from "@/types/jobs";

const PAGE_SIZE = 10;

export default function RecommendedJobsPage() {
  const [results, setResults] = useState<RecommendationPage | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [savingJobId, setSavingJobId] = useState<string | null>(null);
  const [refresh, setRefresh] = useState(0);

  const loadRecommendations = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResults(await getRecommendations(page, PAGE_SIZE));
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void loadRecommendations();
  }, [loadRecommendations, refresh]);

  async function toggleSave(job: JobSummary) {
    setSavingJobId(job.id);
    setError(null);
    try {
      await setJobSaved(job.id, !job.saved);
      setRefresh((value) => value + 1);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSavingJobId(null);
    }
  }

  return (
    <AppShell
      title="Recommended jobs"
      subtitle="Ranked from your profile and current active listings"
      showMockBanner={false}
      actions={
        <Link
          href="/settings"
          className="rounded-lg border border-slate-700 px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          Update preferences
        </Link>
      }
    >
      <p className="rounded-lg border border-blue-500/20 bg-blue-500/5 px-4 py-3 text-xs leading-relaxed text-slate-300">
        Scores explain how profile and job details compare. They are not estimates of hiring probability.
        Missing profile signals are omitted rather than guessed.
      </p>

      {error ? (
        <ErrorState
          title="Could not load recommendations"
          message={error}
          onRetry={() => setRefresh((value) => value + 1)}
        />
      ) : null}

      {loading ? (
        <LoadingState label="Ranking active jobs..." rows={3} />
      ) : error ? null : results?.content.length ? (
        <>
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-400">
            <p aria-live="polite">
              Showing {results.content.length} of {results.totalElements} recommendations
            </p>
            <p>Updated {formatGeneratedAt(results.generatedAt)}</p>
          </div>

          <section aria-label="Personalized job recommendations" className="space-y-4">
            {results.content.map((recommendation) => (
              <article
                key={recommendation.job.id}
                className="rounded-xl border border-slate-800 bg-[#0a1122] p-4"
              >
                <div className="mb-3 flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="text-[11px] font-medium uppercase tracking-wide text-blue-300">
                      Why this job is recommended
                    </p>
                    <p className="mt-1 text-xs leading-relaxed text-slate-300">
                      {recommendation.explanation}
                    </p>
                  </div>
                  <div
                    role="img"
                    className="shrink-0 rounded-lg border border-blue-500/30 bg-blue-500/10 px-3 py-2 text-right"
                    aria-label={`Fit score ${recommendation.score.toFixed(0)} out of 100`}
                  >
                    <p className="text-xl font-semibold tabular-nums text-blue-200">
                      {recommendation.score.toFixed(0)}
                    </p>
                    <p className="text-[10px] text-slate-400">fit score / 100</p>
                  </div>
                </div>

                <details className="mb-3 rounded-lg border border-slate-800 bg-[#0f172a] px-3 py-2">
                  <summary className="cursor-pointer text-xs font-medium text-slate-300">
                    Score details
                  </summary>
                  <ul className="mt-2 space-y-2">
                    {recommendation.scoreBreakdown.map((component) => (
                      <li
                        key={component.code}
                        className="flex flex-col gap-0.5 text-xs sm:flex-row sm:justify-between sm:gap-4"
                      >
                        <span className="font-medium text-slate-200">
                          {component.label} · {component.score.toFixed(0)}/100
                          {" · "}{(component.weight * 100).toFixed(0)}% weight
                          {" · +"}{component.weightedPoints.toFixed(1)} points
                        </span>
                        <span className="text-slate-400">{component.explanation}</span>
                      </li>
                    ))}
                  </ul>
                </details>

                <DiscoveryJobCard
                  job={recommendation.job}
                  saving={savingJobId === recommendation.job.id}
                  onToggleSave={toggleSave}
                />
              </article>
            ))}
          </section>

          <Pagination
            page={page}
            totalPages={results.totalPages}
            totalElements={results.totalElements}
            onPageChange={setPage}
          />
        </>
      ) : (
        <EmptyState
          title="No recommendations available"
          description="Add skills or job preferences, or check back after more active listings are available."
          action={
            <Link
              href="/settings"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
            >
              Review profile and preferences
            </Link>
          }
        />
      )}
    </AppShell>
  );
}

function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (page: number) => void;
}) {
  if (totalPages <= 1) {
    return null;
  }
  return (
    <nav
      aria-label="Recommendation pages"
      className="flex items-center justify-between border-t border-slate-800 pt-4"
    >
      <p className="text-xs text-slate-400">{totalElements} results</p>
      <div className="flex items-center gap-3">
        <button
          type="button"
          disabled={page === 0}
          onClick={() => onPageChange(page - 1)}
          className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
        >
          Previous
        </button>
        <span aria-live="polite" className="text-xs text-slate-300">
          Page {page + 1} of {totalPages}
        </span>
        <button
          type="button"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
          className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
        >
          Next
        </button>
      </div>
    </nav>
  );
}

function formatGeneratedAt(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "recently"
    : new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(date);
}

function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "The request failed. Please try again.";
}
