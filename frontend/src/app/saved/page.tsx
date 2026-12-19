"use client";

import { useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { JobCard } from "@/components/ui/job-card";
import { EmptyState } from "@/components/ui/states";
import { useWorkspace } from "@/features/workspace/mock-store";
import type { MockJob } from "@/types/workspace";

export default function SavedJobsPage() {
  const {
    jobs,
    savedJobIds,
    applications,
    toggleSaveJob,
    addApplicationFromJob,
  } = useWorkspace();
  const [pendingUnsave, setPendingUnsave] = useState<MockJob | null>(null);

  const savedJobs = jobs.filter((job) => savedJobIds.includes(job.id));

  return (
    <AppShell
      title="Saved jobs"
      subtitle={`${savedJobs.length} bookmarked sample roles`}
    >
      {savedJobs.length === 0 ? (
        <EmptyState
          title="No saved jobs"
          description="Bookmark roles from Discover jobs or Recommended jobs to compare them here."
          action={
            <Link
              href="/jobs"
              className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
            >
              Browse Discover jobs
            </Link>
          }
        />
      ) : (
        <div className="space-y-4">
          {savedJobs.map((job) => {
            const tracked = applications.some((app) => app.jobId === job.id);
            return (
              <div key={job.id} className="space-y-2">
                <JobCard
                  job={job}
                  saved
                  onToggleSave={() => setPendingUnsave(job)}
                />
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    disabled={tracked}
                    onClick={() => addApplicationFromJob(job, "SAVED")}
                    className="rounded-md border border-slate-700 bg-[#0a1122] px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-slate-800 disabled:border-emerald-500/30 disabled:bg-emerald-500/10 disabled:text-emerald-300"
                  >
                    {tracked ? "Tracked in Applications" : "Move to tracker"}
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <ConfirmDialog
        open={Boolean(pendingUnsave)}
        title="Remove saved job?"
        description={`Remove "${pendingUnsave?.title ?? ""}" from your saved list?`}
        confirmLabel="Remove"
        destructive
        onCancel={() => setPendingUnsave(null)}
        onConfirm={() => {
          if (pendingUnsave) {
            toggleSaveJob(pendingUnsave.id);
          }
          setPendingUnsave(null);
        }}
      />
    </AppShell>
  );
}
