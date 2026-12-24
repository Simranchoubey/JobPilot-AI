import { expect, test } from "@playwright/test";
import { detailsResponse, firstJob, json, mockAuthenticatedSession } from "./fixtures";

test("opens a live job detail and exposes original source and application links", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route(`**/api/jobs/${firstJob.id}`, (route) =>
    json(route, detailsResponse(firstJob)),
  );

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
