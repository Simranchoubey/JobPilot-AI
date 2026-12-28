"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { AppShell } from "@/components/layout/app-shell";
import { ApplicationStatusBadge } from "@/components/ui/application-status-badge";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { ErrorState, LoadingState } from "@/components/ui/states";
import {
  APPLICATION_STATUSES,
  getApplication,
  updateApplication,
  type ApplicationStatus,
  type TrackedApplication,
  type UpdateApplicationInput,
} from "@/features/applications/applications-api";
import { ApiError } from "@/lib/api-client";

export default function ApplicationDetailsPage() {
  const params = useParams<{ id: string }>();
  const applicationId = params.id;
  const [application, setApplication] = useState<TrackedApplication | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [retry, setRetry] = useState(0);
  const [pendingAppliedConfirmation, setPendingAppliedConfirmation] = useState(false);
  const [notes, setNotes] = useState("");
  const [outcomeNotes, setOutcomeNotes] = useState("");
  const [appliedAt, setAppliedAt] = useState("");
  const [followUpAt, setFollowUpAt] = useState("");
  const [assessmentDeadline, setAssessmentDeadline] = useState("");
  const [interviewAt, setInterviewAt] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setApplication(await getApplication(applicationId));
    } catch (cause) {
      setApplication(null);
      setError(
        cause instanceof ApiError
          ? cause.message
          : "Application details could not be loaded.",
      );
    } finally {
      setLoading(false);
    }
  }, [applicationId]);

  useEffect(() => {
    void load();
  }, [load, retry]);

  useEffect(() => {
    if (!application) return;
    setNotes(application.notes ?? "");
    setOutcomeNotes(application.outcomeNotes ?? "");
    setAppliedAt(toLocalDateTime(application.appliedAt));
    setFollowUpAt(toLocalDateTime(application.followUpAt));
    setAssessmentDeadline(application.assessmentDeadline ?? "");
    setInterviewAt(toLocalDateTime(application.interviewAt));
  }, [application]);

  async function saveUpdate(input: UpdateApplicationInput) {
    if (!application) return;
    setSaving(true);
    setError(null);
    try {
      setApplication(await updateApplication(application.id, input));
    } catch (cause) {
      setError(cause instanceof ApiError ? cause.message : "The update could not be saved.");
    } finally {
      setSaving(false);
    }
  }

  function changeStatus(status: ApplicationStatus) {
    if (!application || status === application.status) return;
    if (status === "APPLIED") {
      setPendingAppliedConfirmation(true);
      return;
    }
    void saveUpdate({ status });
  }

  function confirmApplied() {
    setPendingAppliedConfirmation(false);
    void saveUpdate({ status: "APPLIED", submissionConfirmed: true });
  }

  function saveDetails() {
    void saveUpdate({
      notes,
      outcomeNotes,
      appliedAt: fromLocalDateTime(appliedAt),
      clearOutcomeNotes: outcomeNotes.trim().length === 0,
      followUpAt: fromLocalDateTime(followUpAt),
      clearFollowUpAt: followUpAt.length === 0,
      assessmentDeadline: assessmentDeadline || undefined,
      clearAssessmentDeadline: assessmentDeadline.length === 0,
      interviewAt: fromLocalDateTime(interviewAt),
      clearInterviewAt: interviewAt.length === 0,
    });
  }

  return (
    <AppShell
      title={application?.jobTitle ?? "Application details"}
      subtitle={application ? application.companyName : undefined}
      showMockBanner={false}
      actions={
        <Link
          href="/applications"
          className="rounded-lg border border-slate-700 px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          All applications
        </Link>
      }
    >
      {loading ? <LoadingState label="Loading application..." rows={2} /> : null}
      {!loading && error && !application ? (
        <ErrorState
          title="Could not load application"
          message={error}
          onRetry={() => setRetry((value) => value + 1)}
        />
      ) : null}
      {application ? (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(18rem,1fr)]">
          <div className="space-y-6">
            {error ? (
              <ErrorState title="Update failed" message={error} />
            ) : null}
            <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <p className="text-sm text-slate-300">{application.companyName}</p>
                  <div className="mt-3 flex flex-wrap items-center gap-3">
                    <ApplicationStatusBadge status={application.status} />
                    <label className="sr-only" htmlFor="application-status">
                      Application status
                    </label>
                    <select
                      id="application-status"
                      value={application.status}
                      disabled={saving}
                      onChange={(event) =>
                        changeStatus(event.target.value as ApplicationStatus)
                      }
                      className="rounded-md border border-slate-700 bg-[#0a1122] px-2 py-1.5 text-xs text-slate-200"
                    >
                      {APPLICATION_STATUSES.map((status) => (
                        <option key={status} value={status}>{status}</option>
                      ))}
                    </select>
                  </div>
                </div>
                <a
                  href={application.applicationUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="rounded-lg bg-blue-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-blue-500"
                >
                  Open employer application site
                </a>
              </div>
              <p className="mt-4 rounded-lg border border-amber-500/25 bg-amber-500/10 p-3 text-xs leading-relaxed text-amber-100">
                JobPilot does not submit applications. Apply on the employer&apos;s site, then choose APPLIED here only after you have submitted it.
              </p>
              <dl className="mt-4 grid gap-3 text-sm sm:grid-cols-2">
                <DateSummary label="Applied" value={application.appliedAt} />
                <DateSummary label="Interview" value={application.interviewAt} />
                <DateSummary label="Assessment deadline" value={application.assessmentDeadline} />
                <DateSummary label="Follow-up" value={application.followUpAt} />
              </dl>
              {application.outcomeAt &&
              (application.status === "OFFER" || application.status === "REJECTED") ? (
                <div className="mt-4 rounded-lg border border-slate-800 p-3 text-sm">
                  <p className="font-medium text-slate-200">
                    {application.status === "OFFER" ? "Offer outcome" : "Rejection outcome"} recorded{" "}
                    {formatDate(application.outcomeAt)}
                  </p>
                  <p className="mt-1 whitespace-pre-wrap text-slate-400">
                    {application.outcomeNotes || "No outcome notes."}
                  </p>
                </div>
              ) : null}
            </section>

            <section className="space-y-4 rounded-xl border border-slate-800 bg-[#0f172a] p-5">
              <div>
                <h2 className="text-base font-semibold text-white">Notes and dates</h2>
                <p className="mt-1 text-xs text-slate-400">
                  Add interview and assessment dates as they are confirmed.
                </p>
              </div>
              <label className="block text-sm text-slate-300">
                Application date
                <input
                  type="datetime-local"
                  value={appliedAt}
                  onChange={(event) => setAppliedAt(event.target.value)}
                  disabled={application.status === "SAVED"}
                  className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100 disabled:opacity-50"
                />
              </label>
              <label className="block text-sm text-slate-300">
                Follow-up date
                <input
                  type="datetime-local"
                  value={followUpAt}
                  onChange={(event) => setFollowUpAt(event.target.value)}
                  className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                />
              </label>
              <label className="block text-sm text-slate-300">
                Assessment deadline
                <input
                  type="date"
                  value={assessmentDeadline}
                  onChange={(event) => setAssessmentDeadline(event.target.value)}
                  className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                />
              </label>
              <label className="block text-sm text-slate-300">
                Interview date
                <input
                  type="datetime-local"
                  value={interviewAt}
                  onChange={(event) => setInterviewAt(event.target.value)}
                  className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                />
              </label>
              <label className="block text-sm text-slate-300">
                Notes
                <textarea
                  value={notes}
                  onChange={(event) => setNotes(event.target.value)}
                  rows={4}
                  maxLength={4000}
                  className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                />
              </label>
              {application.status === "OFFER" || application.status === "REJECTED" ? (
                <label className="block text-sm text-slate-300">
                  Outcome notes
                  <textarea
                    value={outcomeNotes}
                    onChange={(event) => setOutcomeNotes(event.target.value)}
                    rows={3}
                    maxLength={4000}
                    className="mt-1 block w-full rounded-md border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                  />
                </label>
              ) : null}
              <button
                type="button"
                disabled={saving}
                onClick={saveDetails}
                className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500 disabled:opacity-50"
              >
                {saving ? "Saving..." : "Save notes and dates"}
              </button>
            </section>
          </div>

          <aside className="h-fit rounded-xl border border-slate-800 bg-[#0f172a] p-5">
            <h2 className="text-base font-semibold text-white">Status history</h2>
            {application.history.length === 0 ? (
              <p className="mt-4 text-sm text-slate-400">No history recorded.</p>
            ) : (
              <ol className="mt-4 space-y-4">
                {application.history.map((event) => (
                  <li key={event.id} className="border-l border-slate-700 pl-3">
                    <p className="text-sm font-medium text-slate-200">
                      {eventLabel(event.eventType)}
                    </p>
                    {event.fromStatus || event.toStatus ? (
                      <p className="mt-1 text-xs text-slate-300">
                        {event.fromStatus ?? "New"} {event.fromStatus ? "→ " : ""}
                        {event.toStatus ?? ""}
                      </p>
                    ) : null}
                    <p className="mt-1 text-xs text-slate-500">
                      {formatDate(event.occurredAt)}
                    </p>
                    {Object.keys(event.details).length > 0 ? (
                      <p className="mt-1 break-words text-xs text-slate-400">
                        {Object.entries(event.details)
                          .map(([key, value]) => `${label(key)}: ${String(value)}`)
                          .join(" · ")}
                      </p>
                    ) : null}
                  </li>
                ))}
              </ol>
            )}
          </aside>
        </div>
      ) : null}

      <ConfirmDialog
        open={pendingAppliedConfirmation}
        title="Confirm external application"
        description="Did you submit this application on the employer's website? JobPilot will only record your confirmation and will not submit anything."
        confirmLabel="Yes, I applied externally"
        onCancel={() => setPendingAppliedConfirmation(false)}
        onConfirm={confirmApplied}
      />
    </AppShell>
  );
}

function DateSummary({ label, value }: { label: string; value: string | null }) {
  return (
    <div>
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className="mt-1 text-slate-200">{formatDate(value)}</dd>
    </div>
  );
}

function formatDate(value: string | null) {
  if (!value) return "Not set";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Not set"
    : new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: value.includes("T") ? "short" : undefined }).format(date);
}

function toLocalDateTime(value: string | null) {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}

function fromLocalDateTime(value: string) {
  return value ? new Date(value).toISOString() : undefined;
}

function eventLabel(eventType: string) {
  return eventType.toLowerCase().replaceAll("_", " ");
}

function label(value: string) {
  return value.replaceAll("_", " ");
}
