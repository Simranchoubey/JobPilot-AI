"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { AppShell } from "@/components/layout/app-shell";
import { DiscoveryJobCard } from "@/components/ui/discovery-job-card";
import { FilterPanel } from "@/components/ui/filter-panel";
import { SearchBar } from "@/components/ui/search-bar";
import { EmptyState, ErrorState, LoadingState } from "@/components/ui/states";
import {
  getJobFilterOptions,
  searchJobs,
  setJobSaved,
} from "@/features/jobs/jobs-api";
import type {
  JobFilterOptions,
  JobPage,
  JobSearchFilters,
  JobSummary,
} from "@/types/jobs";

const EMPTY_FILTER_OPTIONS: JobFilterOptions = {
  employmentTypes: [],
  workModes: [],
  experienceLevels: [],
  currencies: [],
  locations: [],
  statuses: [],
  skills: [],
  sources: [],
};

const DEFAULT_FILTERS: JobSearchFilters = {
  keyword: "",
  title: "",
  company: "",
  location: "",
  employmentType: "",
  workMode: "",
  experienceLevel: "",
  skills: [],
  minSalary: "",
  maxSalary: "",
  salaryCurrency: "",
  postedAfter: "",
  postedBefore: "",
  source: "",
  status: "ACTIVE",
};

const PAGE_SIZE = 10;

export default function DiscoverJobsPage() {
  const [keyword, setKeyword] = useState("");
  const [debouncedKeyword, setDebouncedKeyword] = useState("");
  const [filters, setFilters] = useState(DEFAULT_FILTERS);
  const [options, setOptions] = useState(EMPTY_FILTER_OPTIONS);
  const [results, setResults] = useState<JobPage | null>(null);
  const [sort, setSort] = useState("recent");
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [optionsError, setOptionsError] = useState<string | null>(null);
  const [savingJobId, setSavingJobId] = useState<string | null>(null);
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedKeyword(keyword), 300);
    return () => window.clearTimeout(timer);
  }, [keyword]);

  useEffect(() => {
    let active = true;
    getJobFilterOptions()
      .then((available) => {
        if (active) {
          setOptions(available);
          setOptionsError(null);
        }
      })
      .catch((cause: unknown) => {
        if (active) {
          setOptionsError(errorMessage(cause));
        }
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    searchJobs({ ...filters, keyword: debouncedKeyword }, sort, page, PAGE_SIZE)
      .then((response) => {
        if (active) {
          setResults(response);
        }
      })
      .catch((cause: unknown) => {
        if (active) {
          setError(errorMessage(cause));
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });
    return () => {
      active = false;
    };
  }, [filters, debouncedKeyword, sort, page, refresh]);

  async function toggleSave(job: JobSummary) {
    setSavingJobId(job.id);
    setError(null);
    try {
      await setJobSaved(job.id, !job.saved);
      setResults((previous) =>
        previous
          ? {
              ...previous,
              content: previous.content.map((item) =>
                item.id === job.id ? { ...item, saved: !job.saved } : item,
              ),
            }
          : previous,
      );
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setSavingJobId(null);
    }
  }

  function updateFilters(next: JobSearchFilters) {
    setFilters(next);
    setPage(0);
  }

  function resetFilters() {
    setKeyword("");
    setDebouncedKeyword("");
    setFilters(DEFAULT_FILTERS);
    setSort("recent");
    setPage(0);
  }

  return (
    <AppShell
      title="Discover jobs"
      subtitle="Search live listings from connected job sources"
      showMockBanner={false}
      actions={
        <Link
          href="/jobs/submit"
          className="rounded-lg bg-blue-600 px-3 py-2 text-xs font-medium text-white hover:bg-blue-500"
        >
          Submit a job link
        </Link>
      }
    >
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <SearchBar
          value={keyword}
          onChange={(value) => {
            setKeyword(value);
            setPage(0);
          }}
          placeholder="Search titles, companies, locations, or descriptions..."
          className="flex-1"
        />
        <div className="flex items-center gap-2">
          <label htmlFor="sort-jobs" className="text-xs text-slate-400">Sort by</label>
          <select
            id="sort-jobs"
            value={sort}
            onChange={(event) => {
              setSort(event.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-700 bg-[#0a1122] px-3 py-2.5 text-sm text-slate-100 focus:border-blue-500 focus:outline-none"
          >
            <option value="recent">Most recent</option>
            <option value="oldest">Oldest</option>
            <option value="salary_desc">Salary: high to low</option>
            <option value="salary_asc">Salary: low to high</option>
            <option value="title_asc">Title (A-Z)</option>
            <option value="company_asc">Company (A-Z)</option>
          </select>
        </div>
      </div>

      {optionsError ? (
        <p role="alert" className="text-sm text-amber-300">
          Filter options could not be loaded: {optionsError}
        </p>
      ) : null}
      {error ? (
        <ErrorState
          title="Could not load jobs"
          message={error}
          onRetry={() => setRefresh((value) => value + 1)}
        />
      ) : null}

      <div className="grid items-start gap-6 lg:grid-cols-4">
        <FilterPanel
          filters={filters}
          options={options}
          onChange={updateFilters}
          onReset={resetFilters}
        />

        <section className="min-w-0 space-y-4 lg:col-span-3" aria-label="Job results">
          <p aria-live="polite" className="text-xs text-slate-400">
            {loading
              ? "Searching live job listings..."
              : `Showing ${results?.content.length ?? 0} of ${results?.totalElements ?? 0} jobs`}
          </p>

          {loading ? (
            <LoadingState label="Loading job listings..." rows={3} />
          ) : error ? null : results?.content.length ? (
            <>
              <div className="space-y-4">
                {results.content.map((job) => (
                  <DiscoveryJobCard
                    key={job.id}
                    job={job}
                    saving={savingJobId === job.id}
                    onToggleSave={toggleSave}
                  />
                ))}
              </div>
              <Pagination
                page={page}
                totalPages={results.totalPages}
                totalElements={results.totalElements}
                onPageChange={setPage}
              />
            </>
          ) : (
            <EmptyState
              title="No jobs match these filters"
              description="Try changing your search or clearing some filters."
              action={
                <button
                  type="button"
                  onClick={resetFilters}
                  className="rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500"
                >
                  Clear search and filters
                </button>
              }
            />
          )}
        </section>
      </div>
    </AppShell>
  );
}

function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (page: number) => void;
}) {
  if (totalPages <= 1) {
    return null;
  }
  return (
    <nav aria-label="Job result pages" className="flex items-center justify-between border-t border-slate-800 pt-4">
      <p className="text-xs text-slate-400">{totalElements} results</p>
      <div className="flex items-center gap-3">
        <button
          type="button"
          disabled={page === 0}
          onClick={() => onPageChange(page - 1)}
          className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
        >
          Previous
        </button>
        <span aria-live="polite" className="text-xs text-slate-300">
          Page {page + 1} of {totalPages}
        </span>
        <button
          type="button"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
          className="rounded-md border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
        >
          Next
        </button>
      </div>
    </nav>
  );
}

function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "The request failed. Please try again.";
}
