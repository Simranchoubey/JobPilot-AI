# Application management

The application tracker stores one candidate-owned record per job. Adding a job creates a `SAVED` record only. JobPilot never submits applications; candidates apply on the employer's site and confirm submission before moving a record to `APPLIED`.

## Statuses

The supported statuses are `SAVED`, `APPLIED`, `ASSESSMENT`, `INTERVIEW`, `OFFER`, `REJECTED`, `WITHDRAWN`, and `EXPIRED`. New records default to `SAVED`. Moving a record to `APPLIED` requires `submissionConfirmed: true` when the status changes to `APPLIED`.

Application dates, interview timestamps, assessment deadlines, follow-up timestamps, candidate notes, and offer or rejection notes are stored on the application record. Status and milestone changes are also appended to `application_events`. Relevant stage, outcome, and date changes create in-app `APPLICATION_UPDATE` notifications.

## API

All routes require an authenticated candidate session and scope records to that candidate.

| Method | Route | Purpose |
|---|---|---|
| `GET` | `/api/applications` | List tracked applications |
| `POST` | `/api/applications` | Create a `SAVED` record for a job |
| `GET` | `/api/applications/{id}` | Get an application with its history |
| `GET` | `/api/applications/{id}/history` | Get status and milestone events |
| `PATCH` | `/api/applications/{id}` | Update status, dates, notes, or outcome |
| `GET` | `/api/applications/analytics` | Return totals by status and offer rate |

Example request to confirm an external submission:

```json
{
  "status": "APPLIED",
  "submissionConfirmed": true
}
```

The candidate can update details without changing status. `clearFollowUpAt`, `clearAssessmentDeadline`, `clearInterviewAt`, and `clearOutcomeNotes` explicitly clear optional fields.

## Views and analytics

The frontend provides a filterable list, a Kanban board, a detail view with status history, and summary counts. Active applications count `SAVED`, `APPLIED`, `ASSESSMENT`, and `INTERVIEW`. Offer rate is offers divided by offers plus rejections, and is zero when there are no decided outcomes.

Flyway migration `V13` adds assessment, interview, and outcome fields, expands the event types and supported statuses, and converts legacy `SCREENING` records to `APPLIED` while preserving a history event.
