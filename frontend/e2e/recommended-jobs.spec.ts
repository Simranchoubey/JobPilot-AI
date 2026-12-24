import { expect, test } from "@playwright/test";
import { firstJob, json, mockAuthenticatedSession, secondJob } from "./fixtures";

test("shows explainable live recommendations and paginates results", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route("**/api/v1/recommendations?*", async (route) => {
    const requestUrl = new URL(route.request().url());
    const currentPage = Number(requestUrl.searchParams.get("page") ?? "0");
    const job = currentPage === 0 ? firstJob : secondJob;
    await json(route, {
      content: [
        {
          job,
          score: currentPage === 0 ? 87.25 : 74,
          explanation: "Matches your listed skills and preferred role.",
          scoreBreakdown: [
            {
              code: "skills",
              label: "Skill overlap",
              score: 100,
              weight: 0.3,
              weightedPoints: 30,
              explanation: "Matches 2 of 2 listed job skills.",
            },
          ],
        },
      ],
      page: currentPage,
      size: 10,
      totalElements: 2,
      totalPages: 2,
      generatedAt: "2026-12-24T10:00:00Z",
    });
  });

  await page.goto("/recommended");
  await expect(page.getByRole("heading", { name: "Backend Engineer" })).toBeVisible();
  await expect(page.getByText("Matches your listed skills and preferred role.")).toBeVisible();
  await expect(page.getByText("87", { exact: true })).toBeVisible();
  await expect(page.getByText(/not estimates of hiring probability/)).toBeVisible();

  await page.getByRole("button", { name: "Next", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Platform Engineer" })).toBeVisible();
  await expect(page.getByText("Page 2 of 2")).toBeVisible();
});
