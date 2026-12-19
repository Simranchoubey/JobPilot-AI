"use client";

import { useMemo, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { JobCard } from "@/components/ui/job-card";
import { EmptyState } from "@/components/ui/states";
import { useWorkspace } from "@/features/workspace/mock-store";

export default function RecommendedJobsPage() {
  const { jobs, savedJobIds, toggleSaveJob } = useWorkspace();
  const [eligibleOnly, setEligibleOnly] = useState(true);
  const [minScore, setMinScore] = useState(70);

  const recommended = useMemo(() => {
    return jobs
      .filter((job) => job.riskLevel === "LOW")
      .filter((job) => job.matchScore >= minScore)
      .filter((job) =>
        eligibleOnly
          ? job.eligibility === "ELIGIBLE" ||
            job.eligibility === "PARTIALLY_ELIGIBLE"
          : true,
      )
      .sort((a, b) => b.matchScore - a.matchScore);
  }, [jobs, eligibleOnly, minScore]);

  return (
    <AppShell
      title="Recommended jobs"
      subtitle="Ranked by sample match score, eligibility, and risk filtering"
    >
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-800 bg-[#0a1122] px-4 py-3.5">
        <label className="inline-flex cursor-pointer items-center gap-2.5 text-sm text-slate-200">
          <input
            type="checkbox"
            checked={eligibleOnly}
            onChange={(e) => setEligibleOnly(e.target.checked)}
            className="h-4 w-4 rounded border-slate-600 bg-slate-900 accent-blue-600"
          />
          <span>Show eligible or partially eligible roles only</span>
        </label>

        <div className="flex items-center gap-3 text-xs text-slate-300">
          <label htmlFor="rec-min-score">Min match</label>
          <input
            id="rec-min-score"
            type="range"
            min={40}
            max={90}
            step={5}
            value={minScore}
            onChange={(e) => setMinScore(Number(e.target.value))}
            className="w-28 accent-blue-500"
          />
          <span className="w-9 font-semibold text-blue-300 tabular-nums">
            {minScore}%
          </span>
        </div>
      </div>

      {recommended.length === 0 ? (
        <EmptyState
          title="No recommendations at this threshold"
          description="Lower the minimum match slider or uncheck eligibility filtering to inspect more sample postings."
        />
      ) : (
        <div className="space-y-4">
          {recommended.map((job) => (
            <JobCard
              key={job.id}
              job={job}
              saved={savedJobIds.includes(job.id)}
              onToggleSave={toggleSaveJob}
              showReasons
            />
          ))}
        </div>
      )}
    </AppShell>
  );
}
