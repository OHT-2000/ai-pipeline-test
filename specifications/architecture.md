# Architecture baseline

- Baseline: `baseline-1` · Status: **ready for Product Owner approval** (revision r2: Q-001…Q-009 applied)
- Author: Solution Architect role pass. Inputs: `business-specification.md`, `business-rules.md`,
  `domain-model.md`, `SRC-1`.
- Decisions: `decisions/ADR-001.md` … `ADR-010.md`. Contracts: `contracts/api-v1.md`,
  `contracts/error-codes.md`.
- All repository paths below are **proposed** (greenfield); nothing in `backend/` or `frontend/` exists yet.

## 1. System shape

A modular monolith: one Spring Boot application exposing a versioned REST API, one React single-page
application served as static files, one PostgreSQL database, one S3-compatible object store for images,
and a reverse proxy for TLS termination and routing.

```
            ┌──────────────────────────── Browser ────────────────────────────┐
            │  React SPA (Vite build, static assets)                          │
            └───────────────┬─────────────────────────────┬───────────────────┘
                            │ HTTPS (same origin)         │ HTTPS pre-signed PUT/GET
                    ┌───────▼────────┐            ┌───────▼──────────┐
                    │ Nginx (proxy)  │            │ MinIO / S3 bucket│
                    │ /  -> SPA      │            │ listing-images   │
                    │ /api -> app    │            │ banner-images    │
                    └───────┬────────┘            └──────────────────┘
                            │ /api/v1
                    ┌───────▼─────────────────────────────┐
                    │ Spring Boot application (single jar)│
                    │ api → application → domain          │
                    │            infrastructure           │
                    └───────┬─────────────────────────────┘
                            │ JDBC (pooled)
                    ┌───────▼────────┐        ┌──────────────────────────┐
                    │ PostgreSQL 16  │        │ Scheduler (same JVM)     │
                    │ Flyway-managed │        │ auction close, expiry,   │
                    └────────────────┘        │ retention, anonymization │
                                              └──────────────────────────┘
```

## 2. Technology stack (ADR-001, ADR-002, ADR-008)

| Layer | Choice | Version floor | Rationale |
|---|---|---|---|
| Language (backend) | Java | 21 (LTS) | Matches organisation standard; records, sealed types and pattern matching support the Result pattern |
| Framework | Spring Boot (Web, Security, Data JPA, Validation, Actuator) | 3.3.x | Mainstream, well-understood by the organisation |
| Build | Maven (single module) | 3.9 | Simple, reproducible, one module keeps a vertical slice buildable |
| Database | PostgreSQL | 16 | Organisation standard; full-text search, `citext`, JSONB |
| Migrations | Flyway | 10.x | Versioned, ordered, reviewable SQL |
| Object storage | S3-compatible API (MinIO locally) | current | No vendor lock-in; pre-signed uploads |
| Frontend | React + TypeScript + Vite | React 18, TS 5, Vite 5 | Organisation standard; fast dev loop |
| Frontend data | TanStack Query + React Router | 5.x / 6.x | Server-state cache and routing without bespoke plumbing |
| Frontend tests | Vitest + React Testing Library + MSW, axe-core | current | Unit/component/a11y checks |
| Backend tests | JUnit 5, AssertJ, Testcontainers (PostgreSQL, MinIO) | current | Real infrastructure, no mocks for persistence |
| Static analysis | SpotBugs + PMD + Checkstyle (backend), ESLint + Prettier + `tsc --noEmit` (frontend), ArchUnit | current | NFR-003…NFR-006 |
| Observability | Micrometer + Prometheus registry, structured JSON logs, `audit_log` | current | NFR-008 |
| Packaging | Docker images + docker compose | current | NFR-010 |

## 3. Backend structure

Package-by-feature, four layers per module (`com.marketplace.<module>`):

```
backend/src/main/java/com/marketplace/
  platform/        error model, Result, ProblemDetails mapping, correlation, security config, clock
  identity/        account, credentials, sessions, consent, profile
  access/          roles, role administration
  selling/         listings, images, categories
  catalog/         public read model and search
  trading/         auctions, bids, orders, payments, ledger, scheduler jobs
  communication/   inquiries, messages
  trust/           reports, moderation, audit
  marketing/       banners
  insight/         daily metrics, dashboard
  privacy/         export, erasure, retention
```

Per module: `api` (controllers, request/response DTOs, mappers), `application` (use cases,
transaction boundaries, returns `Result<T>`), `domain` (aggregates, value objects, invariants, repository
ports), `infrastructure` (JPA entities/adapters, storage, mail stub). Dependencies point inward only;
`api` and `infrastructure` never leak into `domain`. Cross-module calls go through published application
interfaces, never another module's repositories.

### 3.1 Error and Result model (ADR-003)

```java
public sealed interface Result<T> permits Result.Ok, Result.Err {
    record Ok<T>(T value) implements Result<T> {}
    record Err<T>(DomainError error) implements Result<T> {}
}
public record DomainError(String code, String message, HttpStatus status, List<FieldViolation> violations) {}
```
- Use cases return `Result<T>`; controllers translate `Err` to `problem+json` using the error catalogue.
- `@RestControllerAdvice` handles only: `DomainError` unwrapping (defensive), validation exceptions,
  `MethodArgumentTypeMismatch`, `AccessDeniedException`, and `Exception` → `MARKETPLACE_INTERNAL_ERROR`
  with a correlation id and no internal detail.
- Every error code is registered in `contracts/error-codes.md`; an unknown code fails a unit test.

### 3.2 Authentication and authorization (ADR-004)

- Login → short-lived access JWT (15 min, HS256, secret from environment) in the `Authorization: Bearer`
  header, plus an opaque refresh token in an `HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth` cookie.
- Refresh rotates the token; reuse revokes the family (RULE-305).
- Roles are read from the database per request (60 s cache) so grants apply without re-login (RULE-401).
- Method security (`@PreAuthorize`) enforces capabilities; resource ownership is checked inside the use
  case with the resource loaded in the same transaction (RULE-403).
- Anonymous access is limited to `GET` catalog, listing detail, banner and category endpoints
  (see `contracts/api-v1.md` §Public endpoints).

### 3.3 Transactions and concurrency

- One transaction per use case, opened in `application` (`@Transactional`), never in controllers.
- Bids: `SELECT … FOR UPDATE` on the `auction` row, then validate and insert; a unique constraint on
  `(listing_id, amount_minor)` is the last line of defence (RULE-709).
- Auction close, order expiry, retention and anonymization jobs claim work with
  `FOR UPDATE SKIP LOCKED` and guarded status transitions so each unit of work happens exactly once
  (RULE-710).
- Optimistic locking (`version`) on listings, auctions, orders and banners; stale writes →
  `MARKETPLACE_VERSION_CONFLICT`.

### 3.4 Scheduled work

Single active instance (EXC-09). Jobs run in the application process with a database-backed claim:

| Job | Interval | Rule |
|---|---|---|
| Close due auctions | 30 s | RULE-706, RULE-710 |
| Expire unpaid orders | 60 s | RULE-803 |
| Auto-complete paid orders | 1 h | RULE-807 |
| Aggregate daily metrics flush | 5 min | RULE-1202 |
| Retention and anonymization | daily 03:00 UTC | RULE-1204, RULE-1303 |
| Image garbage collection | daily 04:00 UTC | RULE-512 |

Jobs are disabled in tests unless explicitly enabled, and expose a Micrometer counter and a
`job_runs` audit line.

## 4. Trust boundaries and security controls

| Boundary | Control |
|---|---|
| Browser ↔ Nginx | TLS only; HSTS; CSP without `unsafe-inline`; `X-Content-Type-Options`, `Referrer-Policy` |
| Browser ↔ API | Bearer JWT for access; refresh cookie scoped to `/api/v1/auth`; CSRF protection on refresh/logout via `SameSite=Lax` + origin check |
| API ↔ PostgreSQL | Private network, least-privilege role, no dynamic SQL concatenation |
| API ↔ object storage | Private bucket, pre-signed PUT/GET ≤ 10 min, server-side content validation, key prefix per user |
| Uploaded content | Type/size/magic-byte validation, image re-encode optional, no SVG, no HTML serving |
| Admin surfaces | Role-gated, audited, no anonymous access, rate limited |
| Logs/metrics | PII deny-list, no tokens, no message bodies (RULE-1201) |

Data classification: public (listings, banners), internal (orders, bids), personal (email, phone, name,
messages), secret (password hash, refresh tokens, JWT secret). Personal and secret data never leave the
API except to their owner, the counterparty after payment, an audited admin, or — for the seller's email
and phone only — a public listing reader when the seller explicitly enabled contact sharing (RULE-906).
Inquiry endpoints never expose contact details.

## 5. Failure behaviour

| Failure | Behaviour |
|---|---|
| Database unavailable | API returns `503 MARKETPLACE_DEPENDENCY_UNAVAILABLE` with `Retry-After`; readiness probe fails |
| Object storage unavailable | Upload intent and attach fail with `503`; existing images continue to serve from cache/CDN if configured |
| Scheduler missed run | Next run claims all due work; closing/expiry are idempotent, no double orders |
| Duplicate client retry | `Idempotency-Key` replays the stored response (RULE-105) |
| Partial payment write | Single transaction covers order state, payment row and ledger entries; all or nothing |
| Token theft/reuse | Refresh family revoked, user must re-authenticate |
| Oversized or malformed upload | Rejected before storage write; no orphan objects |

No retry loops against external services exist in baseline 1 because no external payment provider is
integrated.

## 6. Performance and capacity assumptions

- Target workload: 50 000 listings, 500 000 bids, 100 000 orders; 50 req/s peak reads, 10 req/s peak
  writes (proposed, not measured).
- Catalog reads served by indexed queries and a `tsvector` GIN index; listing detail cached per request
  only (no application cache in baseline 1).
- Pagination bounded at 100 rows; no unbounded list endpoints.
- NFR-002 thresholds are acceptance targets for the `perf` test tag, not measured results.

## 7. Feature architecture constraints

| Feature | Components touched | Contract | Notes |
|---|---|---|---|
| FEAT-001 | `platform`, `infrastructure`, build, compose | error codes, health | establishes Result, problem+json, Flyway, Testcontainers base |
| FEAT-002 | frontend shell | `api-v1.md` §Public, §Auth | API client maps problem+json to typed errors |
| FEAT-003 | `identity` | `/auth/*`, `/me` | refresh rotation, lockout, consent |
| FEAT-004 | `access` | `/admin/users/*` | role cache invalidation on grant/revoke |
| FEAT-005 | `selling` + storage | `/listings`, `/media/*` | pre-signed uploads, publish prerequisites |
| FEAT-006 | `catalog` (read model) | `/catalog/*` | no writes; anonymous allowed |
| FEAT-007 | `trading` (auction, bid) + scheduler | `/listings/{id}/bids` | row lock + unique amount |
| FEAT-008 | `trading` (order, payment, ledger) | `/orders/*` | idempotent capture, ledger balance |
| FEAT-009 | `communication` | `/inquiries/*` | participant-only access |
| FEAT-010 | `trust` | `/reports`, `/moderation/*` | immutable audit, conflict-of-interest check |
| FEAT-011 | `marketing` | `/admin/banners`, `/banners` | slot resolution, daily counters |
| FEAT-012 | `insight`, actuator, logging | `/admin/metrics`, `/actuator/prometheus` | PII deny-list, dashboard |
| FEAT-013 | `privacy` + scheduler | `/me/privacy/*` | export artifact, anonymization, retention |

## 8. Deployment

- **Deployment target is a local development POC** (Q-009): the code is pulled into a developer machine and
  started with `docker compose up`. There is no production environment, no HA, no managed TLS termination
  and no backup schedule in baseline 1; NFR-011 is deferred accordingly.
- `infra/docker-compose.yml`: `postgres`, `minio`, `backend`, `frontend` (Nginx), optional `prometheus`.
- Backend configuration exclusively from environment variables: `DB_URL`, `DB_USER`, `DB_PASSWORD`,
  `JWT_SECRET`, `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET_LISTINGS`,
  `S3_BUCKET_BANNERS`, `APP_BASE_URL`, `MAIL_MODE=log`, `COOKIE_SECURE` (default `true`, `false` allowed
  only in the `local` profile).
- Health: `/actuator/health` (liveness+readiness) and `/api/v1/health` (public minimal status).
- Startup order: Flyway migration → readiness. No destructive migration on startup without review.
- Backups: daily `pg_dump` to external storage (NFR-011); restore drill documented in the runbook
  delivered with FEAT-001.

## 9. Known architecture risks

| Risk | Impact | Mitigation |
|---|---|---|
| Single-instance scheduler | Auction close delay during downtime | 30 s interval + catch-up claim on restart; documented in ADR-006 |
| Post-moderation | Prohibited content briefly public | Report path, fast takedown, audit (pending Q-004) |
| Simulated payments | No real funds; ledger is illustrative | Explicit exclusion EXC-01, UI labelling "simulated" |
| Object storage dependency | Uploads fail when unavailable | Explicit 503, no partial writes |
| Pre-signed URL leakage | Unauthorized image read | Short TTL, unguessable keys, no PII in keys |
| Seller contact details exposed after consent is withdrawn | Privacy complaint | 60 s maximum projection cache; consent revocation audited; RULE-906 tested (AC-067) |
| Local POC without TLS | Session cookie exposure on a shared network | `COOKIE_SECURE` stays `true` by default; the local override is documented as POC-only |
