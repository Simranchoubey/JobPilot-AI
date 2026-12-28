"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { IconBookmark, IconExternalLink } from "@/components/ui/icons";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import {
  createApplication,
  getApplications,
  type TrackedApplication,
} from "@/features/applications/applications-api";
import { getJobDetails, setJobSaved } from "@/features/jobs/jobs-api";
import { JobInsightsPanel } from "@/features/jobs/job-insights-panel";
import { ApiError } from "@/lib/api-client";
import type { JobDetails } from "@/types/jobs";

export default function JobDetailsPage() {
  const params = useParams<{ id: string }>();
  const jobId = params.id;
  const [job, setJob] = useState<JobDetails | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);
  const [saving, setSaving] = useState(false);
  const [tracking, setTracking] = useState(false);
  const [trackedApplication, setTrackedApplication] =
    useState<TrackedApplication | null>(null);
  const [trackerError, setTrackerError] = useState<string | null>(null);
  const [retry, setRetry] = useState(0);

  const loadJob = useCallback(async () => {
    setLoading(true);
    setError(null);
    setNotFound(false);
    try {
      setJob(await getJobDetails(jobId));
    } catch (cause) {
      setJob(null);
      setNotFound(cause instanceof ApiError && cause.status === 404);
      setError(cause instanceof Error ? cause.message : "The job could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [jobId]);

  useEffect(() => {
    void loadJob();
  }, [loadJob, retry]);

  const loadedJobId = job?.id;
  useEffect(() => {
    if (!loadedJobId) return;
    let active = true;
    void getApplications()
      .then((records) => {
        if (active) {
          setTrackedApplication(
            records.find((record) => record.jobId === loadedJobId) ?? null,
          );
        }
      })
      .catch(() => {
        if (active) {
          setTrackerError("Could not check whether this job is already tracked.");
        }
      });
    return () => {
      active = false;
    };
  }, [loadedJobId]);

  async function toggleSave() {
    if (!job) return;
    setSaving(true);
    setError(null);
    try {
      await setJobSaved(job.id, !job.saved);
      setJob({ ...job, saved: !job.saved });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not update saved jobs.");
    } finally {
      setSaving(false);
    }
  }

  async function trackApplication() {
    if (!job) return;
    setTracking(true);
    setTrackerError(null);
    try {
      setTrackedApplication(await createApplication({ jobId: job.id }));
    } catch (cause) {
      const createError =
        cause instanceof ApiError
          ? cause.message
          : "This job could not be added to your application tracker.";
      setTrackerError(createError);
      if (cause instanceof ApiError && cause.status === 409) {
        try {
          const records = await getApplications();
          const existing = records.find((record) => record.jobId === job.id) ?? null;
          if (existing) {
            setTrackedApplication(existing);
            setTrackerError(null);
          } else {
            setTrackerError(`${createError} The existing tracker entry could not be loaded.`);
          }
        } catch (refreshCause) {
          setTrackerError(
            refreshCause instanceof ApiError
              ? `${createError} ${refreshCause.message}`
              : `${createError} The existing tracker entry could not be loaded.`,
          );
        }
      }
    } finally {
      setTracking(false);
    }
  }

  const primarySource = job?.sources.find((source) => source.primary) ?? job?.sources[0];
  const applicationUrl = primarySource?.applicationUrl;

  return (
    <AppShell
      title={job?.title ?? "Job details"}
      subtitle={job ? `${job.companyName} · ${job.location || "Location not listed"}` : undefined}
      showMockBanner={false}
      actions={
        <Link
          href="/jobs"
          className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          All jobs
        </Link>
      }
    >
      {loading ? <LoadingState label="Loading job details..." rows={3} /> : null}
      {error && !notFound ? (
        <ErrorState
          title="Could not load job details"
          message={error}
          onRetry={() => setRetry((value) => value + 1)}
        />
      ) : null}
      {notFound ? (
        <EmptyState
          title="Job listing not found"
          description="This listing may have been removed or its identifier is invalid."
          action={
            <Link
              href="/jobs"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
            >
              Return to job search
            </Link>
          }
        />
      ) : null}

      {!loading && job ? (
        <div className="grid gap-6 lg:grid-cols-3">
          <div className="space-y-6 lg:col-span-2">
            <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-6">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <p className="text-xs font-medium uppercase tracking-wide text-emerald-300">
                    {job.status}
                  </p>
                  <h2 className="mt-1 text-xl font-semibold text-white">{job.title}</h2>
                  <p className="mt-1 text-sm text-slate-300">{job.companyName}</p>
                  <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
                    <span>{job.location || "Location not listed"}</span>
                    <span>{label(job.workMode)}</span>
                    <span>{label(job.employmentType)}</span>
                    <span>{label(job.experienceLevel)} experience</span>
                    <span>{formatSalary(job)}</span>
                    <span>Posted {formatDate(job.postedAt)}</span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={toggleSave}
                  disabled={saving}
                  aria-pressed={job.saved}
                  className={`inline-flex items-center gap-2 rounded-lg border px-3.5 py-2 text-sm font-medium disabled:opacity-60 ${
                    job.saved
                      ? "border-blue-500/40 bg-blue-500/15 text-blue-300"
                      : "border-slate-700 bg-[#0a1122] text-slate-200 hover:bg-slate-800"
                  }`}
                >
                  <IconBookmark className="h-4 w-4" filled={job.saved} />
                  {job.saved ? "Saved" : "Save job"}
                </button>
              </div>
              {error ? <p role="alert" className="mt-3 text-sm text-rose-300">{error}</p> : null}
              {trackerError ? (
                <p role="alert" className="mt-3 text-sm text-rose-300">{trackerError}</p>
              ) : null}

              {applicationUrl ? (
                <a
                  href={applicationUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="mt-5 inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500"
                >
                  Apply at source
                  <IconExternalLink className="h-3.5 w-3.5" />
                </a>
              ) : null}
              <div className="mt-4 flex flex-wrap items-center gap-3">
                {trackedApplication ? (
                  <>
                    <span className="text-xs text-slate-400">
                      In your tracker as {trackedApplication.status}.
                    </span>
                    <Link
                      href={`/applications/${trackedApplication.id}`}
                      className="text-xs font-medium text-blue-300 hover:text-blue-200"
                    >
                      Open application tracker
                    </Link>
                  </>
                ) : (
                  <button
                    type="button"
                    onClick={() => void trackApplication()}
                    disabled={tracking}
                    className="rounded-lg border border-slate-700 px-3.5 py-2 text-sm font-medium text-slate-200 hover:bg-slate-800 disabled:opacity-50"
                  >
                    {tracking ? "Adding..." : "Track this job"}
                  </button>
                )}
              </div>
              <p className="mt-2 text-xs text-slate-400">
                Tracking does not submit an application. Apply on the employer&apos;s site, then confirm the submission in your tracker.
              </p>
            </section>

            <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-6">
              <h2 className="text-base font-semibold text-white">Job description</h2>
              <p className="mt-4 whitespace-pre-wrap text-sm leading-relaxed text-slate-300">
                {job.description || "No description provided by the source."}
              </p>
            </section>

            <JobInsightsPanel jobId={job.id} />

            {job.skills.length > 0 ? (
              <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-6">
                <h2 className="text-base font-semibold text-white">Listed skills</h2>
                <ul className="mt-3 flex flex-wrap gap-2">
                  {job.skills.map((skill) => (
                    <li key={skill} className="rounded-md border border-slate-700 bg-slate-900 px-2.5 py-1.5 text-xs text-slate-200">
                      {skill}
                    </li>
                  ))}
                </ul>
              </section>
            ) : null}
          </div>

          <aside className="h-fit rounded-xl border border-slate-800 bg-[#0f172a] p-5">
            <h2 className="text-sm font-semibold text-white">Source attribution</h2>
            <ul className="mt-4 space-y-3">
              {job.sources.map((source) => (
                <li key={source.id} className="rounded-lg border border-slate-800 bg-[#0a1122] p-3">
                  <p className="text-sm font-medium text-slate-100">
                    {source.sourceName}
                    {source.primary ? (
                      <span className="ml-2 text-[10px] font-semibold uppercase text-blue-300">Primary</span>
                    ) : null}
                  </p>
                  <p className="mt-1 text-xs text-slate-400">{source.attribution}</p>
                  <div className="mt-3 flex flex-wrap gap-3">
                    <ExternalLink href={source.url} label="Original posting" />
                    <ExternalLink href={source.applicationUrl} label="Application link" />
                  </div>
                </li>
              ))}
            </ul>
          </aside>
        </div>
      ) : null}
    </AppShell>
  );
}

function ExternalLink({ href, label }: { href: string; label: string }) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex items-center gap-1 text-xs font-medium text-blue-400 hover:text-blue-300"
    >
      {label}
      <IconExternalLink className="h-3 w-3" />
    </a>
  );
}

function label(value: string) {
  return value.toLowerCase().replaceAll("_", " ");
}

function formatDate(value: string | null) {
  if (!value) return "not reported";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "not reported"
    : new Intl.DateTimeFormat(undefined, { dateStyle: "medium" }).format(date);
}

function formatSalary(job: JobDetails) {
  if (job.salaryMin === null && job.salaryMax === null) return "Pay not listed";
  const currency = job.salaryCurrency?.trim();
  const amount = [job.salaryMin, job.salaryMax]
    .filter((value): value is number => value !== null)
    .map((value) => {
      if (!currency) return String(value);
      try {
        return new Intl.NumberFormat(undefined, {
          style: "currency",
          currency,
          maximumFractionDigits: 0,
        }).format(value);
      } catch {
        return `${currency} ${value}`;
      }
    })
    .join(" - ");
  return `${amount}${job.salaryPeriod ? ` / ${label(job.salaryPeriod)}` : ""}`;
}
