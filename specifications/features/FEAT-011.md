# FEAT-011 — Marketing banner module

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-008 answered 2026-12-11: admin CRUD, 3 slots, scheduling, aggregated
  impressions and clicks, no cookies or identifiers)
- Business owner / source references: SRC-1 "basic marketing web banner module", "telemetry metrics"
- Depends on (FEAT IDs): FEAT-004
- Requirement / RULE / NFR IDs: FR-1101…FR-1106, RULE-1101…RULE-1106, NFR-001, NFR-009, ADR-005, DB-022, DB-023

## 1. Business objective and boundaries (BA)
Marketing needs to promote campaigns on the marketplace without a content-management system. An admin
schedules an image with a link for a defined slot and period; the platform shows it and counts impressions
and clicks in aggregate, without tracking individuals.

Actors: admin (manages banners), visitor/user (sees banners). In scope: admin CRUD with soft delete,
scheduling window, slot resolution and ordering, public serving, impression and click counting, per-day
statistics for admins, accessibility metadata.
Exclusions: third-party ad networks, targeting/segmentation, A/B testing, personalization, per-user
tracking, click fraud detection, A/B statistics significance.

## 2. Functional requirements and workflows (BA)
- **FR-1101** An admin creates a banner with title, image, alt text, https target, slot, window, active flag
  and priority.
- **FR-1102** An admin edits or soft-deletes a banner; deleted banners stop serving but keep statistics.
- **FR-1103** The public endpoint returns banners for a slot that are active and inside their window,
  ordered by priority.
- **FR-1104** Rendering a banner records one impression for the current UTC day.
- **FR-1105** Clicking a banner records one click and redirects to the target with `302`.
- **FR-1106** An admin reads daily impression and click statistics for a date range.

Flows: admin creates banner → visitor loads home → banner served → impression counted → click → counted and
redirected. Failure: inactive/out-of-window banner not served (empty list); unknown slot → `400`; invalid
target or missing alt text → `400`; non-admin management → `403`.

## 3. Business rules and edge cases (BA)
RULE-1101 (slots and ordering), RULE-1102 (admin-only), RULE-1103 (window), RULE-1104 (target and alt
text), RULE-1105 (measurement, no identifiers), RULE-1106 (soft delete).

Edge cases: two banners with the same priority are ordered newest first; an impression for a banner that
became inactive between fetch and render is ignored (`404`); clicks on an expired banner return `404` rather
than redirecting; statistics are idempotent per day (increments, not overwrite); a banner image deleted from
storage makes the banner unservable and it is excluded from the response; `HOME_HERO` returns at most one
banner even if several are active.

## 4. Acceptance criteria (BA)
- **AC-120** An admin creating a valid banner receives `201`, and `GET /api/v1/banners?slot=HOME_HERO`
  returns it for an anonymous visitor while the window is active.
- **AC-121** A `USER` or `MODERATOR` calling any `/api/v1/admin/banners` endpoint receives `403
  MARKETPLACE_FORBIDDEN`.
- **AC-122** A banner that is inactive, not yet started, or already ended is not returned by the public
  endpoint; a `HOME_HERO` request returns at most one banner.
- **AC-123** An impression request increments that banner's impression count for the current UTC day by
  exactly one and sets no cookie; a click request returns `302` with the target `Location` and increments the
  click count by exactly one.
- **AC-124** A banner with an `http://` target, a non-https URL, or alt text shorter than 5 characters is
  rejected with `400 MARKETPLACE_VALIDATION_FAILED`.
- **AC-125** Soft-deleting a banner removes it from public responses while its historical daily statistics
  remain readable by an admin.

## 5. Architecture and interface contracts (Architect)
Components: `marketing.api` (`BannerController`, `AdminBannerController`), `marketing.application`
(`CreateBanner`, `UpdateBanner`, `DeleteBanner`, `ListServingBanners`, `RecordImpression`, `RecordClick`,
`GetBannerStats`), `marketing.domain` (`Banner`, `BannerSlot`, `DailyStatistic`), `marketing.infrastructure`
(repositories, storage presigner). Contracts: `contracts/api-v1.md` §12. Trust boundary: management is
admin-only; public endpoints are anonymous and identifier-free. Failure behaviour: counting failures are
logged and never block the redirect. ADR-005 (image storage), ADR-010 (no personal tracking).

## 6. Persistence and migration (Database Expert)
`V010__banners.sql`: `banner` (DB-022, window/target/alt checks, soft delete, version),
`banner_daily_stat` (DB-023, PK banner/date). Counting uses `INSERT … ON CONFLICT DO UPDATE SET
impressions = impressions + 1`. Index `(slot, active, starts_at, ends_at)` for serving. No backfill.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/marketing/**`,
`backend/src/main/resources/db/migration/V010__banners.sql`,
`frontend/src/features/banners/{BannerAdminPage.tsx,BannerSlot.tsx}`, `frontend/src/features/admin/`.
Steps: banner aggregate with window validation; slot resolution query; impression/click counters; redirect
controller; admin CRUD with image attach; statistics query; frontend slot component with lazy impression
call and accessible link; tests tagged `feature-011`.
Discretion: impression de-duplication within a single page view, cache headers on public responses.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-1101 | AC-120 | create banner, read slot | 201, served |
| TEST-1102 | AC-121 | user/moderator admin call | 403 |
| TEST-1103 | AC-122 | inactive/future/expired banners | not served, max 1 hero |
| TEST-1104 | AC-123 | impression, click | +1 each, 302, no cookie |
| TEST-1105 | AC-124 | http target, short alt text | 400 |
| TEST-1106 | AC-125 | soft delete then stats | not served, stats kept |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-011`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/banners`.
Prerequisites: JDK 21, Maven, Docker (MinIO for image), Node 20+.

## 9. Definition of done
AC-120…AC-125 verified; checks pass; no blocker/major findings; no cookie or identifier stored; no
spec/plan edits.

## 10. Open questions and review status (PM)
**Q-008 answered 2026-12-11**: admin CRUD, 3 slots, scheduling and aggregated impressions/clicks with no
cookies or identifiers. AC-120…AC-125 stand; no third-party ad tags, so no additional privacy assessment is
required. Review: same-session QA pass, not independent.
