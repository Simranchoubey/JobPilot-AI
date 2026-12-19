# Authentication and security design

JobPilot AI uses stateless JWT access tokens and rotatable JWT refresh tokens delivered in `HttpOnly` cookies. Browser code never reads or stores auth tokens in `localStorage` or `sessionStorage`.

## Endpoints

- `GET /api/auth/csrf`: issues the `XSRF-TOKEN` cookie and returns `{ headerName, token }`.
- `POST /api/auth/register`: validates input, hashes the password with BCrypt (strength 12), creates a `CANDIDATE` account and `candidate_profiles` row, stores a SHA-256 hash of the refresh token in `refresh_tokens`, and sets auth cookies.
- `POST /api/auth/login`: verifies credentials, checks `account_status = ACTIVE`, issues a new token pair in `HttpOnly` cookies, and returns the user profile without password hashes or tokens.
- `POST /api/auth/refresh`: validates the refresh JWT signature, expiry, and stored SHA-256 hash, rotates the refresh token in the same `family_id`, and revokes the entire family if an already-revoked token is reused.
- `POST /api/auth/logout`: revokes the current refresh token family in PostgreSQL and expires both auth cookies.
- `GET /api/auth/me`: returns the authenticated user profile.
- `GET /api/admin/access-check`: verifies `ADMIN` role access (`401` when unauthenticated, `403` for `CANDIDATE`, `200` for `ADMIN`).

## Cookies and CSRF

- `jp_access`: `HttpOnly`, `SameSite=Lax`, `Path=/`, 15-minute TTL, `Secure` controlled by `COOKIE_SECURE` (`true` by default outside `dev`).
- `jp_refresh`: `HttpOnly`, `SameSite=Lax`, `Path=/api/auth`, 7-day TTL. The browser only sends it to `/api/auth/*` endpoints.
- `XSRF-TOKEN`: double-submit CSRF cookie paired with `X-XSRF-TOKEN` header on every mutating request (`POST`, `PUT`, `PATCH`, `DELETE`), including login and register to prevent login CSRF.

## CORS and error handling

- CORS allows only origins configured in `CORS_ALLOWED_ORIGINS` with `allowCredentials(true)`. Wildcard origins are never used.
- Security and controller errors return RFC 9457 `ProblemDetail` JSON without stack traces, password hashes, or tokens.
