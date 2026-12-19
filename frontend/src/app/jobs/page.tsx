"use client";

import { useMemo, useState } from "react";
import { AppShell } from "@/components/layout/app-shell";
import { FilterPanel, type JobFilters } from "@/components/ui/filter-panel";
import { JobCard } from "@/components/ui/job-card";
import { SearchBar } from "@/components/ui/search-bar";
import { EmptyState } from "@/components/ui/states";
import { useWorkspace } from "@/features/workspace/mock-store";

const DEFAULT_FILTERS: JobFilters = {
  workMode: "ALL",
  employmentType: "ALL",
  experienceLevel: "ALL",
  source: "ALL",
  minMatch: 0,
};

export default function DiscoverJobsPage() {
  const { jobs, savedJobIds, toggleSaveJob } = useWorkspace();
  const [query, setQuery] = useState("");
  const [filters, setFilters] = useState<JobFilters>(DEFAULT_FILTERS);
  const [sortBy, setSortBy] = useState<"match" | "title">("match");

  const availableSources = useMemo(
    () => Array.from(new Set(jobs.map((job) => job.primarySource))).sort(),
    [jobs],
  );

  const filteredJobs = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = jobs.filter((job) => {
      if (filters.workMode !== "ALL" && job.workMode !== filters.workMode) {
        return false;
      }
      if (
        filters.employmentType !== "ALL" &&
        job.employmentType !== filters.employmentType
      ) {
        return false;
      }
      if (
        filters.experienceLevel !== "ALL" &&
        job.experienceLevel !== filters.experienceLevel
      ) {
        return false;
      }
      if (filters.source !== "ALL" && job.primarySource !== filters.source) {
        return false;
      }
      if (job.matchScore < filters.minMatch) {
        return false;
      }
      if (!q) {
        return true;
      }
      const haystack = [
        job.title,
        job.company,
        job.location,
        job.primarySource,
        ...job.allSkills,
      ]
        .join(" ")
        .toLowerCase();
      return haystack.includes(q);
    });

    return list.sort((a, b) =>
      sortBy === "match"
        ? b.matchScore - a.matchScore
        : a.title.localeCompare(b.title),
    );
  }, [jobs, query, filters, sortBy]);

  return (
    <AppShell
      title="Discover jobs"
      subtitle="Search and filter multi-source listings (mock UI data)"
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <SearchBar value={query} onChange={setQuery} className="flex-1" />
        <div className="flex items-center gap-2">
          <label htmlFor="sort-jobs" className="text-xs text-slate-400">
            Sort by
          </label>
          <select
            id="sort-jobs"
            value={sortBy}
            onChange={(e) => setSortBy(e.target.value as "match" | "title")}
            className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2.5 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="match">Match score</option>
            <option value="title">Title (A-Z)</option>
          </select>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-4">
        <div className="lg:col-span-1">
          <FilterPanel
            filters={filters}
            sources={availableSources}
            onChange={setFilters}
            onReset={() => {
              setFilters(DEFAULT_FILTERS);
              setQuery("");
            }}
          />
        </div>

        <section className="space-y-4 lg:col-span-3" aria-label="Job results">
          <p className="text-xs text-slate-400">
            Showing{" "}
            <span className="font-semibold text-slate-200 tabular-nums">
              {filteredJobs.length}
            </span>{" "}
            of {jobs.length} sample jobs
          </p>

          {filteredJobs.length === 0 ? (
            <EmptyState
              title="No matching sample jobs"
              description="Try lowering the minimum match score or clearing one of the active filters."
              action={
                <button
                  type="button"
                  onClick={() => {
                    setFilters(DEFAULT_FILTERS);
                    setQuery("");
                  }}
                  className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
                >
                  Clear filters
                </button>
              }
            />
          ) : (
            <div className="space-y-4">
              {filteredJobs.map((job) => (
                <JobCard
                  key={job.id}
                  job={job}
                  saved={savedJobIds.includes(job.id)}
                  onToggleSave={toggleSaveJob}
                />
              ))}
            </div>
          )}
        </section>
      </div>
    </AppShell>
  );
}
