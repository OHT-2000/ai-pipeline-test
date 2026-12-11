# Business specification — Marketplace platform

- Baseline: `baseline-1` (specification package revision 2, 2026-12-11: Product Owner decisions applied)
- Status: specification complete, **not approved**. Product Owner approval pending; see
  `specifications/decisions/baseline-approval.md`.
- Source references: `SRC-1` — `specifications/source/marketplace-requirements-v1.md`
- Owner: Product Owner (business scope, rules, policy); Software PM (consolidation)
- Produced by: same-session role passes (BA → Architect → Database Expert → Tech Lead → QA review).
  Provenance and its limits are recorded in `development/reports/handoffs.md`.

## 1. Product goal

A single web marketplace where private and professional users list products for sale, browse
without an account, bid in timed auctions or buy at a fixed price, and settle through a
**simulated** payment step that records money movement without contacting a payment provider.

Success for the MVP means: a seller can publish a listing with pictures, price and description; an
anonymous visitor can browse and inspect it; a logged-in buyer can bid or buy; the winning bid or
purchase produces a recorded order and simulated payment; moderators can act on abuse; admins can
manage roles and marketing banners; the platform exposes operational and business telemetry; and
personal data handling is documented and enforceable under GDPR.

## 2. Scope

### 2.1 In scope (MVP, baseline 1)

| Area | Included |
|---|---|
| Identity | Email/password registration, login, logout, password reset, session refresh |
| Authorization | RBAC: `USER` (everyone), `MODERATOR`, `ADMIN`; every user may buy and sell |
| Selling | Draft → publish → archive listing lifecycle; title, description, price, category, condition |
| Media | Picture upload per listing (multiple images, one primary), validated type/size |
| Buying | Anonymous browsing and listing detail; authenticated bidding and purchase |
| Auctions | Timed auctions with start price, optional reserve, optional buy-now, minimum increment, automatic close |
| Money | Simulated payment, order lifecycle, internal ledger, no external payment provider |
| Contact | Buyer–seller inquiry threads; seller email/phone shown publicly **only when the seller consent to share** (Q-006) |
| Moderation | User reports, moderator hide/restore of listings, user suspension, immutable audit trail |
| Marketing | Admin-managed promotional banners with scheduling and aggregated impression/click counts |
| Telemetry | Technical metrics (latency, errors) and business counters, PII-free; admin dashboard |
| Privacy | Consent records, self-service data export, account erasure with anonymization, retention jobs |
| Frontend | Responsive React TS single-page application for visitors, buyers, sellers, moderators, admins |

### 2.2 Explicit exclusions (baseline 1)

- Real payment processing, card storage, payouts to bank accounts, refunds to a payment instrument (EXC-01).
- Shipping, delivery tracking, addresses, tax/VAT calculation, invoices (EXC-02).
- Ratings, reviews, favourites, recommendations, wishlists (EXC-03).
- Outbound email/SMS delivery: a mail port exists with a logging stub only (EXC-04).
- Multi-currency, multi-language, multi-region deployment (EXC-05).
- Native mobile apps; public third-party API; webhooks (EXC-06).
- Seller subscription plans, promoted listings, platform commission (EXC-07).
- Dispute resolution workflow beyond moderation of content and accounts (EXC-08).
- High-availability clustering; the auction scheduler runs as a single active instance (EXC-09).
- Historical/audit reporting beyond the admin dashboard and audit log query (EXC-10).

## 3. Actors and permissions

| Actor | Description | Key permissions |
|---|---|---|
| Visitor | Unauthenticated person | Browse catalog, search, view listing detail and banners, see seller contact details only when the seller consented to share them |
| User | Registered account (`USER`) | All visitor rights + bid, buy, create/manage own listings, message sellers, report listings, manage own profile and privacy requests |
| Seller | A `USER` acting on own listings | Create/edit/publish/archive own listings, answer inquiries, view own orders |
| Buyer | A `USER` acting on others' listings | Bid, buy now, pay (simulated), confirm receipt, open inquiries |
| Moderator | `USER` + `MODERATOR` | Review reports, hide/restore listings, suspend/unsuspend users, read moderation audit trail |
| Admin | `USER` + `ADMIN` | All moderator rights + grant/revoke roles, manage categories and banners, view telemetry dashboard |

Rules of combination: roles are additive; a user holds `USER` implicitly and may hold `MODERATOR`
and/or `ADMIN`. Any user may simultaneously be buyer and seller. A moderator may not moderate their
own listing or their own report (RULE-1006). `ADMIN` does not gain content-editing rights over other
sellers' listings (RULE-506).

## 4. Core workflows

### WF-1 Publish a listing (seller)
1. Seller registers/logs in.
2. Seller creates a draft: title, description, category, condition, sale mode (fixed price or auction),
   price terms.
3. Seller uploads one or more pictures; first picture is primary.
4. Seller publishes. Platform validates RULE-501…RULE-504 and makes the listing `ACTIVE` and publicly
   visible immediately (post-moderation, RULE-1001).
5. Seller may edit while `ACTIVE` (revision recorded) or archive it.

### WF-2 Buy at a fixed price (buyer)
1. Visitor opens an `ACTIVE` fixed-price listing.
2. Visitor must authenticate to buy.
3. Buyer confirms purchase → order `AWAITING_PAYMENT` with 48 h payment window.
4. Buyer completes simulated payment → order `PAID`, ledger entries recorded, listing `SOLD`.
5. Buyer confirms receipt (or 14 days elapse) → order `COMPLETED`.

### WF-3 Bid in an auction (buyer)
1. Buyer opens an `ACTIVE` auction listing showing current high bid, bid count, time remaining.
2. Buyer submits an amount meeting RULE-701.
3. Platform validates authentication, ownership, auction state and amount, then records the bid and
   marks the previous high bid `OUTBID`.
4. Buyer may buy now if the seller offered a buy-now price (RULE-707).
5. At `ends_at` the scheduler closes the auction: highest bid at or above reserve wins (RULE-706) and an
   order is created; otherwise the auction closes unsold (RULE-708).

### WF-4 Contact a seller (buyer)
1. If the seller enabled contact sharing, the listing detail already shows the seller's email and phone
   and the buyer may contact them directly (RULE-902 case 1, RULE-906).
2. Otherwise the authenticated buyer opens an inquiry thread and exchanges messages inside the platform
   (RULE-902 case 2); the seller decides whether to enable sharing at any time.
3. After the order is `PAID`, both parties see each other's contact details for fulfilment (RULE-902
   case 3).

### WF-5 Moderate abuse (moderator)
1. Any authenticated user reports a listing with a reason code.
2. Moderator reviews report and listing; may hide the listing, suspend the seller, or dismiss the report.
3. Every action is written to the immutable audit log; the seller sees the listing state and reason code.

### WF-6 Exercise privacy rights (user)
1. User downloads a copy of their data (JSON export).
2. User requests account erasure; account enters a 30-day grace period and can cancel.
3. After grace, a job anonymizes personal data while retaining pseudonymized financial records for the
   statutory period (RULE-1303, pending Q-005).

## 5. Requirements catalogue (business level)

Functional requirement IDs are owned per feature (`FR-1xx` platform, `FR-3xx` identity, `FR-4xx` RBAC,
`FR-5xx` listings, `FR-6xx` catalog, `FR-7xx` auctions, `FR-8xx` orders, `FR-9xx` inquiries,
`FR-10xx` moderation, `FR-11xx` banners, `FR-12xx` telemetry, `FR-13xx` privacy). Detailed statements
live in the feature files; the source-to-requirement traceability is in §8.

## 6. Non-functional requirements

| ID | Requirement | Measure / verification |
|---|---|---|
| NFR-001 | GDPR-compliant personal data handling: lawful basis, consent records, data-subject rights, minimization, retention, encryption in transit, pseudonymization on erasure | Privacy feature acceptance tests; data inventory in `database.md` §7 |
| NFR-002 | Performance: read APIs p95 ≤ 300 ms at 50 000 listings; catalog search p95 ≤ 500 ms; write APIs p95 ≤ 500 ms; first contentful paint of catalog ≤ 2.5 s on a 4G profile | **Approved as a non-gated design target (POC, 2026-12-11).** No performance check is part of `baseline-1`; no acceptance criterion claims compliance. A `perf` gate is a future change request |
| NFR-003 | Human-readable code: intention-revealing names, small units, no comment restating code | Code review checklist in `coding-standards.md`; enforced by review |
| NFR-004 | DRY: shared behaviour in one place, no copy-paste logic across modules | Review checklist; duplicate-code static check |
| NFR-005 | Composition over deep inheritance: interfaces + delegation; no entity or controller inheritance hierarchies | ArchUnit rule: no class deeper than 2 levels below `Object` in domain packages |
| NFR-006 | Result pattern for predictable failures; exceptions reserved for programming/infrastructure faults | ArchUnit/unit tests assert no thrown business exception; API error catalog |
| NFR-007 | Quality gates: backend build, unit+integration tests, static analysis, ≥80 % line coverage on `domain` and `application` packages; frontend lint, typecheck, unit tests | Plan checks per feature |
| NFR-008 | Observability: structured JSON logs with correlation id, Prometheus metrics, immutable audit log for privileged actions | Telemetry feature acceptance tests |
| NFR-009 | Accessibility WCAG 2.1 AA for public pages (semantic HTML, labels, focus order, contrast, alt text) | Automated axe checks in frontend tests; manual checklist |
| NFR-010 | Deployability: container images, environment-based configuration, no secrets in the repository, reproducible local stack started with one compose command | Compose file + config tests |
| NFR-011 | Recoverability: daily database backup, RPO ≤ 24 h, RTO ≤ 4 h | **Deferred — out of POC scope.** The Product Owner confirmed a development POC run locally (Q-009); the compose stack documents a `pg_dump` command but no restore drill is gated |
| NFR-012 | Data integrity: all monetary values stored as integer minor units; all timestamps UTC | Schema constraints + serialization tests |
| NFR-013 | Abuse resistance: rate limits on authentication, bidding, messaging and reporting; upload size/type limits | Feature tests with 429 responses |

## 7. Assumptions and decisions

Product Owner decisions Q-001…Q-009 are recorded in `specifications/decisions/open-questions.md` and are
reflected throughout this package (revision r2). Remaining proposed defaults that approval confirms are
listed in `specifications/decisions/assumptions.md` (A-01 … A-13). The package is **not yet approved**;
`specifications/decisions/baseline-approval.md` is the approval record.

## 8. Source coverage and traceability

| Source item (`SRC-1`) | Requirements | Features |
|---|---|---|
| "place their products on sale" | FR-501…FR-510, RULE-501…RULE-509 | FEAT-005 |
| "picture upload" | FR-506…FR-509, RULE-510…RULE-512 | FEAT-005 |
| "product description" | FR-501, RULE-501 | FEAT-005, FEAT-006 |
| "product price" | FR-502, RULE-502, RULE-601 | FEAT-005, FEAT-006 |
| "contact details" | FR-901…FR-905, RULE-902, RULE-906, FR-307 (profile + sharing consent) | FEAT-009, FEAT-006, FEAT-003 |
| "telemetry metrics" | FR-1201…FR-1206, RULE-1201…RULE-1205 | FEAT-012 |
| "login, logout, authentication and authorization" | FR-301…FR-311, FR-401…FR-405 | FEAT-003, FEAT-004 |
| "buyer can be anonymous or logged in" | FR-601…FR-607, RULE-602 | FEAT-006 (see Q-002) |
| "bidding system for products" | FR-701…FR-712, RULE-701…RULE-710 | FEAT-007 |
| "basic marketing web banner module" | FR-1101…FR-1106 | FEAT-011 |
| "RBAC … each user can be both the buyer and a seller" | FR-401…FR-406, RULE-401…RULE-405 | FEAT-004 |
| "mimics the monetary transactions (no payment API)" | FR-801…FR-810, RULE-801…RULE-809 | FEAT-008 |
| "personal data security in accordance of EU GDPR" | FR-1301…FR-1310, NFR-001 | FEAT-013 |
| "performance" | NFR-002 | All (thresholds), FEAT-006, FEAT-007 |
| "human readable code", "DRY", "composition over deep inheritance", "Result pattern" | NFR-003…NFR-006 | All; `coding-standards.md` |
| "modern JAVA / React TS / PostgreSQL" | ADR-001, ADR-002, ADR-008 | FEAT-001, FEAT-002 |

Items not stated by the source and therefore decided by this package are marked as assumptions or
open questions; they are never presented as source requirements.

## 9. Glossary

- **Listing** — a seller's offer for one product; either `FIXED_PRICE` or `AUCTION`.
- **Auction** — timed selling mode with ascending bids and an automatic close.
- **Reserve price** — minimum amount the seller accepts; bids below it cannot win.
- **Buy-now price** — optional instant-purchase price on an auction.
- **Minimum increment** — smallest allowed step above the current high bid.
- **Order** — a purchase obligation created by a buy-now action or an auction win.
- **Simulated payment** — an internal, deterministic payment step that always succeeds and writes ledger entries; no external provider.
- **Ledger entry** — immutable record of a debit or credit against an order account.
- **Inquiry** — a listing-scoped message thread between one buyer and the seller.
- **Report** — a user's abuse claim about a listing, reviewed by a moderator.
- **Moderation action** — hide/restore listing or suspend/unsuspend user, recorded immutably.
- **Banner** — an admin-managed promotional image shown in a defined slot for a time window.
- **Erasure (anonymization)** — irreversible removal of personal data while retaining pseudonymized business records.
- **Contact sharing** — the seller's explicit, revocable consent to publish their email and phone on their listings (RULE-906).
- **Grace period** — 30-day window after an erasure request during which the account can be restored.

## 10. Out-of-scope behaviours confirmed by the source

The brief requires *mimicked* monetary transactions, so no rule may depend on a real payment provider,
card data, or money leaving the system. Any implementation that introduces a real PSP contradicts
`SRC-1` and requires a change request.
