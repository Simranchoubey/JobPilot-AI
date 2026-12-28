import type { Page, Route } from "@playwright/test";
import type { JobDetails, JobFilterOptions, JobPage, JobSummary } from "../src/types/jobs";

export const firstJob: JobSummary = {
  id: "11111111-1111-4111-8111-111111111111",
  title: "Backend Engineer",
  companyName: "Acme Systems",
  location: "Remote, India",
  workMode: "REMOTE",
  employmentType: "INTERNSHIP",
  experienceLevel: "INTERN",
  minExperienceYears: 0,
  maxExperienceYears: 1,
  salaryMin: 55000,
  salaryMax: 65000,
  salaryCurrency: "INR",
  salaryPeriod: "MONTHLY",
  description: "Build and maintain API services with the platform team.",
  status: "ACTIVE",
  postedAt: "2026-12-22T10:00:00Z",
  firstSeenAt: "2026-12-22T10:00:00Z",
  lastSeenAt: "2026-12-23T10:00:00Z",
  sourceName: "Greenhouse",
  applicationUrl: "https://careers.acme.example/apply?job=backend",
  sourceCount: 1,
  saved: false,
  skills: ["Java", "PostgreSQL"],
};

export const secondJob: JobSummary = {
  ...firstJob,
  id: "22222222-2222-4222-8222-222222222222",
  title: "Platform Engineer",
  companyName: "Northwind",
  workMode: "HYBRID",
  employmentType: "FULL_TIME",
  experienceLevel: "MID",
  salaryMin: 90000,
  salaryMax: 120000,
  sourceName: "Lever",
  applicationUrl: "https://jobs.northwind.example/apply?job=platform",
  skills: ["Go", "Kubernetes"],
};

export const options: JobFilterOptions = {
  employmentTypes: ["FULL_TIME", "INTERNSHIP"],
  workModes: ["HYBRID", "REMOTE"],
  experienceLevels: ["INTERN", "MID"],
  currencies: ["INR"],
  locations: ["Remote, India", "Bengaluru, India"],
  statuses: ["ACTIVE", "CLOSED", "EXPIRED"],
  skills: ["Go", "Java", "Kubernetes", "PostgreSQL"],
  sources: [
    { code: "GREENHOUSE", name: "Greenhouse" },
    { code: "LEVER", name: "Lever" },
  ],
};

export function pageResponse(
  content: JobSummary[],
  page = 0,
  totalElements = content.length,
  totalPages = 1,
): JobPage {
  return { content, page, size: 10, totalElements, totalPages, sort: "recent" };
}

export function detailsResponse(job: JobSummary = firstJob): JobDetails {
  return {
    id: job.id,
    title: job.title,
    companyName: job.companyName,
    location: job.location,
    workMode: job.workMode,
    employmentType: job.employmentType,
    experienceLevel: job.experienceLevel,
    minExperienceYears: job.minExperienceYears,
    maxExperienceYears: job.maxExperienceYears,
    salaryMin: job.salaryMin,
    salaryMax: job.salaryMax,
    salaryCurrency: job.salaryCurrency,
    salaryPeriod: job.salaryPeriod,
    description: job.description,
    status: job.status,
    postedAt: job.postedAt,
    firstSeenAt: job.firstSeenAt,
    lastSeenAt: job.lastSeenAt,
    saved: job.saved,
    skills: job.skills,
    sources: [
      {
        id: "33333333-3333-4333-8333-333333333333",
        sourceName: job.sourceName,
        sourceType: "GREENHOUSE",
        url: "https://boards.greenhouse.io/acme/jobs/backend",
        applicationUrl: job.applicationUrl,
        attribution: "Acme Systems via Greenhouse",
        primary: true,
      },
    ],
  };
}

export async function mockAuthenticatedSession(page: Page) {
  await page.route("**/api/auth/csrf", (route) =>
    json(route, { headerName: "X-CSRF-TOKEN", token: "e2e-csrf-token" }),
  );
  await page.route("**/api/auth/me", (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({
        id: "44444444-4444-4444-8444-444444444444",
        email: "candidate@example.test",
        fullName: "Test Candidate",
        role: "CANDIDATE",
        accountStatus: "ACTIVE",
        createdAt: "2026-01-01T00:00:00Z",
      }),
    }),
  );
  await page.route("**/api/auth/refresh", (route) =>
    json(route, { detail: "No active session found." }, 401),
  );
  await page.route("**/api/jobs/filters", (route) => json(route, options));
}

export async function json(route: Route, body: unknown, status = 200) {
  await route.fulfill({
    status,
    contentType: "application/json",
    body: JSON.stringify(body),
  });
}
