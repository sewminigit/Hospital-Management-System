# Architecture and Database

## Modular monolith

The application is a modular monolith: one Spring Boot deployment and one PostgreSQL database, with domain packages inside `backend/src/main/java/com/hms`. Controllers expose DTOs; services hold transactional rules; repositories access JPA entities. The React application is a separate Vite development/build artifact that calls the REST API.

```mermaid
flowchart LR
  UI[React 19 + TypeScript + Vite]
  API[Spring Boot REST API\n/api]
  SEC[Spring Security\nJWT, CSRF, RBAC, password-change filter]
  AUTH[auth + identity\nlogin, refresh, users, roles]
  ADMIN[staff\ndepartments, staff, accounts, audit queries]
  AUDIT[security\naudit recording and redaction]
  PERSIST[Spring Data JPA + Flyway]
  DB[(PostgreSQL 17)]

  UI -->|HTTPS in production / HTTP locally| API
  API --> SEC
  SEC --> AUTH
  API --> AUTH
  API --> ADMIN
  AUTH --> AUDIT
  ADMIN --> AUDIT
  AUTH --> PERSIST
  ADMIN --> PERSIST
  AUDIT --> PERSIST
  PERSIST --> DB
```

### Implemented modules

| Module | Responsibility |
| --- | --- |
| `auth` | Login, refresh, logout, refresh-token persistence, rate limiting, administrator bootstrap, password-change endpoint. |
| `identity` | Users, roles, password changes, authentication-version changes. |
| `security` | JWT issuance/validation, bearer-token filter, mandatory-password-change filter, audit recording, security properties and exception handling. |
| `staff` | Departments, staff, account provisioning/lifecycle, staff filtering/pagination, admin dashboard counts, audit-event queries. |
| `config` | Spring Security, CORS, CSRF, OpenAPI/runtime configuration. |
| `dashboard` | Authenticated dashboard placeholder and an ADMIN-only placeholder endpoint. |

### Repository layout

```text
backend/
  src/main/java/com/hms/{auth,config,dashboard,identity,security,staff}/
  src/main/resources/db/migration/   Flyway V1–V5
  src/test/java/                     unit and integration tests
frontend/
  src/{api,auth,components,features,pages,routes}/
scripts/                             local reset and credential-rotation helpers
docker-compose.yml                   local backend + PostgreSQL
docker-compose.test.yml              isolated PostgreSQL test database
```

## Database schema

The following diagram reflects migrations V1–V5.

```mermaid
erDiagram
  ROLES ||--o{ USER_ROLES : assigns
  USERS ||--o{ USER_ROLES : has
  USERS ||--o{ REFRESH_TOKEN_FAMILIES : owns
  REFRESH_TOKEN_FAMILIES ||--o{ REFRESH_TOKENS : contains
  DEPARTMENTS ||--o{ STAFF : contains
  USERS o|--o| STAFF : "provisioned for"
  USERS o|--o{ SECURITY_AUDIT_EVENTS : actor
  USERS o|--o{ SECURITY_AUDIT_EVENTS : target

  ROLES {
    smallint id PK
    varchar name UK
  }
  USERS {
    uuid id PK
    varchar email UK
    varchar password_hash
    boolean enabled
    int auth_version
    boolean must_change_password
  }
  USER_ROLES {
    uuid user_id FK
    smallint role_id FK
  }
  REFRESH_TOKEN_FAMILIES {
    uuid id PK
    uuid user_id FK
    timestamptz idle_expires_at
    timestamptz absolute_expires_at
    timestamptz revoked_at
  }
  REFRESH_TOKENS {
    uuid id PK
    uuid family_id FK
    varchar token_hash UK
    timestamptz used_at
    timestamptz revoked_at
  }
  DEPARTMENTS {
    uuid id PK
    varchar code UK
    varchar name UK
    boolean active
  }
  STAFF {
    uuid id PK
    varchar staff_id UK
    varchar email UK
    uuid department_id FK
    uuid user_id FK
    varchar employment_status
  }
  SECURITY_AUDIT_EVENTS {
    uuid id PK
    uuid user_id FK
    uuid actor_user_id FK
    uuid target_user_id FK
    varchar event_type
    varchar outcome
    varchar details
    timestamptz created_at
  }
  BOOTSTRAP_LOCKS {
    varchar name PK
  }
```

### Constraints and indexes

- `users.email`, `roles.name`, department code/name, and staff ID/email are unique.
- `staff.user_id` is unique, so a user account can belong to at most one staff record; staff records may remain unprovisioned.
- Foreign keys use `RESTRICT` for role, staff, department, and refresh-token relationships; audit user references use `SET NULL`.
- `users.auth_version` is non-negative. Refresh-family idle expiry cannot exceed absolute expiry. Staff employment status is constrained to `ACTIVE`, `ON_LEAVE`, or `INACTIVE`.
- Query-supporting indexes include active refresh families by user, refresh tokens by family, staff department/status and name/email, and audit event time/actor/filter indexes.

### Flyway migrations

| Migration | Contents |
| --- | --- |
| V1 | `application_metadata` singleton foundation table. |
| V2 | Roles, users, user roles, refresh-token families/tokens, security audit events, and `bootstrap_locks`. |
| V3 | `must_change_password`, departments, staff, staff constraints, and staff indexes. |
| V4 | Security-audit actor/target user references and audit filtering indexes. |

`spring.jpa.hibernate.ddl-auto=validate`; Hibernate validates the Flyway-managed schema instead of generating it.

## Isolated PostgreSQL test environment

`docker-compose.test.yml` starts `postgres:17-alpine` as `postgres-test`, mapped only to `127.0.0.1:55432` and backed by `tmpfs`. It uses `.env.test` values (`TEST_POSTGRES_DB`, `TEST_POSTGRES_USER`, `TEST_POSTGRES_PASSWORD`). Integration tests default to `jdbc:postgresql://localhost:55432/hms_auth_test` and clean synthetic test records between tests. It is separate from the Compose application database.

The final Phase 03 migration verification also ran `PostgresMigrationIntegrationTests` against a clean Testcontainers PostgreSQL 17.12 instance. Flyway applied V1–V4 successfully.
