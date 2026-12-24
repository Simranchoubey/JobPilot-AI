"use client";

import { useState } from "react";
import type { JobFilterOptions, JobSearchFilters } from "@/types/jobs";

interface FilterPanelProps {
  filters: JobSearchFilters;
  options: JobFilterOptions;
  onChange: (next: JobSearchFilters) => void;
  onReset: () => void;
}

export function FilterPanel({
  filters,
  options,
  onChange,
  onReset,
}: FilterPanelProps) {
  const [mobileOpen, setMobileOpen] = useState(false);

  function update<K extends keyof JobSearchFilters>(
    key: K,
    value: JobSearchFilters[K],
  ) {
    onChange({ ...filters, [key]: value });
  }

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
        <TextFilter id="filter-title" label="Job title" value={filters.title}
          onChange={(value) => update("title", value)} />
        <TextFilter id="filter-company" label="Company" value={filters.company}
          onChange={(value) => update("company", value)} />

        <TextFilter id="filter-location" label="Location" value={filters.location}
          suggestions={options.locations}
          onChange={(value) => update("location", value)} />
        <SelectFilter
          id="filter-employment-type"
          label="Employment type"
          value={filters.employmentType}
          options={values(options.employmentTypes, {
            INTERNSHIP: "Internship",
            FULL_TIME: "Full-time",
            PART_TIME: "Part-time",
            CONTRACT: "Contract",
            FELLOWSHIP: "Fellowship",
          })}
          allLabel="All types"
          onChange={(value) => update("employmentType", value)}
        />
        <SelectFilter
          id="filter-work-mode"
          label="Work mode"
          value={filters.workMode}
          options={values(options.workModes, {
            REMOTE: "Remote",
            HYBRID: "Hybrid",
            ONSITE: "Onsite",
          })}
          allLabel="All modes"
          onChange={(value) => update("workMode", value)}
        />
        <SelectFilter
          id="filter-experience"
          label="Experience"
          value={filters.experienceLevel}
          options={values(options.experienceLevels, {
            INTERN: "Intern",
            ENTRY: "Entry level",
            MID: "Mid level",
            SENIOR: "Senior",
            LEAD: "Lead",
          })}
          allLabel="All levels"
          onChange={(value) => update("experienceLevel", value)}
        />
        <SelectFilter
          id="filter-status"
          label="Listing status"
          value={filters.status}
          options={values(options.statuses, {
            ACTIVE: "Active",
            EXPIRED: "Expired",
            CLOSED: "Closed",
          })}
          allLabel="All statuses"
          onChange={(value) => update("status", value || "ALL")}
        />
        <SelectFilter
          id="filter-source"
          label="Source"
          value={filters.source}
          options={options.sources.map((source) => [source.code, source.name])}
          allLabel="All sources"
          onChange={(value) => update("source", value)}
        />

        <fieldset>
          <legend className="block text-xs font-medium text-slate-400">Salary or stipend</legend>
          <div className="mt-1.5 grid grid-cols-2 gap-2">
            <label className="sr-only" htmlFor="filter-min-salary">Minimum salary</label>
            <input
              id="filter-min-salary"
              type="number"
              min="0"
              inputMode="decimal"
              placeholder="Minimum"
              value={filters.minSalary}
              onChange={(event) => update("minSalary", event.target.value)}
              className="min-w-0 rounded-lg border border-slate-700 bg-[#0f172a] px-2.5 py-2 text-sm text-slate-100 placeholder-slate-500 focus:border-blue-500 focus:outline-none"
            />
            <label className="sr-only" htmlFor="filter-max-salary">Maximum salary</label>
            <input
              id="filter-max-salary"
              type="number"
              min="0"
              inputMode="decimal"
              placeholder="Maximum"
              value={filters.maxSalary}
              onChange={(event) => update("maxSalary", event.target.value)}
              className="min-w-0 rounded-lg border border-slate-700 bg-[#0f172a] px-2.5 py-2 text-sm text-slate-100 placeholder-slate-500 focus:border-blue-500 focus:outline-none"
            />
          </div>
          <label htmlFor="filter-currency" className="sr-only">Salary currency</label>
          <select
            id="filter-currency"
            value={filters.salaryCurrency}
            onChange={(event) => update("salaryCurrency", event.target.value)}
            className="mt-2 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="">Any currency</option>
            {options.currencies.map((currency) => (
              <option key={currency} value={currency}>{currency}</option>
            ))}
          </select>
        </fieldset>

        <fieldset>
          <legend className="block text-xs font-medium text-slate-400">Posting date</legend>
          <label htmlFor="filter-posted-after" className="sr-only">Posted after</label>
          <input
            id="filter-posted-after"
            type="date"
            value={filters.postedAfter}
            onChange={(event) => update("postedAfter", event.target.value)}
            className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          />
          <label htmlFor="filter-posted-before" className="sr-only">Posted before</label>
          <input
            id="filter-posted-before"
            type="date"
            value={filters.postedBefore}
            onChange={(event) => update("postedBefore", event.target.value)}
            className="mt-2 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          />
        </fieldset>

        {options.skills.length > 0 ? (
          <fieldset>
            <legend className="block text-xs font-medium text-slate-400">Skills (match all)</legend>
            <div className="mt-2 max-h-44 space-y-2 overflow-y-auto">
              {options.skills.map((skill) => (
                <label key={skill} className="flex items-center gap-2 text-xs text-slate-300">
                  <input
                    type="checkbox"
                    checked={filters.skills.includes(skill)}
                    onChange={(event) => {
                      const next = event.target.checked
                        ? [...filters.skills, skill]
                        : filters.skills.filter((selected) => selected !== skill);
                      update("skills", next);
                    }}
                    className="h-3.5 w-3.5 rounded border-slate-600 bg-slate-900 accent-blue-600"
                  />
                  {skill}
                </label>
              ))}
            </div>
          </fieldset>
        ) : null}
      </div>
    </aside>
  );
}

function TextFilter({
  id,
  label,
  value,
  suggestions = [],
  onChange,
}: {
  id: string;
  label: string;
  value: string;
  suggestions?: string[];
  onChange: (value: string) => void;
}) {
  return (
    <div>
      <label htmlFor={id} className="block text-xs font-medium text-slate-400">{label}</label>
      <input
        id={id}
        list={suggestions.length > 0 ? `${id}-options` : undefined}
        type="search"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 placeholder-slate-500 focus:border-blue-500 focus:outline-none"
      />
      {suggestions.length > 0 ? (
        <datalist id={`${id}-options`}>
          {suggestions.map((suggestion) => <option key={suggestion} value={suggestion} />)}
        </datalist>
      ) : null}
    </div>
  );
}

function SelectFilter({
  id,
  label,
  value,
  options,
  allLabel,
  onChange,
}: {
  id: string;
  label: string;
  value: string;
  options: [string, string][];
  allLabel: string;
  onChange: (value: string) => void;
}) {
  return (
    <div>
      <label htmlFor={id} className="block text-xs font-medium text-slate-400">{label}</label>
      <select
        id={id}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className="mt-1.5 w-full rounded-lg border border-slate-700 bg-[#0f172a] px-3 py-2 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
      >
        <option value="">{allLabel}</option>
        {options.map(([optionValue, optionLabel]) => (
          <option key={optionValue} value={optionValue}>{optionLabel}</option>
        ))}
      </select>
    </div>
  );
}

function values(
  available: string[],
  labels: Record<string, string>,
): [string, string][] {
  return (available.length > 0 ? available : Object.keys(labels))
    .map((value) => [value, labels[value] ?? value]);
}
