# Open questions and decisions

Baseline `baseline-1`, revision r2. Owner of business decisions: Product Owner.
Status legend: `open` (no answer), `answered` (decision recorded), `deferred` (explicitly postponed).

## Decisions taken by the Product Owner (2026-12-11)

| ID | Question | Decision | Affected | Status |
|---|---|---|---|---|
| Q-001 | What selling model must baseline 1 support? | **The seller chooses per listing: auction or fixed price.** Auction sub-parameters (optional reserve, optional buy-now, minimum increment, 1 h–30 days, no auto-extension, bids final) remain as proposed defaults A-09 and are covered by baseline approval unless overridden. | FEAT-005, FEAT-007, FEAT-008 | answered |
| Q-002 | What may an anonymous buyer do? | **Browse and view detail only.** An account is required to bid, buy or contact a seller. | FEAT-006, FEAT-007, FEAT-008, FEAT-009 | answered |
| Q-003 | What does "mimics the monetary transactions" mean, and are fees charged? | **Deterministic internal capture that always succeeds, double-entry ledger, fee 0, no refunds, no wallets.** | FEAT-008, FEAT-013 | answered |
| Q-004 | Which moderation model applies? | **Post-moderation**: listings publish immediately, moderators act on reports, hide/restore listings and suspend users. | FEAT-005, FEAT-010 | answered |
| Q-005 | What retention periods and erasure semantics apply under GDPR? | **30-day grace then anonymize; financial records pseudonymized for 6 years; logs 90 days; audit 24 months.** | FEAT-013, FEAT-012, FEAT-008 | answered |
| Q-006 | How are seller contact details exposed? | **Email and phone are visible, but only when the seller agrees to share contact data.** Sharing is an explicit seller consent, revocable, and never implied by publishing a listing. | FEAT-003, FEAT-006, FEAT-009, FEAT-013 | answered |
| Q-007 | What authentication assurance is required in baseline 1? | **Email + password only**; email verification and admin MFA are deferred. | FEAT-003, FEAT-007 | answered |
| Q-008 | What is the banner module's scope and measurement? | **Admin CRUD, 3 slots, scheduling, aggregated impressions/clicks, no cookies or identifiers.** | FEAT-011, FEAT-012 | answered |
| Q-009 | Which environment runs the approved checks? | **This is a development POC. The code is pulled into a local environment and run there**, so checks execute on the developer's machine with JDK 21, Maven, Docker and Node. Production operational NFRs (backup/RPO/RTO, HA, TLS termination) are out of POC scope. | all features | answered |

## Consequence of Q-006 on the specification

Q-006 was answered differently from the recommendation. The contact model is therefore revised in
revision r2:

- A seller controls sharing through an explicit consent on their profile (`contactSharingEnabled`, default
  **off**, revocable at any time, recorded in `consent_record` as `CONTACT_SHARING` with a timestamp).
- When sharing is **on**, the public listing detail returns the seller's email and phone to any visitor,
  because that is what the seller agreed to.
- When sharing is **off**, only display name and city are exposed, and buyers use inquiry threads.
- After an order reaches `PAID`, the counterparty always sees the other party's email and phone for
  fulfilment, independent of the public sharing consent.
- Inquiry threads never echo contact details; they remain the private channel.

See RULE-602, RULE-902, RULE-906, RULE-1301, FEAT-003 (AC-028), FEAT-006 (AC-067) and FEAT-009 (AC-106).

## Non-blocking clarifications

| ID | Question | Current treatment | Status |
|---|---|---|---|
| Q-010 | Is a legal entity/address/imprint required on the site? | Not in scope for the POC; no footer legal page specified | open (non-blocking) |
| Q-011 | Are professional sellers (company accounts) required? | Single account type for private and professional sellers | open (non-blocking) |
| Q-012 | Should auctions support proxy/automatic bidding? | Not in baseline 1 | open (non-blocking) |
| Q-013 | Is a seller rating/reputation signal required? | Excluded (EXC-03) | open (non-blocking) |
| Q-014 | Which observability backend (Prometheus/Grafana) is available? | Metrics exposed in Prometheus format; no backend configured for the POC | open (non-blocking) |
| Q-015 | Is contact sharing per account or per listing? | Per account for baseline 1 (A-13); per-listing granularity can be added without a schema rewrite | open (non-blocking) |

## Resolution log

| Date | Question | Decision owner | Decision | Artifacts revised |
|---|---|---|---|---|
| 2026-12-11 | Q-001…Q-009 | Product Owner | as recorded in the table above | `business-rules.md` (RULE-602, RULE-902, RULE-906, RULE-1301), `business-specification.md` §2–4, §8, `domain-model.md` §2.1–2.3, `database.md`, `database/schema.sql`, `contracts/api-v1.md` §1, §3, §7, `features/FEAT-003,006,009,013`, `development/development-plan.json`, `decisions/baseline-approval.md`, `development/README.md` |

## Remaining conditions

No blocking question remains. The package still requires **Product Owner approval of baseline-1**; that
approval also confirms the proposed assumptions A-01…A-13 unless explicitly overridden.
