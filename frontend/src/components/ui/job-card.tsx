"use client";

import Link from "next/link";
import { IconAlertTriangle, IconBookmark } from "@/components/ui/icons";
import { MatchScoreIndicator } from "@/components/ui/match-score-indicator";
import { SkillBadges } from "@/components/ui/skill-badges";
import type { EligibilityVerdict, MockJob } from "@/types/workspace";

const ELIGIBILITY_BADGES: Record<
  EligibilityVerdict,
  { label: string; classes: string }
> = {
  ELIGIBLE: {
    label: "Eligible",
    classes: "border-emerald-500/30 bg-emerald-500/10 text-emerald-300",
  },
  PARTIALLY_ELIGIBLE: {
    label: "Partial",
    classes: "border-amber-500/30 bg-amber-500/10 text-amber-300",
  },
  INELIGIBLE: {
    label: "Ineligible",
    classes: "border-rose-500/30 bg-rose-500/10 text-rose-300",
  },
  NEEDS_REVIEW: {
    label: "Needs review",
    classes: "border-slate-600 bg-slate-800 text-slate-300",
  },
};

interface JobCardProps {
  job: MockJob;
  saved: boolean;
  onToggleSave: (jobId: string) => void;
  showReasons?: boolean;
}

export function JobCard({
  job,
  saved,
  onToggleSave,
  showReasons = false,
}: JobCardProps) {
  const eligibility = ELIGIBILITY_BADGES[job.eligibility];

  return (
    <article className="group rounded-xl border border-slate-800/90 bg-[#0f172a] p-5 transition hover:border-blue-500/50 hover:bg-[#111c33]">
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex rounded-md border border-slate-700/80 bg-slate-800/70 px-2 py-0.5 text-[11px] font-medium text-slate-300">
              {job.primarySource}
            </span>
            <span
              className={`inline-flex rounded-md border px-2 py-0.5 text-[11px] font-medium ${eligibility.classes}`}
            >
              {eligibility.label}
            </span>
            {job.riskLevel !== "LOW" ? (
              <span className="inline-flex items-center gap-1 rounded-md border border-rose-500/35 bg-rose-500/12 px-2 py-0.5 text-[11px] font-medium text-rose-300">
                <IconAlertTriangle className="h-3 w-3" />
                {job.riskLevel} risk
              </span>
            ) : null}
          </div>

          <h3 className="mt-2.5 text-base font-semibold tracking-tight text-slate-50">
            <Link
              href={`/jobs/${job.id}`}
              className="hover:text-blue-300 focus-visible:underline focus-visible:outline-none"
            >
              {job.title}
            </Link>
          </h3>
          <p className="mt-0.5 text-sm text-slate-300">{job.company}</p>
        </div>

        <div className="flex shrink-0 items-center gap-2">
          <MatchScoreIndicator score={job.matchScore} size="md" />
          <button
            type="button"
            onClick={() => onToggleSave(job.id)}
            aria-label={saved ? `Remove ${job.title} from saved` : `Save ${job.title}`}
            aria-pressed={saved}
            className={`rounded-lg border p-2 transition focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none ${
              saved
                ? "border-blue-500/40 bg-blue-500/15 text-blue-300"
                : "border-slate-700 bg-slate-900/70 text-slate-400 hover:border-slate-600 hover:text-slate-100"
            }`}
          >
            <IconBookmark className="h-4 w-4" filled={saved} />
          </button>
        </div>
      </div>

      <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
        <span>{job.location}</span>
        <span>{job.workMode}</span>
        <span>{job.employmentType.replace("_", " ")}</span>
        <span className="font-medium text-slate-200 tabular-nums">
          {job.salaryLabel}
        </span>
        <span>{job.postedLabel}</span>
      </div>

      <p className="mt-3 text-sm leading-relaxed text-slate-300/90">
        {job.summary}
      </p>

      <div className="mt-4 flex flex-wrap items-center gap-2">
        <SkillBadges skills={job.matchedSkills} variant="matched" maxVisible={4} />
        {job.missingSkills.length > 0 ? (
          <SkillBadges
            skills={job.missingSkills}
            variant="missing"
            maxVisible={2}
          />
        ) : null}
      </div>

      {showReasons && job.recommendationReasons.length > 0 ? (
        <div className="mt-4 rounded-lg border border-blue-500/20 bg-blue-500/5 px-3 py-2">
          <p className="text-[11px] font-medium uppercase tracking-wide text-blue-300">
            Why recommended (sample)
          </p>
          <ul className="mt-1 list-inside list-disc space-y-0.5 text-xs text-slate-300">
            {job.recommendationReasons.map((reason) => (
              <li key={reason}>{reason}</li>
            ))}
          </ul>
        </div>
      ) : null}

      <div className="mt-4 flex items-center justify-between border-t border-slate-800/80 pt-3">
        <span className="text-[11px] text-slate-500">Sample listing</span>
        <Link
          href={`/jobs/${job.id}`}
          className="text-xs font-medium text-blue-400 hover:text-blue-300 focus-visible:underline focus-visible:outline-none"
        >
          View details & analysis →
        </Link>
      </div>
    </article>
  );
}
