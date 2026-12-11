# FEAT-012 — Telemetry, metrics and audit observability

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-005 and Q-008 answered 2026-12-11: retention 90 days logs / 24 months
  audit and metrics; banner metrics aggregated without identifiers)
- Business owner / source references: SRC-1 "telemetry metrics", "personal data security in accordance of
  EU GDPR guidelines"
- Depends on (FEAT IDs): FEAT-001, FEAT-004
- Requirement / RULE / NFR IDs: FR-1201…FR-1206, RULE-1201…RULE-1205, NFR-008, ADR-010, DB-024, DB-027

## 1. Business objective and boundaries (BA)
Operators need to see whether the platform is healthy and whether the business is working (registrations,
published listings, accepted bids, paid orders, banner performance) without collecting personal data. Support
needs an audit trail for privileged actions.

Actors: operator (technical metrics, outside the product UI), admin (business dashboard and audit query).
In scope: Micrometer metrics, Prometheus endpoint, structured request logging with correlation id, business
metric recording and daily aggregation, admin metrics API, admin audit query, PII deny-list enforcement,
job run observability.
Exclusions: per-user analytics, funnels, third-party analytics SDKs, distributed tracing backend, alerting
rules, dashboards as code, log shipping configuration.

## 2. Functional requirements and workflows (BA)
- **FR-1201** The application exposes Prometheus-format metrics including HTTP request duration and status
  counters.
- **FR-1202** Every request logs one structured line with correlation id, route template, status and
  duration; request bodies, emails, tokens and IPs are never logged.
- **FR-1203** Domain events (registration, listing published, bid accepted, order paid, banner impression,
  banner click) increment daily business counters.
- **FR-1204** An admin reads aggregated business metrics for a date range.
- **FR-1205** An admin queries the audit log by target or actor, paginated.
- **FR-1206** Scheduled jobs record claimed and failed counts per run.

Flows: event occurs → counter upsert for the UTC day → dashboard reads series. Failure: metrics backend
unavailable → counters still recorded in the database; log line cannot be written → request still succeeds.

## 3. Business rules and edge cases (BA)
RULE-1201 (no PII), RULE-1202 (aggregation), RULE-1203 (dashboard access), RULE-1204 (retention),
RULE-1205 (correlation).

Edge cases: a counter increment for the same event retried must not double-count when the event is
idempotent (use the same transaction as the event); the dashboard for a range with no data returns empty
points, not an error; `from` after `to` → `400`; metric names are a closed set validated by a test; audit
entries are read-only; `/actuator/prometheus` is not exposed through the public proxy.

## 4. Acceptance criteria (BA)
- **AC-130** `GET /api/v1/admin/metrics` returns `403 MARKETPLACE_FORBIDDEN` for a `USER` and a `MODERATOR`,
  and `200` for an `ADMIN`.
- **AC-131** A successful registration, listing publication, accepted bid and paid order each increase their
  daily business counter by exactly one for the current UTC day; replaying an idempotent request does not
  increase any counter again.
- **AC-132** The admin metrics response contains only metric names, dates and integer values — no user id,
  email, display name or listing content.
- **AC-133** A test that emits a log line containing an email, a bearer token or a message body fails the PII
  deny-list check, and normal request logging includes correlation id, route template, status and duration.
- **AC-134** `/actuator/prometheus` returns HTTP metrics including `http_server_requests_seconds`, and the
  public proxy configuration does not route `/actuator/**` to the backend.
- **AC-135** Each scheduled job run writes one `scheduled_job_run` row with `claimed_count`, `failed_count`
  and a terminal status, and an admin can query the audit log filtered by target and by actor.

## 5. Architecture and interface contracts (Architect)
Components: `insight.api` (`AdminMetricsController`, `AdminAuditController`), `insight.application`
(`RecordMetric`, `FlushDailyMetrics`, `QueryMetrics`, `QueryAudit`), `platform.observability`
(`MetricRecorder`, `CorrelationFilter`, log encoder, PII deny-list), actuator configuration.
Contracts: `contracts/api-v1.md` §13. Trust boundary: metrics and audit are admin-only; Prometheus is
network-restricted. Failure behaviour: telemetry must never fail a business request; exceptions in
recording are caught and logged without payloads. ADR-010.

## 6. Persistence and migration (Database Expert)
`V011__telemetry.sql`: `metric_daily` (DB-024, PK name/date), audit and job indexes (DB-021, DB-027).
Counter write uses `INSERT … ON CONFLICT (metric_name, stat_date) DO UPDATE SET value = value + 1` in the
event's transaction. Retention per RULE-1204, configurable, executed by FEAT-013's job. No backfill.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/insight/**`,
`backend/src/main/java/com/marketplace/platform/observability/**`,
`backend/src/main/resources/{logback-spring.xml,application.yml}`,
`backend/src/main/resources/db/migration/V011__telemetry.sql`,
`frontend/src/features/admin-metrics/{MetricsDashboardPage.tsx,AuditLogPage.tsx}`.
Steps: `MetricRecorder` port with database and Micrometer adapters; call sites in identity, selling,
trading, marketing; correlation filter and JSON encoder; PII deny-list test; admin controllers; dashboard
with date range and simple line/table rendering; tests tagged `feature-012`.
Discretion: metric naming constants, chart library, sampling of technical metrics.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-1201 | AC-130 | metrics endpoint per role | 403/403/200 |
| TEST-1202 | AC-131 | trigger events, replay | +1 each, no double count |
| TEST-1203 | AC-132 | metrics payload | aggregates only |
| TEST-1204 | AC-133 | PII log emission | deny-list test fails as designed |
| TEST-1205 | AC-134 | prometheus endpoint, proxy config | metrics present, not proxied |
| TEST-1206 | AC-135 | job run, audit query | job row, filtered results |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-012`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/admin-metrics`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-130…AC-135 verified; checks pass; no blocker/major findings; no PII in metrics or logs; no spec/plan
edits.

## 10. Open questions and review status (PM)
**Q-005 answered 2026-12-11**: retention is 90 days for logs and 24 months for audit and metrics, kept as
configuration with those defaults. **Q-008 answered**: banner impressions and clicks are aggregated per
banner per day without cookies or identifiers. Q-014 (observability backend) remains non-blocking for the
POC. Review: same-session QA pass, not independent.
