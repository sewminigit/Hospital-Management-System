# Security Model and API Reference

All paths below are relative to the backend context path `/api`.

## Authentication and session security

1. `POST /v1/auth/login` validates an enabled user's BCrypt password and creates a refresh-token family.
2. The API returns an RS256 access token plus user details. The refresh token is sent only as an HttpOnly `refresh_token` cookie.
3. The access token contains the user identity, roles, authentication version, and refresh-family identifier. The JWT filter accepts it only when signature/claims decode successfully, the user is enabled, the authentication version still matches, and the refresh family is active.
4. `POST /v1/auth/refresh` rotates the refresh token. Reuse, expiry, revocation, or disabled users revoke the affected family and fail the request.
5. `POST /v1/auth/logout` revokes the current family and clears the cookie.

Changing a password, resetting an account password, changing roles, or changing enabled status increments the user's authentication version and revokes active refresh-token families. Existing bearer tokens then fail the authentication-version/family checks.

### CSRF and browser sessions

- The backend uses `CookieCsrfTokenRepository` with the `X-XSRF-TOKEN` request header.
- `GET /v1/auth/csrf` obtains a CSRF token. State-changing frontend requests obtain and send it.
- Refresh cookies are HttpOnly; access tokens are kept in frontend memory.
- The configured local CORS origin is `http://localhost:5173` with credentials enabled. A production deployment must set an explicit production origin through code/configuration before exposure.

### RBAC and mandatory password changes

Roles seeded by migration V2 are `ADMIN`, `DOCTOR`, `NURSE`, `RECEPTIONIST`, and `BILLING_STAFF`.

| Capability | ADMIN | DOCTOR | NURSE | RECEPTIONIST | BILLING_STAFF |
| --- | --- | --- | --- | --- |
| Login, refresh, logout, current-user lookup | Yes | Yes | Yes | Yes | Yes |
| Change own password when required | Yes | Yes | Yes | Yes | Yes |
| Authenticated dashboard placeholder | Yes | Yes | Yes | Yes | Yes |
| Admin dashboard, departments, staff, accounts, audit logs | Yes | No | No | No | No |

The frontend hides administrator navigation for non-admins, but authorization is enforced by `@PreAuthorize("hasRole('ADMIN')")` on the administrative controller and the backend security chain. The mandatory-password-change filter blocks authenticated API requests for users flagged `mustChangePassword`, except `/v1/auth/change-password`.

### Administrator safety and auditing

The `bootstrap_locks` `administrator` row is locked while changing an ADMIN account's enabled status or roles. If the change would remove/disable the final enabled administrator, the service returns a conflict. Concurrency tests cover concurrent deactivation, concurrent ADMIN-role removal, and the mixed case.

Security-sensitive events are recorded with actor and target references where applicable. Details matching password, token, secret, authorization, or cookie patterns are returned as `Sensitive details redacted.`. Password hashes and raw refresh tokens are not exposed in API response DTOs.

## Endpoint groups

### Public diagnostic and authentication bootstrap paths

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/actuator/health` | Public health endpoint. |
| GET | `/v3/api-docs` | OpenAPI JSON. |
| GET | `/swagger-ui.html` | Swagger UI. |
| GET | `/v1/auth/csrf` | Issues/returns CSRF token. |
| POST | `/v1/auth/login` | Login request; creates refresh cookie on success. |
| POST | `/v1/auth/refresh` | Rotates refresh cookie. |

### Authenticated paths

| Method | Path | Notes |
| --- | --- | --- |
| POST | `/v1/auth/logout` | Revokes current refresh family. |
| GET | `/v1/auth/me` | Current user and newly issued access token. |
| POST | `/v1/auth/change-password` | Required-password-change completion; body includes `newPassword`. |
| GET | `/v1/dashboard` | Authenticated dashboard placeholder. |
| GET | `/v1/dashboard/admin` | ADMIN-only dashboard placeholder. |

### ADMIN-only paths

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/v1/admin/dashboard` | Staff, active-staff, department, and enabled-account counts. |
| GET / POST | `/v1/admin/departments` | List or create departments. |
| PUT | `/v1/admin/departments/{id}` | Update a department. |
| GET / POST | `/v1/admin/staff` | List/filter/paginate staff or create staff. |
| GET / PUT | `/v1/admin/staff/{id}` | Get or update staff. |
| POST | `/v1/admin/staff/{id}/account` | Provision staff account. |
| PUT | `/v1/admin/staff/{id}/account/roles` | Replace roles. |
| PATCH | `/v1/admin/staff/{id}/account/enabled` | Activate/deactivate account. |
| POST | `/v1/admin/staff/{id}/account/reset-password` | Administrative temporary-password reset. |
| GET | `/v1/admin/audit-events` | Filtered/paginated security audit events. |

Use Swagger UI for the generated request/response details. Administrative write operations require both a valid ADMIN bearer token and the CSRF header/cookie pair.

## Pagination, sorting, and filters

Staff listing accepts `page` (zero-based), `size`, and `sort`. Supported staff sort fields are `staffId`, `firstName`, `lastName`, `email`, and `joiningDate`; prefix with `-` for descending order. Sorting uses `staffId` as a deterministic tie-breaker. Invalid negative pages are clamped to zero and size is constrained server-side to 1–100.

Staff filters are `q`, `departmentId`, `status`, `role`, and `accountStatus` (`ACTIVE`, `DISABLED`, or `NOT_PROVISIONED`). The server builds the combined specification before applying pagination, so `totalElements` and `totalPages` reflect the filtered set.

Audit listing accepts `page`, `size`, `eventType`, `outcome`, `from`, and `to`; it returns newest-first results with a stable identifier tie-breaker. The frontend resets page selection when filters change and recovers to the last valid page if a result set contracts.

## Response and error conventions

Paginated resources use:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Staff-management validation, conflicts, and missing records use JSON error objects with `code` and `message`, including `VALIDATION_FAILED`, `STAFF_MANAGEMENT_CONFLICT`, and `STAFF_MANAGEMENT_NOT_FOUND`. Security authentication/authorization failures are handled by the API security handlers. Clients should treat response messages as display text and never parse them for authorization decisions.
