"use client";

import { useState } from "react";

export interface JobFilters {
  workMode: string;
  employmentType: string;
  experienceLevel: string;
  source: string;
  minMatch: number;
}

interface FilterPanelProps {
  filters: JobFilters;
  sources: string[];
  onChange: (next: JobFilters) => void;
  onReset: () => void;
}

export function FilterPanel({
  filters,
  sources,
  onChange,
  onReset,
}: FilterPanelProps) {
  const [mobileOpen, setMobileOpen] = useState(false);

  return (
    <aside
      aria-label="Job filters"
      className="rounded-xl border border-slate-800 bg-[#0a1122] p-4"
    >
      <div className="flex items-center justify-between gap-2">
        <h2 className="text-sm font-semibold text-slate-100">Filters</h2>
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onReset}
            className="text-xs font-medium text-blue-400 hover:text-blue-300 focus-visible:underline focus-visible:outline-none"
          >
            Reset
          </button>
          <button
            type="button"
            onClick={() => setMobileOpen((prev) => !prev)}
            aria-expanded={mobileOpen}
            aria-controls="job-filter-controls"
            className="rounded-md border border-slate-700 px-2 py-1 text-xs font-medium text-slate-300 hover:bg-slate-800 lg:hidden"
          >
            {mobileOpen ? "Hide" : "Show"}
          </button>
        </div>
      </div>

      <div
        id="job-filter-controls"
        className={`${mobileOpen ? "mt-4 block" : "hidden"} space-y-4 lg:mt-4 lg:block`}
      >
        <div>
          <label
            htmlFor="filter-work-mode"
            className="block text-xs font-medium text-slate-400"
          >
            Work mode
          </label>
          <select
            id="filter-work-mode"
            value={filters.workMode}
            onChange={(e) => onChange({ ...filters, workMode: e.target.value })}
            className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="ALL">All modes</option>
            <option value="REMOTE">Remote</option>
            <option value="HYBRID">Hybrid</option>
            <option value="ONSITE">Onsite</option>
          </select>
        </div>

        <div>
          <label
            htmlFor="filter-employment-type"
            className="block text-xs font-medium text-slate-400"
          >
            Employment type
          </label>
          <select
            id="filter-employment-type"
            value={filters.employmentType}
            onChange={(e) =>
              onChange({ ...filters, employmentType: e.target.value })
            }
            className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="ALL">All types</option>
            <option value="INTERNSHIP">Internship</option>
            <option value="FULL_TIME">Full-time</option>
            <option value="PART_TIME">Part-time</option>
            <option value="CONTRACT">Contract</option>
          </select>
        </div>

        <div>
          <label
            htmlFor="filter-experience"
            className="block text-xs font-medium text-slate-400"
          >
            Experience level
          </label>
          <select
            id="filter-experience"
            value={filters.experienceLevel}
            onChange={(e) =>
              onChange({ ...filters, experienceLevel: e.target.value })
            }
            className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="ALL">All levels</option>
            <option value="INTERN">Intern</option>
            <option value="ENTRY">Entry level</option>
            <option value="MID">Mid level</option>
            <option value="SENIOR">Senior</option>
          </select>
        </div>

        <div>
          <label
            htmlFor="filter-source"
            className="block text-xs font-medium text-slate-400"
          >
            Source
          </label>
          <select
            id="filter-source"
            value={filters.source}
            onChange={(e) => onChange({ ...filters, source: e.target.value })}
            className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="ALL">All sources</option>
            {sources.map((src) => (
              <option key={src} value={src}>
                {src}
              </option>
            ))}
          </select>
        </div>

        <div>
          <div className="flex items-center justify-between text-xs">
            <label
              htmlFor="filter-min-match"
              className="font-medium text-slate-400"
            >
              Min match score
            </label>
            <span className="font-semibold text-blue-300 tabular-nums">
              {filters.minMatch}%
            </span>
          </div>
          <input
            id="filter-min-match"
            type="range"
            min={0}
            max={95}
            step={5}
            value={filters.minMatch}
            onChange={(e) =>
              onChange({ ...filters, minMatch: Number(e.target.value) })
            }
            className="mt-2 w-full accent-blue-500"
          />
        </div>
      </div>
    </aside>
  );
}
