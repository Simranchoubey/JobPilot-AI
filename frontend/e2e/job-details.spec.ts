import { expect, test } from "@playwright/test";
import { detailsResponse, firstJob, json, mockAuthenticatedSession } from "./fixtures";

test("opens a live job detail and exposes original source and application links", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route(`**/api/jobs/${firstJob.id}`, (route) =>
    json(route, detailsResponse(firstJob)),
  );
  await page.route("**/api/applications", (route) => json(route, []));

  await page.goto(`/jobs/${firstJob.id}`);
  await expect(
    page.getByRole("main").getByRole("heading", { name: "Backend Engineer", exact: true }),
  ).toBeVisible();
  await expect(page.getByText("Build and maintain API services with the platform team."))
    .toBeVisible();
  await expect(page.getByRole("link", { name: "Apply at source" }))
    .toHaveAttribute("href", firstJob.applicationUrl);
  await expect(page.getByRole("link", { name: "Original posting" }))
    .toHaveAttribute("href", "https://boards.greenhouse.io/acme/jobs/backend");
  await expect(page.getByRole("link", { name: "Application link" }))
    .toHaveAttribute("href", firstJob.applicationUrl);
  await expect(page.getByText("Acme Systems via Greenhouse")).toBeVisible();
});

test("renders untrusted job descriptions as text instead of executable markup", async ({ page }) => {
  const payload = '<img src=x onerror="window.__jobpilotXss=1">';
  await mockAuthenticatedSession(page);
  await page.route(`**/api/jobs/${firstJob.id}`, (route) =>
    json(route, detailsResponse({ ...firstJob, description: payload })),
  );
  await page.route("**/api/applications", (route) => json(route, []));

  await page.goto(`/jobs/${firstJob.id}`);
  await expect(page.getByText(payload, { exact: true })).toBeVisible();
  await expect(page.locator('img[src="x"]')).toHaveCount(0);
  await expect.poll(() => page.evaluate(() => (window as Window & {
    __jobpilotXss?: number;
  }).__jobpilotXss)).toBeUndefined();
});

test("tracks a job as saved without claiming the external application was submitted", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route(`**/api/jobs/${firstJob.id}`, (route) =>
    json(route, detailsResponse(firstJob)),
  );
  await page.route("**/api/applications", async (route) => {
    if (route.request().method() === "GET") {
      return json(route, []);
    }
    expect(route.request().method()).toBe("POST");
    const requestBody = route.request().postDataJSON();
    expect(requestBody).toEqual({ jobId: firstJob.id });
    return json(route, {
      id: "55555555-5555-4555-8555-555555555555",
      jobId: firstJob.id,
      jobTitle: firstJob.title,
      companyName: firstJob.companyName,
      applicationUrl: firstJob.applicationUrl,
      status: "SAVED",
      appliedAt: null,
      followUpAt: null,
      assessmentDeadline: null,
      interviewAt: null,
      notes: null,
      outcomeNotes: null,
      outcomeAt: null,
      createdAt: "2026-01-01T00:00:00Z",
      updatedAt: "2026-01-01T00:00:00Z",
      history: [],
    }, 201);
  });

  await page.goto(`/jobs/${firstJob.id}`);
  await page.getByRole("button", { name: "Track this job" }).click();
  await expect(page.getByText("In your tracker as SAVED.")).toBeVisible();
  await expect(page.getByText(/Tracking does not submit an application/)).toBeVisible();
  await expect(page.getByRole("link", { name: "Open application tracker" }))
    .toHaveAttribute("href", "/applications/55555555-5555-4555-8555-555555555555");
});
