"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { ApiError } from "@/lib/api-client";
import { submitJobDetails, submitJobLink } from "@/features/jobs/jobs-api";
import type { JobLinkSubmission } from "@/types/jobs";

const fieldClassName =
  "mt-1 w-full rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2.5 text-sm text-slate-100 placeholder:text-slate-500 focus:border-blue-500 focus:outline-none";

export default function SubmitJobLinkPage() {
  const [submission, setSubmission] = useState<JobLinkSubmission | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setSubmitting(true);
    setError(null);
    try {
      const result = await submitJobLink({
        url: String(form.get("url") ?? ""),
        title: optionalValue(form, "title"),
        companyName: optionalValue(form, "companyName"),
        location: optionalValue(form, "location"),
        description: optionalValue(form, "description"),
      });
      setSubmission(result);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleDetails(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!submission) return;
    const form = new FormData(event.currentTarget);
    setSubmitting(true);
    setError(null);
    try {
      setSubmission(await submitJobDetails(submission.submissionId, {
        title: String(form.get("title") ?? ""),
        companyName: String(form.get("companyName") ?? ""),
        location: optionalValue(form, "location"),
        description: String(form.get("description") ?? ""),
      }));
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AppShell
      title="Submit a job link"
      subtitle="Save a supported job posting with its original application link"
      showMockBanner={false}
      actions={
        <Link
          href="/jobs"
          className="rounded-lg border border-slate-700 px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          Back to jobs
        </Link>
      }
    >
      <section className="max-w-3xl rounded-xl border border-slate-800 bg-[#0f172a] p-5 sm:p-7">
        <p className="text-sm leading-6 text-slate-300">
          Paste a job URL from LinkedIn, Naukri, Foundit, Instahyre, Greenhouse, Lever, or Ashby.
          We do not fetch third-party pages or follow redirects. HTTPS is preferred.
        </p>

        {submission ? (
          <div className="mt-5 space-y-4" aria-live="polite">
            <div
              role={submission.status === "SUBMITTED" ? "status" : "alert"}
              className={`rounded-lg border p-4 text-sm ${
                submission.status === "SUBMITTED"
                  ? "border-emerald-700/60 bg-emerald-950/40 text-emerald-200"
                  : "border-amber-700/60 bg-amber-950/30 text-amber-100"
              }`}
            >
              <p className="font-medium">
                {submission.status === "SUBMITTED" ? "Job submitted" : "More details needed"}
              </p>
              <p className="mt-1">{submission.message}</p>
              <p className="mt-2 text-xs opacity-80">
                Processing status: {submission.status.replaceAll("_", " ")} · Source: {submission.platform}
              </p>
              {submission.jobId ? (
                <p className="mt-1 text-xs">Job ID: {submission.jobId}</p>
              ) : null}
            </div>

            {submission.status === "AWAITING_USER_DETAILS" ? (
              <form onSubmit={handleDetails} className="space-y-4">
                <p className="text-sm text-slate-300">
                  We could not extract the listing automatically. Enter the job details below to add it.
                </p>
                <label className="block text-sm text-slate-200">
                  Job title
                  <input name="title" required maxLength={300} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Company
                  <input name="companyName" required maxLength={200} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Location
                  <input name="location" maxLength={250} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Job description
                  <textarea
                    name="description"
                    required
                    maxLength={30000}
                    rows={8}
                    className={fieldClassName}
                  />
                </label>
                <button
                  type="submit"
                  disabled={submitting}
                  className="rounded-lg bg-blue-600 px-4 py-2.5 text-sm font-medium text-white hover:bg-blue-500 disabled:opacity-60"
                >
                  {submitting ? "Saving details..." : "Save job details"}
                </button>
              </form>
            ) : (
              <button
                type="button"
                onClick={() => setSubmission(null)}
                className="rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-200 hover:bg-slate-800"
              >
                Submit another link
              </button>
            )}
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="mt-5 space-y-4">
            <label className="block text-sm text-slate-200">
              Job URL
              <input
                name="url"
                type="url"
                required
                maxLength={2048}
                placeholder="https://www.linkedin.com/jobs/view/..."
                className={fieldClassName}
              />
            </label>
            <p className="-mt-2 text-xs text-slate-500">
              Automatic page extraction is not available. You can provide details now or after the link is saved.
            </p>
            <details className="rounded-lg border border-slate-800 p-4">
              <summary className="cursor-pointer text-sm font-medium text-slate-200">
                Add job details now (optional)
              </summary>
              <div className="mt-4 space-y-4">
                <label className="block text-sm text-slate-200">
                  Job title
                  <input name="title" maxLength={300} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Company
                  <input name="companyName" maxLength={200} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Location
                  <input name="location" maxLength={250} className={fieldClassName} />
                </label>
                <label className="block text-sm text-slate-200">
                  Job description
                  <textarea name="description" maxLength={30000} rows={8} className={fieldClassName} />
                </label>
              </div>
            </details>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-lg bg-blue-600 px-4 py-2.5 text-sm font-medium text-white hover:bg-blue-500 disabled:opacity-60"
            >
              {submitting ? "Submitting..." : "Submit job link"}
            </button>
          </form>
        )}
        {error ? <p role="alert" className="mt-4 text-sm text-rose-300">{error}</p> : null}
      </section>
    </AppShell>
  );
}

function optionalValue(form: FormData, key: string): string | undefined {
  const value = String(form.get(key) ?? "").trim();
  return value || undefined;
}

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    const urlError = error.fieldErrors.url;
    return urlError ? `${error.message} ${urlError}` : error.message;
  }
  return error instanceof Error ? error.message : "The request failed. Please try again.";
}
