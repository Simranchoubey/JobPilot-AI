import { expect, test } from "@playwright/test";
import {
  firstJob,
  json,
  mockAuthenticatedSession,
  options,
  pageResponse,
  secondJob,
} from "./fixtures";

test("debounces keyword search and applies filters, sort, and pagination", async ({ page }) => {
  const searchRequests: URL[] = [];
  await mockAuthenticatedSession(page);
  await page.route("**/api/jobs?*", async (route) => {
    const url = new URL(route.request().url());
    searchRequests.push(url);
    const keyword = url.searchParams.get("keyword")?.toLowerCase() ?? "";
    const currentPage = Number(url.searchParams.get("page") ?? 0);
    const content = keyword.includes("no-match")
      ? []
      : currentPage === 1
        ? [secondJob]
        : [firstJob];
    await json(route, pageResponse(content, currentPage, keyword.includes("no-match") ? 0 : 2, 2));
  });

  await page.goto("/jobs");
  await expect(page.getByRole("heading", { name: "Backend Engineer" })).toBeVisible();
  const keyword = page.getByRole("searchbox", { name: "Search jobs" });
  const beforeTyping = searchRequests.length;
  await keyword.fill("backend");
  await page.waitForTimeout(100);
  expect(searchRequests.length).toBe(beforeTyping);
  await expect.poll(() => searchRequests.length).toBeGreaterThan(beforeTyping);
  await expect(page.getByRole("heading", { name: "Backend Engineer" })).toBeVisible();
  expect(searchRequests[searchRequests.length - 1]?.searchParams.get("keyword")).toBe("backend");

  await page.getByLabel("Employment type").selectOption("INTERNSHIP");
  await expect.poll(() => searchRequests[searchRequests.length - 1]?.searchParams.get("employmentType"))
    .toBe("INTERNSHIP");
  await page.getByLabel("Sort by").selectOption("salary_desc");
  await expect.poll(() => searchRequests[searchRequests.length - 1]?.searchParams.get("sort"))
    .toBe("salary_desc");

  await page.getByRole("button", { name: "Next", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Platform Engineer" })).toBeVisible();
  expect(searchRequests[searchRequests.length - 1]?.searchParams.get("page")).toBe("1");

  await keyword.fill("no-match");
  await expect(page.getByText("No jobs match these filters")).toBeVisible();
  expect(searchRequests[searchRequests.length - 1]?.searchParams.get("keyword")).toBe("no-match");
});
