import { expect, test } from "@playwright/test";
import { json } from "./fixtures";

test("validates the sign-in form and completes the login flow", async ({ page }) => {
  const user = {
    id: "44444444-4444-4444-8444-444444444444",
    email: "candidate@example.test",
    fullName: "Test Candidate",
    role: "CANDIDATE",
    accountStatus: "ACTIVE",
    createdAt: "2026-01-01T00:00:00Z",
  };
  await page.route("**/api/auth/csrf", (route) =>
    json(route, { headerName: "X-XSRF-TOKEN", token: "e2e-csrf-token" }),
  );
  await page.route("**/api/auth/me", (route) =>
    json(route, { detail: "Authentication is required." }, 401),
  );
  await page.route("**/api/auth/refresh", (route) =>
    json(route, { detail: "No active session found." }, 401),
  );
  await page.route("**/api/auth/login", (route) => json(route, user));

  await page.goto("/login");
  await expect(page.getByRole("heading", { name: "Sign in" })).toBeVisible();
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.locator("#email")).toHaveAttribute("aria-invalid", "true");
  await expect(page.locator("#password")).toHaveAttribute("aria-invalid", "true");

  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Password").fill("SecurePass123");
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page).toHaveURL(/\/dashboard$/);
  await expect(page.getByRole("heading", { name: "Dashboard" })).toBeVisible();
});

test("keeps the landing page within a mobile viewport", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await page.goto("/");

  await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  await expect.poll(() =>
    page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
  ).toBe(true);
});
