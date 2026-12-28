import { expect, test } from "@playwright/test";
import type {
  ApplicationHistoryEvent,
  TrackedApplication,
} from "../src/features/applications/applications-api";
import { json, mockAuthenticatedSession } from "./fixtures";

const applicationId = "66666666-6666-4666-8666-666666666666";
const trackedApplication: TrackedApplication = {
  id: applicationId,
  jobId: "11111111-1111-4111-8111-111111111111",
  jobTitle: "Backend Engineer",
  companyName: "Acme Systems",
  applicationUrl: "https://careers.acme.example/apply",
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
  history: [{
    id: "77777777-7777-4777-8777-777777777777",
    eventType: "CREATED",
    fromStatus: null,
    toStatus: "SAVED",
    occurredAt: "2026-01-01T00:00:00Z",
    details: { status: "SAVED" },
  }],
};

test("shows application list, analytics, and Kanban columns", async ({ page }) => {
  await mockAuthenticatedSession(page);
  await page.route("**/api/applications/analytics", (route) =>
    json(route, {
      total: 1,
      active: 1,
      interview: 0,
      offers: 0,
      rejections: 0,
      offerRate: 0,
      byStatus: {
        SAVED: 1,
        APPLIED: 0,
        ASSESSMENT: 0,
        INTERVIEW: 0,
        OFFER: 0,
        REJECTED: 0,
        WITHDRAWN: 0,
        EXPIRED: 0,
      },
    }),
  );
  await page.route("**/api/applications", (route) =>
    json(route, [trackedApplication]),
  );

  await page.goto("/applications");
  await expect(page.getByRole("link", { name: "Backend Engineer" })).toBeVisible();
  await expect(page.getByText("Tracked", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Kanban" }).click();
  await expect(page.getByRole("region", { name: "Saved applications" })).toContainText(
    "Backend Engineer",
  );
});

test("requires explicit external submission confirmation and records dates and notes", async ({ page }) => {
  await mockAuthenticatedSession(page);
  let current: TrackedApplication = trackedApplication;
  const patch: { value?: Record<string, unknown> } = {};
  await page.route(`**/api/applications/${applicationId}`, async (route) => {
    if (route.request().method() === "GET") {
      return json(route, current);
    }
    patch.value = route.request().postDataJSON() as Record<string, unknown>;
    current = {
      ...current,
      ...patch.value,
      appliedAt: String(patch.value.appliedAt ?? current.appliedAt ?? "2026-01-02T10:00:00Z"),
      status: String(patch.value.status ?? current.status) as TrackedApplication["status"],
      history: [
        ...current.history,
        ...(patch.value.status === "APPLIED"
          ? [{
              id: "88888888-8888-4888-8888-888888888888",
              eventType: "STATUS_CHANGED",
              fromStatus: "SAVED",
              toStatus: "APPLIED",
              occurredAt: "2026-01-02T10:00:00Z",
              details: { submissionConfirmed: true },
            } satisfies ApplicationHistoryEvent]
          : []),
      ],
    };
    return json(route, current);
  });

  await page.goto(`/applications/${applicationId}`);
  await page.getByLabel("Application status").selectOption("APPLIED");
  await expect(page.getByRole("dialog")).toContainText("Did you submit this application");
  await page.getByRole("button", { name: "Yes, I applied externally" }).click();
  await expect(page.getByLabel("Application status")).toHaveValue("APPLIED");
  expect(patch.value).toMatchObject({ status: "APPLIED", submissionConfirmed: true });

  await page.getByLabel("Application date").fill("2026-01-02T10:00");
  await page.getByLabel("Assessment deadline").fill("2026-01-10");
  await page.getByLabel("Interview date").fill("2026-01-08T14:00");
  await page.getByLabel("Notes").fill("Hiring manager confirmed next steps.");
  await page.getByRole("button", { name: "Save notes and dates" }).click();
  await expect.poll(() => patch.value?.assessmentDeadline).toBe("2026-01-10");
  expect(patch.value).toMatchObject({
    assessmentDeadline: "2026-01-10",
    notes: "Hiring manager confirmed next steps.",
  });
  expect(patch.value?.interviewAt).toEqual(expect.any(String));

  await page.getByLabel("Application status").selectOption("OFFER");
  await expect(page.getByLabel("Application status")).toHaveValue("OFFER");
  await page.getByLabel("Outcome notes").fill("Verbal offer pending paperwork.");
  await page.getByRole("button", { name: "Save notes and dates" }).click();
  await expect.poll(() => patch.value?.outcomeNotes).toBe("Verbal offer pending paperwork.");
});
