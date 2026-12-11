# FEAT-013 — GDPR privacy lifecycle: consent, export, erasure and retention

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-005 answered 2026-12-11: 30-day grace, anonymization, 6-year
  pseudonymized financial records, 90-day logs, 24-month audit)
- Business owner / source references: SRC-1 "personal data security in accordance of EU GDPR guidelines"
- Depends on (FEAT IDs): FEAT-003, FEAT-008
- Requirement / RULE / NFR IDs: FR-1301…FR-1310, RULE-1301…RULE-1308, NFR-001, ADR-002, DB-001, DB-004, DB-025

## 1. Business objective and boundaries (BA)
Users must be able to see and control their personal data: know what they consented to, download a copy,
and have their account erased while the platform keeps only what it must keep for legal and financial
records.

Actors: user (consent, export, erasure, cancellation), admin (audited visibility of privacy requests),
system (export job, grace expiry, anonymization, retention).
In scope: consent capture and withdrawal, self-service export with time-limited download, erasure request
with 30-day grace and cancellation, anonymization job, deferral when obligations exist, retention job for
operational data, audit evidence of every request.
Exclusions: legal hold workflow, DPO console, breach notification tooling, consent for cookies beyond the
session cookie, data-processing agreements, cross-border transfer records, backups beyond documented
retention.

## 2. Functional requirements and workflows (BA)
- **FR-1301** Registration records terms and privacy consent with document versions; marketing consent is
  optional and separately recorded.
- **FR-1302** A user withdraws marketing consent at any time; withdrawal is immediate and does not affect
  account use.
- **FR-1303** A user requests a data export; the platform produces a JSON archive and a download link valid
  for 24 hours.
- **FR-1304** A user requests erasure; the account enters a 30-day grace period and all sessions are revoked.
- **FR-1305** A user cancels erasure during the grace period; the account returns to `ACTIVE`.
- **FR-1306** After the grace period the anonymization job removes personal data, archives listings, deletes
  images, pseudonymizes references and sets status `DELETED`.
- **FR-1307** If the user has open obligations (unpaid or paid orders, open auctions), anonymization is
  deferred with a reason and completes when obligations resolve or after the maximum deferral.
- **FR-1308** A retention job deletes expired tokens, old login attempts, old idempotency keys and expired
  metrics according to configuration.
- **FR-1309** Every privacy request and completion is recorded in `privacy_request` and `audit_log`.
- **FR-1310** An admin can list privacy requests without seeing export contents.

Flows: consent → export → erasure request → grace → anonymize. Failure: second export within 24 h → `429`;
erasure while `PENDING_DELETION` → `409`; cancel without a request → `404`; download by another user →
`404`; download after expiry → `410`.

## 3. Business rules and edge cases (BA)
RULE-1301 (consent), RULE-1302 (export), RULE-1303 (erasure/anonymization), RULE-1304 (deferral),
RULE-1305 (access control on personal data), RULE-1306 (minimization), RULE-1307 (evidence), RULE-1308
(transport/secrets).

Edge cases: an account with a `PAID` order is anonymized only after completion or the 90-day cap; an
anonymized seller's completed orders remain readable by the buyer with "Deleted user" as counterparty; an
erased user's email placeholder cannot be registered again by another person (hash-based, non-routable); the
export must include consent history and audit entries about the user but never other users' data; the
anonymization job is idempotent and resumable; deletion of images is asynchronous but retried until done;
cancelling erasure after grace started is refused.

## 4. Acceptance criteria (BA)
- **AC-140** An export request returns `202` and produces a downloadable JSON archive containing the user's
  profile (including the contact-sharing setting), consents (including `CONTACT_SHARING`), listings, bids,
  orders, inquiries and own reports, and no other user's personal data.
- **AC-141** A second export request within 24 hours returns `429 MARKETPLACE_EXPORT_THROTTLED`; a download
  by a different user returns `404`, and an expired link returns `410`.
- **AC-142** An erasure request sets status `PENDING_DELETION` with `graceEndsAt` 30 days later, revokes all
  refresh tokens, and blocks normal API use with `403 MARKETPLACE_ACCOUNT_PENDING_DELETION` while still
  allowing the cancellation call.
- **AC-143** Cancelling erasure during the grace period returns the account to `ACTIVE`; the user must log in
  again because previous sessions stay revoked.
- **AC-144** After the grace period the anonymization job replaces the email with a non-routable placeholder,
  clears display name, phone, city and password hash, sets status `DELETED` and `anonymizedAt`, archives the
  user's listings and deletes their images, while orders, payments and ledger rows remain with the
  pseudonymous user id.
- **AC-145** When the user has a `PAID` order, erasure is recorded as `DEFERRED` with a reason, no personal
  data is removed before the order completes, and anonymization completes afterwards or at the 90-day cap.
- **AC-146** Registration stores `TERMS` and `PRIVACY` consent with document versions and timestamps; a
  marketing withdrawal sets `revokedAt` immediately without blocking account use; enabling or disabling
  contact sharing stores a `CONTACT_SHARING` consent event and an audit entry; registration without terms
  or privacy acceptance returns `400 MARKETPLACE_CONSENT_REQUIRED`.
- **AC-147** The retention job deletes refresh tokens expired for more than 30 days, login attempts older
  than 90 days, idempotency keys older than 24 hours and metrics older than the configured retention, and
  records the run; running it twice deletes nothing the second time.

## 5. Architecture and interface contracts (Architect)
Components: `privacy.api` (`PrivacyController`), `privacy.application` (`RequestExport`, `DownloadExport`,
`RequestErasure`, `CancelErasure`, `AnonymizeExpiredAccounts`, `RunRetention`), `privacy.domain`
(`PrivacyRequest`, `AnonymizationPlan`), `privacy.infrastructure` (archive writer to object storage,
repositories, scheduler). Contracts: `contracts/api-v1.md` §14. Trust boundary: self-service only; export
archive key is unguessable and pre-signed for 24 h. Failure behaviour: anonymization per user in one
transaction; storage deletion retried by job. ADR-002 (pseudonymous ids), RULE-1303.

## 6. Persistence and migration (Database Expert)
`V012__privacy.sql`: `privacy_request` (DB-025, partial unique open request per type), anonymization support
columns already present on `app_user` (DB-001), retention indexes. `CHECK (status <> 'DELETED' OR ...)`
enforces no residual PII. Anonymization updates `app_user` (including resetting `contact_sharing_enabled`), archives
`listing`, deletes `listing_image` and sets `inquiry_message.body = '[deleted]'`. No backfill. Legal retention of orders/payments/ledger is
configured, never deleted by this feature.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/privacy/**`,
`backend/src/main/resources/db/migration/V012__privacy.sql`,
`frontend/src/features/privacy/{PrivacySettingsPage.tsx,ErasureDialog.tsx}`.
Steps: consent read/write; export assembler per module through read ports; archive to object storage with
expiry metadata; erasure state machine; anonymization plan executor; deferral check against order and
auction state; retention job; admin listing; frontend privacy page with explicit confirmation text and grace
countdown; tests tagged `feature-013`.
Discretion: archive JSON layout, batch size of jobs, exact placeholder format.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-1301 | AC-140 | export | 202, archive content complete |
| TEST-1302 | AC-141 | second export, foreign/expired download | 429, 404, 410 |
| TEST-1303 | AC-142 | erasure request | PENDING_DELETION, tokens revoked, API blocked |
| TEST-1304 | AC-143 | cancel in grace | ACTIVE, sessions still revoked |
| TEST-1305 | AC-144 | run anonymization | no PII, DELETED, orders kept |
| TEST-1306 | AC-145 | erasure with paid order | DEFERRED, then anonymized |
| TEST-1307 | AC-146 | consent capture/withdrawal | versions stored, immediate revoke |
| TEST-1308 | AC-147 | retention twice | deleted once, run recorded |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-013`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/privacy`;
`backend-regression` = `mvn -B -f backend/pom.xml test -Dgroups=regression`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-140…AC-147 verified; checks pass; no blocker/major findings; anonymization proven to leave no PII by
query-based assertions; no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-005 answered 2026-12-11**: 30-day grace, then anonymization; financial records pseudonymized for 6
years; logs 90 days; audit 24 months. The retention values in this specification are therefore confirmed
policy, not proposals. AC-140…AC-147 stand. Review: same-session QA pass, not independent.
