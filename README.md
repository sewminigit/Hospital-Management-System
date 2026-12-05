# Hospital Management System

A modular-monolith Hospital Management System for demonstrating secure administrative and clinical-support foundations. The repository is intended for **synthetic demonstration data only**; do not enter real patient information or production credentials.

## Current scope: Phases 01–03

Implemented:

- Java 21 / Spring Boot REST API with PostgreSQL, JPA, Flyway, Actuator, OpenAPI, and Docker Compose.
- Authentication with RS256 JWT access tokens, rotating refresh-token cookies, logout, refresh-token reuse detection, and session revocation.
- CSRF protection, server-side RBAC, mandatory password changes, audit logging, and last-active-administrator protection.
- Administrator-only department, staff, account, and audit-log management.
- Server-side filtering, deterministic pagination, audit-detail redaction, and React handling for loading, empty, error, stale-response, and pagination-recovery states.

Not implemented yet:

- Patient, appointment, medical-record, clinical, and billing workflows.
- Production deployment hardening/verification, external secret-store integration, production CORS configuration, monitoring/alerting, backup restoration drills, and performance/security testing.

## Documentation

- [Architecture and database](docs/architecture.md)
- [Security model and API reference](docs/security-and-api.md)
- [Local operations, testing, and troubleshooting](docs/operations-and-testing.md)

## Technology stack

| Area | Implemented technology |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5.7, Spring Security, Spring Data JPA, Bean Validation |
| API documentation | springdoc OpenAPI UI 2.8.15 |
| Data | PostgreSQL 17, Flyway, Hibernate/JPA |
| Frontend | React 19.3.1, TypeScript ~7.0.2, Vite 8.3.6, React Router 7.13.1 |
| Tests | JUnit 5/Spring Boot Test, Spring Security Test, Testcontainers 1.21.3, Vitest 4.0.16, Testing Library 16.3.0 |
| Tooling | Maven Wrapper, Docker Compose, Oxlint 1.90.0 |

## Quick start

Prerequisites: Java 21, Node.js/npm, Docker Desktop with Docker Compose, and a local PKCS#12 JWT keystore.

```powershell
Copy-Item .env.example .env
New-Item -ItemType Directory -Force secrets
keytool -genkeypair -alias hms-jwt -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore secrets/hms-jwt.p12 -storepass <local-keystore-password> -keypass <local-keystore-password> -dname "CN=HMS Local JWT" -validity 3650 -noprompt
# Update .env with strong local-only database and keystore passwords.
docker compose up --build
```

The backend is available at `http://localhost:8080/api`:

- Health: `http://localhost:8080/api/actuator/health`
- OpenAPI UI: `http://localhost:8080/api/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/api/v3/api-docs`

Run the frontend separately:

```powershell
cd frontend
npm install
npm run dev
```

Vite normally serves the UI at `http://localhost:5173`.

## Secure first-administrator bootstrap

With the backend stopped, set `ADMIN_BOOTSTRAP_ENABLED=true`, `INITIAL_ADMIN_EMAIL`, and a strong `INITIAL_ADMIN_PASSWORD` in ignored `.env`. Start or recreate the backend, confirm the administrator exists, then clear the initial credentials and set `ADMIN_BOOTSTRAP_ENABLED=false` before recreating the backend. The bootstrap path is transactionally locked and creates an administrator only when none exists.

Never commit `.env`, `.env.test`, `secrets/hms-jwt.p12`, passwords, tokens, or private keys.

## Final Phase 03 verification status

Automated verification:

- Backend: 28 tests passed across separate test executions; no outstanding skipped tests.
- Frontend: 37 tests passed.
- Total automated tests: 65 passed.
- Oxlint: zero errors and zero warnings.
- Backend package and frontend production builds passed.
- Testcontainers 1.21.3 connected to Docker Engine 29.1.3 through Docker API 1.44. The PostgreSQL 17.12 clean-database migration test passed with Flyway V1–V4 applied.
- The final backend Docker rebuild passed and `/api/actuator/health` returned `UP`.

User-confirmed manual verification:

- Browser smoke testing passed.
- Existing application data was checked after verification: 2 staff, 2 departments, 3 users, and 145 audit events.
- A database backup archive was created and its contents were inspected. Restore has **not** yet been tested.

See [operations-and-testing.md](docs/operations-and-testing.md) for the temporary Testcontainers Docker overrides, Ryuk download workaround, backup status, and remaining production-readiness work.
