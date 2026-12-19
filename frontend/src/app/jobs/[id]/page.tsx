"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { AppShell } from "@/components/layout/app-shell";
import {
  IconAlertTriangle,
  IconBookmark,
  IconCheckCircle,
  IconExternalLink,
} from "@/components/ui/icons";
import { MatchScoreIndicator } from "@/components/ui/match-score-indicator";
import { SkillBadges } from "@/components/ui/skill-badges";
import { EmptyState } from "@/components/ui/states";
import { useWorkspace } from "@/features/workspace/mock-store";

export default function JobDetailsPage() {
  const params = useParams<{ id: string }>();
  const {
    jobs,
    savedJobIds,
    applications,
    toggleSaveJob,
    addApplicationFromJob,
  } = useWorkspace();

  const job = jobs.find((item) => item.id === params.id);

  if (!job) {
    return (
      <AppShell title="Job details" subtitle="Role not found">
        <EmptyState
          title="Sample job not found"
          description="This job ID does not exist in the local mock dataset."
          action={
            <Link
              href="/jobs"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
            >
              Back to Discover jobs
            </Link>
          }
        />
      </AppShell>
    );
  }

  const saved = savedJobIds.includes(job.id);
  const tracked = applications.some((app) => app.jobId === job.id);

  const scoreBars = [
    { label: "Semantic alignment", value: job.semanticScore },
    { label: "Skill overlap", value: job.skillScore },
    { label: "Experience fit", value: job.experienceScore },
  ];

  return (
    <AppShell
      title={job.title}
      subtitle={`${job.company} · ${job.location}`}
      actions={
        <Link
          href="/jobs"
          className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800"
        >
          ← All jobs
        </Link>
      }
    >
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          {job.riskLevel !== "LOW" ? (
            <div
              role="alert"
              className="rounded-xl border border-rose-500/35 bg-rose-500/10 p-5"
            >
              <div className="flex items-center gap-2 text-rose-300">
                <IconAlertTriangle className="h-4 w-4 shrink-0" />
                <h2 className="text-sm font-semibold">
                  Suspicious posting signals ({job.riskLevel} risk, sample)
                </h2>
              </div>
              <ul className="mt-3 space-y-2 text-xs text-rose-100/90">
                {job.riskSignals.map((signal) => (
                  <li
                    key={signal.code}
                    className="rounded-lg border border-rose-500/20 bg-rose-950/40 px-3 py-2"
                  >
                    <span className="font-mono font-semibold text-rose-300">
                      {signal.code}
                    </span>
                    <span className="ml-2">{signal.description}</span>
                  </li>
                ))}
              </ul>
            </div>
          ) : null}

          <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-6">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <h2 className="text-xl font-semibold text-white">
                  {job.title}
                </h2>
                <p className="mt-1 text-sm text-slate-300">{job.company}</p>
                <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
                  <span>{job.location}</span>
                  <span>{job.workMode}</span>
                  <span>{job.employmentType.replace("_", " ")}</span>
                  <span className="font-medium text-slate-100 tabular-nums">
                    {job.salaryLabel}
                  </span>
                  <span>Posted {job.postedLabel}</span>
                </div>
              </div>
              <MatchScoreIndicator score={job.matchScore} size="lg" showLabel />
            </div>

            <div className="mt-6 flex flex-wrap gap-3">
              <a
                href={job.applyUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-500"
              >
                Open sample apply URL
                <IconExternalLink className="h-3.5 w-3.5" />
              </a>
              <button
                type="button"
                onClick={() => addApplicationFromJob(job, "APPLIED")}
                disabled={tracked}
                className="inline-flex items-center gap-2 rounded-lg border border-slate-700 bg-[#0a1122] px-4 py-2 text-sm font-medium text-slate-100 hover:bg-slate-800 disabled:border-emerald-500/30 disabled:bg-emerald-500/10 disabled:text-emerald-300"
              >
                <IconCheckCircle className="h-4 w-4" />
                {tracked ? "Tracked in Applications" : "Add to tracker"}
              </button>
              <button
                type="button"
                onClick={() => toggleSaveJob(job.id)}
                className={`inline-flex items-center gap-2 rounded-lg border px-4 py-2 text-sm font-medium ${
                  saved
                    ? "border-blue-500/40 bg-blue-500/15 text-blue-300"
                    : "border-slate-700 bg-[#0a1122] text-slate-200 hover:bg-slate-800"
                }`}
              >
                <IconBookmark className="h-4 w-4" filled={saved} />
                {saved ? "Saved" : "Save job"}
              </button>
            </div>
          </section>

          <section className="space-y-4 rounded-xl border border-slate-800 bg-[#0f172a] p-6">
            <h2 className="text-base font-semibold text-white">
              Role overview
            </h2>
            {job.descriptionParagraphs.map((paragraph, index) => (
              <p
                key={index}
                className="text-sm leading-relaxed text-slate-300"
              >
                {paragraph}
              </p>
            ))}

            <h3 className="pt-2 text-sm font-semibold text-white">
              Requirements
            </h3>
            <ul className="list-inside list-disc space-y-1.5 text-sm text-slate-300">
              {job.requirements.map((item) => (
                <li key={item}>{item}</li>
              ))}
            </ul>
          </section>

          <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-6">
            <h2 className="text-base font-semibold text-white">
              Source attribution (multi-source links)
            </h2>
            <ul className="mt-4 space-y-2.5">
              {job.sourceLinks.map((link) => (
                <li
                  key={link.id}
                  className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-800 bg-[#0a1122] px-4 py-3"
                >
                  <div>
                    <p className="text-sm font-medium text-slate-100">
                      {link.sourceName}
                      {link.isPrimary ? (
                        <span className="ml-2 rounded bg-blue-500/15 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-blue-300">
                          Primary
                        </span>
                      ) : null}
                    </p>
                    <p className="text-xs text-slate-400">{link.attribution}</p>
                  </div>
                  <a
                    href={link.url}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 text-xs font-medium text-blue-400 hover:text-blue-300"
                  >
                    Original link
                    <IconExternalLink className="h-3 w-3" />
                  </a>
                </li>
              ))}
            </ul>
          </section>
        </div>

        <div className="space-y-6">
          <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
            <h2 className="text-sm font-semibold text-white">
              Match breakdown (sample)
            </h2>
            <div className="mt-4 space-y-3.5">
              {scoreBars.map((bar) => (
                <div key={bar.label}>
                  <div className="flex justify-between text-xs">
                    <span className="text-slate-300">{bar.label}</span>
                    <span className="font-semibold text-slate-100 tabular-nums">
                      {bar.value}%
                    </span>
                  </div>
                  <div className="mt-1.5 h-2 rounded-full bg-slate-800">
                    <div
                      className="h-2 rounded-full bg-blue-500"
                      style={{ width: `${bar.value}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>

            <div className="mt-5 space-y-3 border-t border-slate-800 pt-4">
              <div>
                <p className="mb-1.5 text-xs font-medium text-emerald-300">
                  Matched skills
                </p>
                <SkillBadges skills={job.matchedSkills} variant="matched" />
              </div>
              {job.missingSkills.length > 0 ? (
                <div>
                  <p className="mb-1.5 text-xs font-medium text-amber-300">
                    Skill gaps
                  </p>
                  <SkillBadges skills={job.missingSkills} variant="missing" />
                </div>
              ) : null}
            </div>
          </section>

          <section className="rounded-xl border border-slate-800 bg-[#0f172a] p-5">
            <h2 className="text-sm font-semibold text-white">
              Eligibility check (sample)
            </h2>
            <p className="mt-1 text-xs text-slate-400">
              Verdict:{" "}
              <span className="font-mono text-slate-200">
                {job.eligibility.replace("_", " ")}
              </span>
            </p>
            <ul className="mt-4 space-y-2.5 text-xs">
              {job.eligibilityCriteria.map((criterion) => (
                <li
                  key={criterion.label}
                  className="rounded-lg border border-slate-800 bg-[#0a1122] p-3"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-medium text-slate-200">
                      {criterion.label}
                    </span>
                    <span
                      className={`font-semibold ${
                        criterion.passed === true
                          ? "text-emerald-300"
                          : criterion.passed === false
                            ? "text-rose-300"
                            : "text-amber-300"
                      }`}
                    >
                      {criterion.passed === true
                        ? "Pass"
                        : criterion.passed === false
                          ? "Fail"
                          : "Review"}
                    </span>
                  </div>
                  <p className="mt-1 text-slate-400">
                    Expected: {criterion.expected}
                  </p>
                  <p className="text-slate-400">Actual: {criterion.actual}</p>
                </li>
              ))}
            </ul>
          </section>
        </div>
      </div>
    </AppShell>
  );
}
