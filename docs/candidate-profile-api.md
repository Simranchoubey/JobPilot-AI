# Candidate Profile API

All `/api/candidate/**` endpoints require an authenticated `jp_access` `HttpOnly` cookie. Mutating requests (`POST`, `PUT`, `DELETE`) also require the `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie.

No request DTO accepts a `userId` field; every operation uses the authenticated `AuthUserPrincipal.userId()`.

## Endpoints

| Method | Path | Response | Status codes | Notes |
| --- | --- | --- | --- | --- |
| `GET` | `/api/candidate/profile` | `CandidateFullProfileResponse` | `200`, `401`, `404` | Returns `{ profile, skills, preferences }` for the caller |
| `POST` | `/api/candidate/profile` | `CandidateProfileResponse` | `201`, `400`, `401`, `403` (CSRF), `409` | Creates profile if none exists |
| `PUT` | `/api/candidate/profile` | `CandidateProfileResponse` | `200`, `400`, `401`, `403` (CSRF) | Updates (or creates) caller's profile |
| `GET` | `/api/candidate/{userId}/profile` | `CandidateFullProfileResponse` | `200`, `401`, `403`, `404` | Rejects mismatched `userId` with `403 Forbidden` |
| `GET` | `/api/candidate/skills` | `CandidateSkillResponse[]` | `200`, `401` | Lists caller's skills ordered by name |
| `PUT` | `/api/candidate/skills` | `CandidateSkillResponse[]` | `200`, `400`, `401`, `403` (CSRF) | Deduplicates by normalized slug and replaces caller's skills |
| `POST` | `/api/candidate/skills` | `CandidateSkillResponse` | `200`, `400`, `401`, `403` (CSRF) | Adds or updates a single skill for the caller |
| `DELETE` | `/api/candidate/skills/{skillId}` | empty | `204`, `401`, `403` (CSRF), `404` | Deletes only if linked to caller's `user_id` |
| `GET` | `/api/candidate/skills/catalog?q=...` | `string[]` | `200`, `401` | Case-insensitive catalog search (up to 20 names) |
| `GET` | `/api/candidate/preferences` | `JobPreferencesResponse` | `200`, `401` | Returns caller's preferences or empty defaults (`INR`) |
| `PUT` | `/api/candidate/preferences` | `JobPreferencesResponse` | `200`, `400`, `401`, `403` (CSRF) | Upserts roles, locations, work modes, employment types, experience levels, `minSalary`, `salaryCurrency`, `openToRelocation`, and `excludedCompanies` |

## Validation highlights

- `fullName`: required, 2–200 chars.
- `phone`: optional, 6–40 chars matching `[+0-9()\\-\\s]`.
- `graduationYear`: optional, 1950–2100.
- `internshipMinDurationMonths` / `internshipMaxDurationMonths`: optional, 1–24, `max >= min`; cleared when `internshipAvailable` is `false`.
- Skill `name`: required, 1–120 chars, must contain at least one letter or digit after normalization (`C++`, `C#`, and `Node.js` remain distinct).
- `minSalary`: optional, `>= 0`. `salaryCurrency`: optional 3-letter ISO code (uppercased, default `INR`).

Errors return RFC 9457 `ProblemDetail` JSON with `fieldErrors` on `400 Validation failed`.
