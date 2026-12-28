import { expect, test } from "@playwright/test";
import { json, mockAuthenticatedSession } from "./fixtures";

const sourceId = "99999999-9999-4999-8999-999999999999";
const jobId = "88888888-8888-4888-8888-888888888888";
const runId = "77777777-7777-4777-8777-777777777777";

function dashboardResponse(enabled = true, jobsMarkedForReview = 0) {
  return {
    metrics: {
      registeredUsers: 134,
      activeJobs: 82,
      newJobs24Hours: 9,
      duplicateRecords: 17,
      expiredJobs: 26,
      failedIngestionRuns30Days: 2,
      suspiciousReports: 5,
      pendingRiskReviews: 3,
      apiErrors24Hours: 4,
      jobsMarkedForReview,
    },
    usage: {
      activeUsers: 121,
      trackedApplications: 58,
      savedJobs: 74,
      resumes: 36,
      newUsers30Days: 12,
    },
    sources: [{
      id: sourceId,
      code: "gh-acme",
      name: "Acme careers",
      sourceType: "GREENHOUSE",
      boardIdentifier: "acme",
      enabled,
      connectorAvailable: true,
      jobCount: 29,
      activeJobCount: 18,
      newJobs24Hours: 3,
      lastSyncedAt: "2026-12-28T08:00:00Z",
      latestRunAt: "2026-12-28T08:00:00Z",
      latestRunStatus: "SUCCEEDED",
      health: enabled ? "HEALTHY" : "PAUSED",
      latestErrorSummary: null,
    }],
    dailyActivity: [{
      day: "2026-12-28",
      fetched: 8,
      created: 3,
      duplicates: 2,
      errors: 0,
    }],
    recentIngestion: [{
      id: runId,
      sourceName: "Acme careers",
      sourceType: "GREENHOUSE",
      boardIdentifier: "acme",
      triggerType: "SCHEDULED",
      status: "SUCCEEDED",
      fetched: 8,
      created: 3,
      updated: 1,
      duplicates: 2,
      reviewRequired: 0,
      errors: 0,
      errorSummary: null,
      startedAt: "2026-12-28T08:00:00Z",
      finishedAt: "2026-12-28T08:00:05Z",
    }],
    recentApiErrors: [],
    recentAdminActions: [],
  };
}

async function prepareAdminPage(page: Parameters<typeof mockAuthenticatedSession>[0]) {
  await mockAuthenticatedSession(page);
  await page.route("**/api/auth/me", (route) =>
    json(route, {
      id: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
      email: "admin@example.test",
      fullName: "JobPilot Admin",
      role: "ADMIN",
      accountStatus: "ACTIVE",
      createdAt: "2026-01-01T00:00:00Z",
    }),
  );
  await page.route("**/api/admin/access-check", (route) =>
    json(route, { status: "ok", role: "ADMIN", email: "admin@example.test" }),
  );
  await page.route("**/api/admin/job-risk-assessments/unassessed-jobs", (route) =>
    json(route, [{
      jobId,
      title: "Platform Engineer",
      companyName: "Northwind",
      applicationUrl: "https://jobs.northwind.example/apply",
    }]),
  );
  await page.route("**/api/admin/job-risk-assessments", (route) => json(route, []));
}

test("renders operational metrics and controls sources using backend data", async ({ page }) => {
  await prepareAdminPage(page);
  let enabled = true;
  await page.route("**/api/admin/dashboard", (route) =>
    json(route, dashboardResponse(enabled)),
  );
  await page.route(`**/api/admin/sources/${sourceId}`, async (route) => {
    const body = route.request().postDataJSON() as { enabled: boolean };
    enabled = body.enabled;
    return json(route, { sourceId, enabled });
  });
  await page.route(`**/api/admin/sources/${sourceId}/ingestions`, (route) =>
    json(route, { logId: runId, status: "STARTED" }, 202),
  );

  await page.goto("/admin");
  await expect(page.getByText("134", { exact: true })).toBeVisible();
  await expect(page.getByText("82", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "New jobs collected by day" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Jobs collected by source" })).toBeVisible();
  const sourceTable = page.getByRole("table", { name: "Database job source connectors" });
  const sourceRow = sourceTable.getByRole("row", { name: /Acme careers/ });
  await expect(sourceRow).toContainText("29 / 18 / 3");
  await expect(sourceRow).toContainText("HEALTHY");

  await sourceRow.getByRole("button", { name: "Disable" }).click();
  await page.getByRole("button", { name: "Confirm", exact: true }).click();
  await expect(sourceTable.getByRole("row", { name: /Acme careers/ }).getByRole("button", { name: "Enable" }))
    .toBeVisible();

  await sourceTable.getByRole("row", { name: /Acme careers/ }).getByRole("button", { name: "Enable" }).click();
  await page.getByRole("button", { name: "Confirm", exact: true }).click();
  await sourceTable.getByRole("row", { name: /Acme careers/ }).getByRole("button", { name: "Ingest now" }).click();
  await page.getByRole("button", { name: "Start ingestion" }).click();
  await expect(page.getByText(
    `Ingestion queued for Acme careers. Run ID: ${runId}`,
    { exact: true },
  )).toBeVisible();
});

test("marks a job for review only after an administrator supplies a reason", async ({ page }) => {
  await prepareAdminPage(page);
  let marked = false;
  await page.route("**/api/admin/dashboard", (route) =>
    json(route, dashboardResponse(true, marked ? 1 : 0)),
  );
  await page.route(`**/api/admin/jobs/${jobId}/mark-for-review`, async (route) => {
    const body = route.request().postDataJSON() as { notes: string };
    expect(body.notes).toBe("Verify the company website and recruiter email.");
    marked = true;
    return json(route, {
      jobId,
      title: "Platform Engineer",
      companyName: "Northwind",
      status: "NEEDS_REVIEW",
    });
  });
  await page.route("**/api/admin/job-risk-assessments/unassessed-jobs", (route) =>
    json(route, marked ? [] : [{
      jobId,
      title: "Platform Engineer",
      companyName: "Northwind",
      applicationUrl: "https://jobs.northwind.example/apply",
    }]),
  );

  await page.goto("/admin");
  await page.getByRole("button", { name: "Mark for review" }).click();
  await expect(page.getByText("Add a review note for Platform Engineer")).toBeVisible();
  await page.getByLabel("Reason to mark Platform Engineer for review").fill(
    "Verify the company website and recruiter email.",
  );
  await page.getByRole("button", { name: "Mark for review" }).click();
  await expect(page.getByText("Jobs marked for review", { exact: true })).toBeVisible();
  await expect(page.getByText("1", { exact: true })).toBeVisible();
});
