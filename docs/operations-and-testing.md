# Local Operations, Testing, and Troubleshooting

## Prerequisites

- Java 21 with `JAVA_HOME` pointing to that installation.
- Node.js and npm.
- Docker Desktop with the Compose plugin for local PostgreSQL/backend and optional Testcontainers tests.
- A local PKCS#12 keystore at `secrets/hms-jwt.p12` for Docker Compose.

The Maven Wrapper is committed, so a separately installed Maven is not required.

## Local configuration and startup

Copy the safe templates; both target files are ignored by Git.

```powershell
Copy-Item .env.example .env
Copy-Item .env.test.example .env.test
```

Set strong local-only values in `.env`. `docker-compose.yml` requires a PostgreSQL password and JWT keystore/password values. Generate a local keystore before startup:

```powershell
New-Item -ItemType Directory -Force secrets
keytool -genkeypair -alias hms-jwt -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore secrets/hms-jwt.p12 -storepass <local-keystore-password> -keypass <local-keystore-password> -dname "CN=HMS Local JWT" -validity 3650 -noprompt
docker compose up --build
```

The Compose database is not published to the host. The backend is bound to `127.0.0.1:8080` and mounts the local keystore read-only at `/run/secrets/hms-jwt.p12`.

| Service | URL |
| --- | --- |
| API base | `http://localhost:8080/api` |
| Health | `http://localhost:8080/api/actuator/health` |
| Swagger UI | `http://localhost:8080/api/swagger-ui.html` |
| OpenAPI JSON | `http://localhost:8080/api/v3/api-docs` |
| Frontend dev server | Normally `http://localhost:5173` |

For the frontend:

```powershell
cd frontend
npm install
npm run dev
```

## Production configuration

Copy `.env.production.example` to an ignored deployment-specific environment store, then replace every placeholder outside Git. Start production with `SPRING_PROFILES_ACTIVE=prod`.

Production startup fails unless database credentials, JWT keystore path/password/alias, JWT issuer, JWT audience, and secure authentication cookies are configured. Administrator bootstrap is always disabled by the production profile.

Refresh tokens remain `HttpOnly` and use `SameSite=Lax`. The CSRF cookie intentionally remains readable by the SPA because the application uses the double-submit CSRF header; both cookies must be `Secure` in production.

Same-origin deployments may leave `APP_SECURITY_CORS_ALLOWED_ORIGINS` empty. Cross-origin deployments must provide a comma-separated allowlist of explicit HTTPS origins. Wildcards are rejected because credentials are enabled.

Production requires HTTPS. For direct TLS, configure the server TLS settings outside Git. For TLS termination at a reverse proxy, set `SERVER_FORWARD_HEADERS_STRATEGY=native` and `APP_SECURITY_TRUSTED_PROXY_PATTERN` to a narrowly scoped trusted-proxy regular expression. Do not enable forwarded headers for arbitrary client networks.

Swagger UI and OpenAPI endpoints are disabled in production. Only the minimal health endpoint is exposed for deployment checks; application APIs remain protected by the existing JWT, RBAC, CSRF, and mandatory-password-change controls.

To rebuild only the backend image after authorized source changes:

```powershell
docker compose build backend
docker compose up -d --force-recreate backend
```

These commands were not run during the Phase 03 verification work.

## Initial administrator

1. Stop the backend.
2. In ignored `.env`, set `ADMIN_BOOTSTRAP_ENABLED=true`, `INITIAL_ADMIN_EMAIL`, and a strong `INITIAL_ADMIN_PASSWORD`.
3. Start/recreate the backend and verify the account can sign in.
4. Remove the initial email/password values, set `ADMIN_BOOTSTRAP_ENABLED=false`, and recreate the backend.

Bootstrap creates an account only when no administrator exists and uses the database bootstrap lock. Do not leave bootstrap credentials or enablement in a deployed environment.

### Local credential operations

Reset a local administrator password securely:

```powershell
.\scripts\reset-admin-password.ps1 -Email admin@example.test
```

The script prompts through `SecureString`, updates the BCrypt hash, increments authentication version, and revokes refresh-token families. It does not print the entered password.

Rotate local database and JWT keystore credentials:

```powershell
.\scripts\rotate-local-credentials.ps1
```

The rotation script stops the backend, generates replacement local secrets/keystore, updates ignored `.env`, changes the local database role password, and recreates the database/backend containers without removing volumes. Review the script and back up the database first. It is a local-development utility, not a production secret-rotation runbook.

## Safe backup procedure

Use a maintenance window and keep backups encrypted outside the repository. The database has no host port in the application Compose file; execute `pg_dump` inside the database service:

```powershell
New-Item -ItemType Directory -Force backups
docker compose exec -T db pg_dump -U <POSTGRES_USER> <POSTGRES_DB> > backups/hms-$(Get-Date -Format yyyyMMdd-HHmmss).sql
```

Protect the resulting file with operating-system access controls and encryption, verify it is non-empty, and test restore procedures only against a separate disposable database. Never run a restore against an unknown target or store backups in Git.

## Automated testing and builds

Start the isolated test PostgreSQL database. It uses a disposable `tmpfs` data directory and host port `55432`, not the running application database.

```powershell
docker compose --env-file .env.test -f docker-compose.test.yml up -d
```

The integration tests read `TEST_DATABASE_PASSWORD`; export it for the test process without displaying it:

```powershell
$line = Get-Content .env.test | Where-Object { $_ -match '^TEST_POSTGRES_PASSWORD=' }
$env:TEST_DATABASE_PASSWORD = $line.Substring('TEST_POSTGRES_PASSWORD='.Length)

cd backend
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests
```

If `.env.test` changes the default test host, database, or user, also export matching `TEST_DATABASE_URL` and `TEST_DATABASE_USERNAME` values before Maven.

Frontend verification:

```powershell
cd frontend
npm install
npm test
npm run lint
npm run build
```

Repository hygiene:

```powershell
git diff --check
```

### Final verified Phase 05.3.1 results

Automated verification was completed in separate backend executions:

- Backend: 28 tests passed, with zero failures and zero skipped tests.
- Frontend: 37 tests passed.
- Total automated tests: 65 passed.
- Frontend lint: zero warnings and zero errors.
- Backend package and frontend production builds passed.
- Live database migrations V1–V5 completed successfully.
- Backend health at `http://localhost:8080/api/actuator/health` returned `UP`.

The Docker-conditional PostgreSQL migration verification ran successfully during the final verification. Testcontainers 1.21.3 connected to Docker Engine 29.1.3 using Docker API 1.44. The clean PostgreSQL 17.12 container applied Flyway migrations V1–V5 successfully.

#### Temporary Testcontainers Docker overrides

On the verified Windows environment, the migration test required a temporary named-pipe endpoint and API-version override:

```powershell
$env:DOCKER_HOST = 'npipe:////./pipe/docker_engine'
$env:DOCKER_API_VERSION = '1.44'
cd backend
.\mvnw.cmd -Dtest=PostgresMigrationIntegrationTests test
Remove-Item Env:DOCKER_HOST
Remove-Item Env:DOCKER_API_VERSION
```

Use these only for the current shell while diagnosing Docker/Testcontainers discovery. Do not add them to source-controlled configuration or treat them as production deployment settings.

#### Ryuk Docker Hub TLS workaround

When Docker Hub TLS retrieval timed out while Testcontainers attempted to start Ryuk, manually pull the required image, then rerun the migration test:

```powershell
docker pull testcontainers/ryuk:0.12.0
```

This is a local cache/download workaround, not a replacement for resolving Docker Hub network, proxy, or certificate issues.

### Manual verification and backup status

The following were confirmed manually by the user and are separate from automated test results:

- Browser verification passed: 9/9 checks.
- Existing application record counts were verified as 2 staff, 2 departments, 3 users, and 145 audit events.
- A database backup archive was created and its archive contents were inspected.

The backup archive has **not** been restored into a separate database. A restore test remains required before treating the backup process as proven.

## Troubleshooting

| Symptom | Checks |
| --- | --- |
| Testcontainers migration test cannot discover Docker | Start Docker Desktop, confirm `docker info` succeeds, apply the temporary `DOCKER_HOST` and `DOCKER_API_VERSION` overrides above only if needed, and rerun the focused migration test. |
| Testcontainers cannot pull Ryuk because of Docker Hub TLS timeout | Resolve network/proxy/certificate access, or pre-pull `testcontainers/ryuk:0.12.0` as the documented local workaround. |
| Compose fails before the backend starts | Confirm Docker Desktop is running, `.env` exists, and all required PostgreSQL/JWT variables and `secrets/hms-jwt.p12` exist. |
| Maven cannot download dependencies | Check DNS/proxy/VPN configuration, then retry the Maven Wrapper command. Do not disable certificate validation or commit downloaded credentials. |
| Java version mismatch | Run `java -version`; set `JAVA_HOME` to a Java 21 installation and reopen the terminal. |
| Health endpoint fails | Inspect `docker compose logs backend`, then verify `docker compose ps`, PostgreSQL health, Flyway validation, and keystore paths/passwords. |
| Port 8080, 5173, or 55432 is busy | Stop the process/container using that port or change the relevant local Compose/Vite configuration deliberately; do not expose PostgreSQL publicly. |
| Login/refresh fails | Obtain CSRF state through `/api/v1/auth/csrf`, verify browser cookies are permitted for the configured origin, and confirm the account is enabled. |
| State-changing request returns CSRF failure | Refresh the CSRF token and send the `X-XSRF-TOKEN` header with the cookie; ensure frontend and backend origins match the configured CORS origin. |
| API requests return password-change-required | Complete `/api/v1/auth/change-password`; old sessions are intentionally invalidated afterward. |

## Remaining production-readiness work

The local Docker rebuild, health response, automated tests, and user-confirmed browser smoke test are strong verification evidence, but they are not a production-readiness claim. Remaining work includes:

- Perform and document a restore drill against a separate disposable database.
- Configure HTTPS, an explicit production CORS origin, and a managed secret store in the target environment.
- Verify monitoring, alerting, log retention, backup retention, and operational incident procedures.
- Perform environment-specific security, performance, and load testing.
- Validate the intended deployment topology and health/API behavior in its production-like target environment.

## Container runtime security

The backend image uses a multi-stage Java 21 Maven build and runs the final Spring Boot process as the fixed, unprivileged `hms` user and group (UID/GID `10001`). The application JAR is owned by that account. Maven dependencies are resolved in a distinct build layer before application sources are copied, so unchanged dependency metadata can use the Docker build cache.

`docker-compose.yml` remains the local-development definition. `docker-compose.production.yml` is a separate backend-only production definition: it has no host port publishing, runs as UID/GID `10001`, drops all Linux capabilities, enables `no-new-privileges`, uses a read-only root filesystem, and provides only `/tmp` as a restricted writable tmpfs. The future reverse proxy must join the externally provisioned `hms_production_internal` network; it is deliberately not part of this repository configuration.

The production health check uses a small Java-only helper to call the minimal production health endpoint from inside the container; no shell networking utility is added to the runtime image. Docker socket mounts and privileged mode are not configured.

### Keystore mount requirements

Mount the production JWT keystore at `/run/secrets/hms-jwt.p12` as read-only through `JWT_KEYSTORE_HOST_PATH`. The host-side file must be readable by UID `10001` or by a group mapped to GID `10001`, but must not be world-readable. On a Linux host, a typical deployment-managed policy is owner `root`, group `10001`, and mode `0440`; use the platform secret-mount mechanism where available. Do not copy a keystore, private key, `.env` file, or backup into the image or build context.

`backend/.dockerignore` excludes build output, environment files, credentials, keystores, private keys, database artifacts, IDE metadata, and local secret directories. Production secrets remain external environment or secret-store inputs. The required production variable names are documented in `.env.production.example`; that file contains placeholders only.

### Step 06.3 verification record

The production Compose syntax was validated with synthetic in-process values and no containers were created. A candidate image build must complete before release approval: candidate runtime UID, file ownership, image-layer secret scan, keystore readability, Flyway startup, PostgreSQL connectivity, and health-check execution are verified only from a completed isolated candidate run. Do not substitute a local development container for those checks.

## HTTPS reverse proxy and frontend container

`frontend/Dockerfile.production` produces a static React build with `VITE_API_BASE_URL=/api`, so the browser uses same-origin API calls in production. The unprivileged Nginx image serves that build, redirects HTTP to HTTPS, sends API traffic only to the internal backend service, and uses an SPA fallback for React Router refreshes.

The production Compose file publishes only the frontend proxy ports (`80` and `443`); backend and PostgreSQL have no public port mappings. It expects read-only certificate and private-key mounts specified by `TLS_CERTIFICATE_HOST_PATH` and `TLS_PRIVATE_KEY_HOST_PATH`. Use a real certificate for the deployment domain from an approved certificate authority. Temporary self-signed certificates are for isolated testing only and must never be committed.

The Nginx configuration overwrites forwarding headers using connection-derived values before proxying. The backend must use `SERVER_FORWARD_HEADERS_STRATEGY=native` plus a narrow `APP_SECURITY_TRUSTED_PROXY_PATTERN` only when it is reached through this proxy. It blocks Swagger, OpenAPI, and non-health Actuator paths at the edge; the backend retains its own production restrictions as defense in depth. It also applies TLS 1.2/1.3, request-size and upstream timeout limits, HSTS, CSP, clickjacking, MIME-sniffing, referrer, and permissions-policy headers.

## Railway deployment

Deploy backend and frontend as separate Railway services using `backend/railway.toml` and `frontend/railway.toml`, then attach a Railway PostgreSQL service through private networking. Set the backend `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, JWT keystore path/password/alias, issuer, audience, secure-cookie setting, and trusted proxy pattern through Railway variables or secrets. Do not commit a keystore: mount or inject it through the platform secret mechanism. Configure the frontend API base as `/api` only when a same-origin proxy is deployed; otherwise use an explicit HTTPS backend origin and configured production CORS origin. Railway authentication, service creation, domain assignment, and any billable deployment require the account owner.
