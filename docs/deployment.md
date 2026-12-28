# Production-style deployment

This repository includes a single-host Docker Compose deployment. It is suitable
for an evaluation or a small controlled rollout, not a highly available service.
It requires a public DNS name and Docker Compose v2.

## What runs

- Caddy terminates HTTPS and routes `/api/*` to Spring Boot; other paths go to
  Next.js.
- Spring Boot runs with the `prod` profile and applies Flyway migrations at
  startup.
- FastAPI is reachable only from the Compose network. It shares PostgreSQL and
  receives a private resume-object volume.
- PostgreSQL 16 with pgvector is not published to the host.
- Named volumes persist PostgreSQL data, uploaded resume objects, model cache,
  and Caddy certificates.

## Prepare the host

1. Install Docker Engine and the Compose v2 plugin.
2. Point the deployment hostname's DNS A/AAAA records at the host.
3. Allow inbound TCP ports 80 and 443, plus UDP 443 if HTTP/3 is enabled.
4. Clone the repository and create a private environment file:

   ```sh
   cp .env.example .env
   chmod 600 .env
   ```

5. Replace `APP_DOMAIN` with the DNS hostname. Generate independent secrets and
   put them into `.env` using a secret manager or a secure editor:

   ```sh
   openssl rand -hex 32
   openssl rand -hex 32
   ```

   Use one value for `POSTGRES_PASSWORD`, a different value for `JWT_SECRET`,
   and another for `AI_SERVICE_TOKEN`. Never use the example placeholders in a
   deployment. Keep `.env` out of source control and backups that are not
   encrypted.

## Start or update

Validate Compose interpolation, build images, and start the services:

```sh
docker compose -f docker-compose.prod.yml config --quiet
docker compose -f docker-compose.prod.yml build
docker compose -f docker-compose.prod.yml up -d
docker compose -f docker-compose.prod.yml ps
```

Check the public API and service health:

```sh
curl --fail https://$APP_DOMAIN/api/health
docker compose -f docker-compose.prod.yml exec backend \
  curl --fail http://127.0.0.1:8080/actuator/health/readiness
docker compose -f docker-compose.prod.yml logs --tail=100 backend ai-service caddy
```

The backend readiness check includes PostgreSQL. The public `/api/health`
endpoint is a liveness response and does not prove that the database is ready.
Do not expose the backend, AI, or database ports directly to the internet.

## Database changes and rollback

Flyway applies versioned migrations when the backend starts. Back up PostgreSQL
before every release that changes schema. Keep migrations additive and
forward-only; do not edit an applied migration. Test the exact migration chain
on a disposable PostgreSQL 16 database before release.

For a single-host Compose rollout, keep one backend instance while a migration
is running. A startup migration failure prevents the backend from becoming
ready. Rolling back an application image is safe only when the migration remains
compatible with that image. Otherwise restore a tested database backup and the
matching image. Never use `docker compose down -v` for routine upgrades.

Create a database dump:

```sh
docker compose -f docker-compose.prod.yml exec -T postgres \
  sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' > jobpilot-backup.sql
```

Store database dumps and the `jobpilot_resume_objects` volume in encrypted,
access-controlled backup storage. Test restoration regularly. The model cache
is rebuildable; the resume-object volume is not.

## Release images

The GitHub Actions workflow runs tests, builds all container images, and
publishes version-tagged images to GitHub Container Registry when a `v*` tag is
pushed. The workflow does not deploy to a cloud account or manage DNS, firewall
rules, backups, or secrets. Configure those operations in the hosting platform
before exposing the service to users.

## Production settings

- Set `SPRING_PROFILES_ACTIVE=prod`. The profile requires database settings,
  `JWT_SECRET`, `AI_SERVICE_TOKEN`, and `CORS_ALLOWED_ORIGINS`.
- Use unique random secrets of at least 32 bytes. Rotate them through a planned
  session invalidation and service restart.
- The frontend is built with an empty `NEXT_PUBLIC_API_BASE_URL` so browsers use
  the same-origin Caddy proxy.
- Resume objects currently use a local Docker volume. Use encrypted persistent
  storage, restricted access, retention/deletion controls, and tested backups
  before storing real candidate data.
- This configuration does not provide distributed rate limiting, managed
  secrets, multi-host failover, centralized logs, or automated deployment to a
  cloud environment. Treat those as launch requirements for a public service.

## Local production configuration check

Use placeholders only for validation; this does not start services or establish
production security:

```sh
APP_DOMAIN=jobpilot.invalid \
POSTGRES_DB=jobpilot \
POSTGRES_USER=jobpilot \
POSTGRES_PASSWORD=validation-only \
JWT_SECRET=validation-only-jwt-secret-at-least-32-bytes \
AI_SERVICE_TOKEN=validation-only-ai-token-at-least-32-bytes \
docker compose -f docker-compose.prod.yml config --quiet
```
