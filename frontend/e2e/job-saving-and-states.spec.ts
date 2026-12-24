import { expect, test } from "@playwright/test";
import {
  firstJob,
  json,
  mockAuthenticatedSession,
  pageResponse,
} from "./fixtures";

test("shows recoverable API errors and saves a listing", async ({ page }) => {
  let searchCount = 0;
  let saveCount = 0;
  await mockAuthenticatedSession(page);
  await page.route("**/api/jobs?*", async (route) => {
    searchCount += 1;
    if (searchCount === 1) {
      await json(route, { title: "Search unavailable", detail: "Try again shortly." }, 503);
      return;
    }
    await json(route, pageResponse([firstJob]));
  });
  await page.route(`**/api/jobs/${firstJob.id}/saved`, async (route) => {
    if (route.request().method() === "PUT") {
      saveCount += 1;
      await route.fulfill({ status: 204 });
      return;
    }
    await route.fulfill({ status: 204 });
  });

  await page.goto("/jobs");
  await expect(page.getByRole("alert").filter({ hasText: "Try again shortly." }))
    .toContainText("Try again shortly.");
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("heading", { name: "Backend Engineer" })).toBeVisible();

  const saveButton = page.getByRole("button", { name: "Save Backend Engineer" });
  await saveButton.click();
  await expect(page.getByRole("button", { name: "Remove Backend Engineer from saved" }))
    .toHaveAttribute("aria-pressed", "true");
  expect(saveCount).toBe(1);
});

test("shows a clear empty state when the API returns no records", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route("**/api/jobs?*", (route) => json(route, pageResponse([], 0, 0, 0)));
  await page.goto("/jobs");
  await expect(page.getByText("No jobs match these filters")).toBeVisible();
  await expect(page.getByRole("button", { name: "Clear search and filters" })).toBeVisible();
});
