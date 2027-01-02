# EnergIR server security controls

## Authentication and secrets

- `JWT_SECRET` is required in the environment and must contain at least 32 bytes.
  Tests use a clearly marked dummy value in test resources only.
- JJWT 0.13.0 verifies HS256 with a derived `SecretKey`; no static secret or JAXB shim.
- `PUBLIC_ID_SECRET` optionally separates opaque-id keying from JWT rotation; when
  absent it derives from `JWT_SECRET`. Rotate JWT_SECRET to invalidate sessions.
- Login/register are the only unauthenticated POST routes. Health endpoints are
  read-only and do not touch the database. CORS origins come from
  `SECURITY_CORS_ALLOWED_ORIGINS` (defaults to localhost development origin).
- `AuthRateLimitFilter` provides a bounded process-local login/register brake;
  Nginx supplies public IP/connection limits and TLS. Spring binds to
  `127.0.0.1` by default and trusts forwarded headers only from loopback proxy.
- Passwords use BCrypt. Responses include no-store, nosniff, DENY frame, CSP,
  referrer policy, permissions policy and HSTS headers.

## Tenant isolation and validation

- Controllers resolve companyId from `CompanyService.requireCompanyId` and the
  authenticated user's memberships; request bodies cannot select another company.
- Edge ingestion resolves meters within that company's scope. Cross-company
  identifier tests must return 404/403 and create/update nothing.
- All request body models are `@Valid` with bounded strings, collections,
  numeric ranges and nested validation. Opaque foreign keys in JSON are decoded
  then scoped. JSON bodies (including chunked bodies) are capped at 1 MiB.
- Repository access is Spring Data derived/JPQL with bound parameters. JPA SQL
  logging is disabled; API errors never include raw exception text, stack traces
  or rejected values. 404 messages and paths do not echo database ids.

## External identifiers

- Response DTO properties named `id` or `*Id` (except Modbus `edgeMeterId`)
  are serialized as deterministic AES-GCM tokens (`p_...`) using a keyed,
  domain-separated namespace. Internal DB row ids never appear in JSON.
- Path variables and query parameters decode tokens through Spring converters;
  request DTOs decode opaque foreign keys through Jackson deserializers.
- Legacy positive numeric request inputs remain accepted for controlled client
  transition. Remove that fallback only after all clients use returned tokens.

## Verification and rollout

Run `./gradlew test --no-daemon` with JDK 17+ (the local environment used JDK 21).
`PublicIdSecurityTests` verifies opaque IDs, JSON foreign keys, validation,
headers, and rate limiting alongside the existing multi-tenant test suite.
Deploy only behind the updated Nginx limits, with rotated credentials, HTTPS,
database backups, dependency monitoring and staging load tests. Do not expose
the loopback-bound app port directly.
