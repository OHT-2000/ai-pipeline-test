# Specification review — baseline-1 revision r3

- Date: 2026-12-11
- Reviewer: QA Reviewer **role pass executed in the same conversation as the authoring roles**.
  This is **not** an independent review. Provenance and its limits: `development/reports/handoffs.md`.
- Scope reviewed: `specifications/**` at revision r2 (after Product Owner decisions Q-001…Q-009),
  `development/development-plan.json`, `specifications/coding-standards.md`.
- Method: re-read every changed artifact; verify the Q-006 contact-sharing change across rules, contract,
  schema, features and plan; re-check traceability, IDs, dependency graph and rule coverage; run
  `python pipeline/runner/pipeline.py validate`.

## Verdict

**APPROVAL-READY for specification completeness, pending the Product Owner signature.** No blocking
question and no open decision remains; all 13 features are `ready`; the structural validator passes.
The Product Owner has approved the NFR-002 treatment and explicitly deferred implementation.

## Gate results

| Gate | Result | Evidence |
|---|---|---|
| BA gate: rules, workflows, actors, error paths, measurable criteria | **Pass** | 88 rules, 13 features, 100 acceptance criteria; all questions answered and recorded |
| Architecture/data gate: interfaces, security boundaries, invariants, migration order | **Pass** | ADR-001…ADR-010; 27 tables; V001…V012 aligned with features; INV-01…INV-09 mapped |
| Engineering gate: bounded slices, executable checks, test mapping | **Pass with condition** | 33 plan checks, all real argv; execution requires the local POC toolchain (Q-009) |
| PM readiness gate: traceability, approval, consistency | **Pass with condition** | `spec_status=ready` for all 13; approval signature outstanding |
| Runtime gate | **Not applicable** | No implementation; no check executed |

## Delta review of the Product Owner decisions

| Decision | Artifacts changed | Consistency check |
|---|---|---|
| Q-001 seller chooses auction or fixed price | FEAT-005/007/008 status and §10, RULE-502/503 unchanged | Listing aggregate already supports both modes; no schema change |
| Q-002 anonymous browse only | FEAT-006 AC-064, FEAT-007 AC-074, FEAT-009 | `canBid`/`canBuyNow` false for anonymous; 401 on anonymous bid |
| Q-003 deterministic capture, fee 0, no refunds | FEAT-008 §10 | `payment` keeps `CAPTURED`/`FAILED`; ledger balances to zero; no cancel-after-pay path |
| Q-004 post-moderation | FEAT-010 §10 | No `PENDING_REVIEW` state; publish stays immediate |
| Q-005 retention | FEAT-013 §10, RULE-1204, RULE-1303 | 30-day grace, 6-year financial, 90-day logs, 24-month audit consistent in rules and schema |
| **Q-006 seller-consented contact sharing** | RULE-602, RULE-902, new RULE-906, RULE-1301, RULE-1306; `domain-model.md` §2.1–2.3 + INV-09; `database.md` DB-001/DB-004 + data inventory; `schema.sql` (`contact_sharing_enabled`, `contact_sharing_updated_at`, `CONTACT_SHARING` check, partial index); `api-v1.md` §1/§3/§7/§10; FEAT-003 AC-028; FEAT-006 AC-067; FEAT-009 AC-105/106; FEAT-013 AC-140/146 | Pass — see detail below |
| Q-007 email + password only | FEAT-003 status/§10 | No verification table; `email_verified_at` unused |
| Q-008 banners | FEAT-011 §10 | 3 slots, scheduling, aggregates, no identifiers |
| Q-009 local POC | `architecture.md` §8, `development/README.md`, NFR-011 deferred, `COOKIE_SECURE` added | Checks documented; none executed |

### Q-006 detail (the only material behaviour change)

Verified properties:

1. Sharing is **opt-in** (`default false`), changed only by the owner through `PATCH /me`; no endpoint
   accepts another user's id.
2. Every change writes a `CONTACT_SHARING` consent row and an audit entry (RULE-906, AC-028, AC-146).
3. Public exposure happens only in the seller summary of a listing, only while the account is `ACTIVE`;
   a suspended seller exposes nothing (AC-067).
4. Inquiry payloads never contain email or phone, in any sharing state (AC-105, AC-106).
5. After an order is `PAID`, contact details are shown to the counterparty independently of the public
   flag (RULE-902 case 3, AC-098).
6. Disabling sharing takes effect within 60 s; the architecture records the cache bound and the risk.
7. GDPR: consent is exported (AC-140), the flag is reset during anonymization, and the data inventory
   classifies it as personal data.
8. No listing column was added; the projection joins the seller account, so per-listing granularity (Q-015)
   remains an additive future change.

## Findings

### Major (resolved)
1. **Was major — NFR-002 performance thresholds are not gated by any check.** The Product Owner approved
   NFR-002 as a non-gated design target for the POC (2026-12-11). No acceptance criterion claims compliance;
   a `perf` gate is a future change request. Closed.

### Minor (open)
2. **Two rules still lack a dedicated acceptance criterion**: RULE-505 terminal-state immutability for
   `SOLD`/`EXPIRED` listings (partly covered by AC-046) and a buy-now attempt against a suspended listing
   (partly covered by AC-112). Recommend a small change request after the first feature rather than
   expanding the frozen baseline.
3. **Cross-feature check coupling**: FEAT-012 AC-134 asserts the proxy does not expose `/actuator/**`, but
   the proxy is created by FEAT-001. Keep the assertion, but reviewers must know it fails until FEAT-001
   exists.

### Resolved in this revision
4. **Was blocker — eight features blocked by unanswered questions.** All nine questions are answered and
   recorded in `open-questions.md`; the plan now marks 13/13 `ready`.
5. **Was major — no runnable environment.** Q-009 confirms the POC is pulled to a local machine; the
   prerequisite toolchain is documented in `development/README.md`, and no check is claimed as executed.
6. **Was minor — DDL cascade conflict.** `auction`/`bid` no longer cascade from `listing`; the delete-blocking
   bid trigger and the FK now agree (listings with auctions are never hard-deleted, RULE-509).
7. **Was minor — FEAT-006 ready with a blocked dependency.** No feature is blocked any more.

## Traceability spot checks

| Check | Result |
|---|---|
| Every source item in SRC-1 maps to a feature | Pass (`business-specification.md` §8) |
| Every feature has ≥ 1 acceptance criterion | Pass (6–11 each, 100 total) |
| Every AC in the plan appears in its feature body and matches the declared status | Pass (validator + script check) |
| Every ready feature has checks | Pass (33 checks) |
| Contracts cover every endpoint named in features | Pass |
| Schema covers every persisted concept, including contact sharing | Pass (27 tables, DB-001…DB-027) |
| No secret or personal data in artifacts | Pass |
| Dependency graph acyclic and ordered | Pass (validator) |

## What is not claimed

No test has been executed, no check has passed, no code exists, and this review is not independent.
Approval is a Product Owner decision and is still outstanding; the Product Owner has confirmed that
implementation must not start before it.
