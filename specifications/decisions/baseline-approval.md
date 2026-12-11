# Baseline approval record — `baseline-1`

- Status: **APPROVED AND FROZEN** (2026-12-11) — Product Owner approval received in conversation
- Package revision: r3 (2026-12-11) — decisions Q-001…Q-009 and the NFR-002 treatment applied
- Frozen baseline id: `baseline-1` (immutable from approval onward)
- Requested by: Software PM (same-session role passes; see `development/reports/handoffs.md`)
- Scope of approval: the specification package only. Approval does **not** authorise implementation,
  deployment, or any change to the source brief.

## Decisions recorded (no blocking question remains)

| Question | Product Owner decision | Reflected in |
|---|---|---|
| Q-001 selling model | Seller chooses **auction or fixed price** per listing | FEAT-005, FEAT-007, RULE-502/503 |
| Q-002 anonymous capability | **Browse and view detail only**; account required to bid, buy, contact | FEAT-006 AC-064, FEAT-007 AC-074, FEAT-009 |
| Q-003 simulated payment | **Deterministic capture, double-entry ledger, fee 0, no refunds, no wallets** | FEAT-008, RULE-801…RULE-809, ADR-007 |
| Q-004 moderation | **Post-moderation**; hide/restore listings, suspend users | FEAT-010, RULE-1001…RULE-1007, ADR-009 |
| Q-005 GDPR | **30-day grace → anonymize; 6-year pseudonymized financial records; 90-day logs; 24-month audit** | FEAT-013, RULE-1303, RULE-1204 |
| Q-006 contact details | **Email/phone visible only when the seller agrees to share contact data** | RULE-602, RULE-902, RULE-906, FEAT-003 AC-028, FEAT-006 AC-067, FEAT-009 AC-105/106, `app_user.contact_sharing_enabled`, `CONTACT_SHARING` consent |
| Q-007 authentication | **Email + password only**; verification and admin MFA deferred | FEAT-003, ADR-004 |
| Q-008 banners | **Admin CRUD, 3 slots, scheduling, aggregated impressions/clicks, no cookies/identifiers** | FEAT-011, FEAT-012 |
| Q-009 environment | **Development POC pulled to a local environment**; checks run there | `development/README.md`, architecture §8, NFR-011 deferred |
| NFR-002 gating | **Approved as a non-gated design target for the POC** — no performance check is added to `baseline-1` | NFR-002 row in `business-specification.md` §6, `SPEC-REVIEW.md` finding 2 |

Assumptions A-01…A-13 (`assumptions.md`) are confirmed by approving this baseline unless explicitly
overridden. A-05…A-08, A-10, A-12 and the mode part of A-09 are already entailed by the answers above.

## What approval means

Approving `baseline-1` confirms that:

1. The scope and exclusions in `business-specification.md` §2 match the Product Owner's intent.
2. The business rules RULE-101…RULE-1308 (88 rules) are the intended marketplace policy.
3. The architecture decisions ADR-001…ADR-010 are acceptable technical direction for a POC.
4. The retention and privacy behaviour in RULE-1301…RULE-1308 is legally acceptable.
5. The 13 features, their dependencies and their 100 acceptance criteria are the agreed delivery slices.
6. Development may begin feature by feature, in plan order, after the baseline is frozen.

Approval does not assert that any test passed, that any check ran, or that the code exists.

## Performance requirement treatment (decided)

NFR-002 is **approved as a non-gated design target** (Product Owner, 2026-12-11). The thresholds remain
documented targets for the POC and no `perf` check is added to `baseline-1`. Consequence: no acceptance
criterion claims NFR-002 compliance; adding a performance gate later is a change request that adds a
`perf` check and, if needed, a load-test harness. This closes review finding 2.

## Approval procedure

1. Product Owner records approval in the signature table below. Until then `baseline-1` stays unfrozen and
   no development may start (the Product Owner has confirmed this on 2026-12-11).
2. PM freezes the baseline, runs `python pipeline/runner/pipeline.py validate`, then
   `python pipeline/runner/pipeline.py init` (creates runner-owned state; do not run twice).
3. Development starts with the lowest-priority eligible feature, one feature per session.

## Approval signatures

| Role | Name | Decision | Date | Notes |
|---|---|---|---|---|
| Product Owner | not provided | **APPROVED** | 2026-12-11 | "baseline approved" received in conversation. Decisions Q-001…Q-009 and the NFR-002 non-gated treatment are included. Specification package revision r3 frozen as `baseline-1`. |
| Software PM | OpenHands agent | recorded | 2026-12-11 | Approval recorded, baseline frozen, runner state initialised once. No feature implemented. |

## Freeze record

- Approved package: `baseline-1`, revision r3, 13 features, 100 acceptance criteria, 33 plan checks.
- Fingerprint: `development/development-state.json` → `baseline_sha256`; a copy is kept in
  `development/reports/baseline-freeze.json`.
- The fingerprint covers `development/development-plan.json`, `AGENTS.md` and every file under
  `specifications/`. **Any edit to those files after this point stops execution** and requires a change
  request, an impact assessment and a new baseline id.
- Approved behaviour includes the seller-controlled contact-sharing model (Q-006, RULE-906) and the
  non-gated performance target (NFR-002).
- Implementation state: not started. Feature execution requires a separate Product Owner instruction.

## Freeze rules after approval

- `baseline_id` becomes immutable; any change to a rule, contract, schema or acceptance criterion requires
  a change request, impact assessment and Product Owner approval, then a new baseline id.
- The runner fingerprints `development/development-plan.json`, `AGENTS.md` and every file under
  `specifications/`; editing any of them after `init` stops execution.
- The coder may not edit specifications, the plan or acceptance criteria to make a feature pass.
