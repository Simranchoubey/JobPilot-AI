"use client";

import Link from "next/link";
import { IconBookmark, IconExternalLink } from "@/components/ui/icons";
import type { JobSummary } from "@/types/jobs";

interface DiscoveryJobCardProps {
  job: JobSummary;
  saving?: boolean;
  onToggleSave: (job: JobSummary) => void;
}

export function DiscoveryJobCard({
  job,
  saving = false,
  onToggleSave,
}: DiscoveryJobCardProps) {
  return (
    <article
      data-testid="job-card"
      className="rounded-xl border border-slate-800/90 bg-[#0f172a] p-5 transition hover:border-blue-500/50"
    >
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2 text-[11px]">
            <span className="rounded-md border border-slate-700 bg-slate-800/70 px-2 py-0.5 text-slate-300">
              {job.sourceName || "Job board"}
            </span>
            <span className="rounded-md border border-emerald-500/30 bg-emerald-500/10 px-2 py-0.5 text-emerald-300">
              {job.status}
            </span>
            {job.sourceCount > 1 ? (
              <span className="text-slate-400">{job.sourceCount} sources</span>
            ) : null}
          </div>
          <h2 className="mt-2.5 text-base font-semibold tracking-tight text-slate-50">
            <Link
              href={`/jobs/${job.id}`}
              className="hover:text-blue-300 focus-visible:underline focus-visible:outline-none"
            >
              {job.title}
            </Link>
          </h2>
          <p className="mt-0.5 text-sm text-slate-300">{job.companyName}</p>
        </div>

        <button
          type="button"
          onClick={() => onToggleSave(job)}
          disabled={saving}
          aria-label={job.saved ? `Remove ${job.title} from saved` : `Save ${job.title}`}
          aria-pressed={job.saved}
          className={`shrink-0 rounded-lg border p-2 transition focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none disabled:cursor-wait disabled:opacity-60 ${
            job.saved
              ? "border-blue-500/40 bg-blue-500/15 text-blue-300"
              : "border-slate-700 bg-slate-900/70 text-slate-400 hover:text-slate-100"
          }`}
        >
          <IconBookmark className="h-4 w-4" filled={job.saved} />
        </button>
      </div>

      <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
        <span>{job.location || "Location not listed"}</span>
        <span>{label(job.workMode)}</span>
        <span>{label(job.employmentType)}</span>
        <span>{label(job.experienceLevel)} experience</span>
        <span className="font-medium text-slate-200 tabular-nums">
          {formatSalary(job)}
        </span>
        <span>{formatPostedDate(job.postedAt)}</span>
      </div>

      <p className="mt-3 line-clamp-3 text-sm leading-relaxed text-slate-300/90">
        {job.description || "No description provided."}
      </p>

      {job.skills.length > 0 ? (
        <ul aria-label="Required skills" className="mt-3 flex flex-wrap gap-1.5">
          {job.skills.slice(0, 8).map((skill) => (
            <li
              key={skill}
              className="rounded-md border border-slate-700 bg-slate-900/70 px-2 py-1 text-[11px] text-slate-300"
            >
              {skill}
            </li>
          ))}
        </ul>
      ) : null}

      <div className="mt-4 flex items-center justify-between border-t border-slate-800/80 pt-3">
        <a
          href={job.applicationUrl}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center gap-1.5 text-xs font-medium text-blue-400 hover:text-blue-300"
        >
          Apply at source
          <IconExternalLink className="h-3.5 w-3.5" />
        </a>
        <Link
          href={`/jobs/${job.id}`}
          className="text-xs font-medium text-blue-400 hover:text-blue-300 focus-visible:underline focus-visible:outline-none"
        >
          Job details
        </Link>
      </div>
    </article>
  );
}

function label(value: string): string {
  return value.toLowerCase().replaceAll("_", " ");
}

function formatPostedDate(value: string | null): string {
  if (!value) {
    return "Posting date not reported";
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Posting date not reported"
    : `Posted ${new Intl.DateTimeFormat(undefined, { dateStyle: "medium" }).format(date)}`;
}

function formatSalary(job: JobSummary): string {
  if (job.salaryMin === null && job.salaryMax === null) {
    return "Pay not listed";
  }
  const currency = job.salaryCurrency?.trim();
  const format = (value: number) => {
    if (!currency) {
      return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value);
    }
    try {
      return new Intl.NumberFormat(undefined, {
        style: "currency",
        currency,
        maximumFractionDigits: 0,
      }).format(value);
    } catch {
      return `${currency} ${new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value)}`;
    }
  };
  const amount =
    job.salaryMin !== null && job.salaryMax !== null
      ? `${format(job.salaryMin)} - ${format(job.salaryMax)}`
      : format(job.salaryMin ?? job.salaryMax ?? 0);
  const period = job.salaryPeriod
    ? ` / ${label(job.salaryPeriod)}`
    : "";
  return `${amount}${period}`;
}
