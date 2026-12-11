# FEAT-008 — Orders and simulated payment

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-003 answered 2026-12-11: deterministic capture, double-entry ledger,
  fee 0, no refunds, no wallets)
- Business owner / source references: SRC-1 "Initial implementation mimics the monetary transactions (i.e.
  no payment API integration)", "product price"
- Depends on (FEAT IDs): FEAT-005, FEAT-007
- Requirement / RULE / NFR IDs: FR-801…FR-810, RULE-801…RULE-809, NFR-012, ADR-007, DB-014…DB-016

## 1. Business objective and boundaries (BA)
A winning bid or a buy-now action must become a concrete, auditable purchase with a price, a buyer, a
seller, a payment window and a completion state — using simulated money only, as the source requires.

Actors: buyer (pays, cancels before payment, confirms receipt), seller (fulfilment, reads orders), system
(expiry, auto-completion, ledger).
In scope: order creation from buy-now and auction win, payment window, simulated capture, internal ledger,
cancellation before payment, completion, order lists and detail, contact-detail exposure after payment.
Exclusions: real payment provider, refunds, payouts, invoices, shipping, tax, dispute resolution,
chargebacks, partial payments, wallets.

## 2. Functional requirements and workflows (BA)
- **FR-801** A buy-now on a fixed-price listing creates an order with origin `BUY_NOW` and the listing price.
- **FR-802** An auction win creates an order with origin `AUCTION_WIN` and the winning amount.
- **FR-803** An order starts `AWAITING_PAYMENT` with `paymentDueAt = createdAt + 48 h`.
- **FR-804** The buyer pays through a simulated capture that always succeeds and writes ledger entries.
- **FR-805** The buyer may cancel before payment; the listing returns to `ACTIVE` (fixed price) or
  `EXPIRED` (auction).
- **FR-806** Unpaid orders expire after the payment window and the listing becomes `EXPIRED` (auction) or
  `ACTIVE` (fixed price).
- **FR-807** The buyer confirms receipt, or the order auto-completes 14 days after payment.
- **FR-808** Buyers and sellers list and read their own orders; unrelated users receive `404`.
- **FR-809** Counterparty email and phone are returned only when the order is `PAID` or `COMPLETED`.
- **FR-810** Payment and order creation require `Idempotency-Key`; replays return the original response.

Flows: buy-now → order → pay → PAID → confirm → COMPLETED. Auction close → order → same flow.
Failure: already sold → `409`; self-purchase → `403`; payment after window → `409`; unrelated order read →
`404`.

## 3. Business rules and edge cases (BA)
RULE-801 (origin), RULE-802 (one order per listing), RULE-803 (payment window), RULE-804 (simulated
payment and ledger), RULE-805 (no self-purchase), RULE-806 (price composition, fee 0), RULE-807
(completion), RULE-808 (cancellation), RULE-809 (ledger immutability).

Edge cases: paying an already paid order returns the original success (idempotent) rather than an error;
paying after expiry returns `409 MARKETPLACE_PAYMENT_WINDOW_CLOSED`; cancelling a paid order is not
supported (`409 MARKETPLACE_INVALID_STATE_TRANSITION`) and is recorded as a policy gap in Q-003; a seller
suspended after payment still has the order visible to the buyer and admin; ledger entries are unique per
(order, account, direction) so a retry cannot duplicate them; auto-completion running twice sets
`completedAt` once.

## 4. Acceptance criteria (BA)
- **AC-090** Buy-now on an active fixed-price listing creates one `AWAITING_PAYMENT` order with
  `itemPrice` equal to the listing price, `fee` 0, `total` equal to `itemPrice`, and `paymentDueAt` 48 h
  after creation; the listing becomes `SOLD`.
- **AC-091** Paying an `AWAITING_PAYMENT` order returns `PAID`, writes one `CAPTURED` payment with
  `provider=SIMULATED`, and writes ledger entries whose amounts sum to zero for that order.
- **AC-092** Replaying the payment request with the same `Idempotency-Key` returns the original response and
  creates no second payment row or ledger entries.
- **AC-093** The seller attempting buy-now or payment on their own listing receives `403
  MARKETPLACE_SELF_PURCHASE`.
- **AC-094** Paying after `paymentDueAt` returns `409 MARKETPLACE_PAYMENT_WINDOW_CLOSED` and leaves the order
  unpaid.
- **AC-095** An unpaid order past its window is transitioned to `EXPIRED` by the job exactly once, and the
  listing becomes `ACTIVE` (fixed price) or `EXPIRED` (auction).
- **AC-096** A buyer cancelling before payment returns `CANCELLED`, and the listing returns to `ACTIVE`
  (fixed price) or `EXPIRED` (auction); cancelling a paid order returns `409`.
- **AC-097** Confirming receipt returns `COMPLETED` with `completedAt`; a second confirmation is idempotent;
  auto-completion 14 days after payment produces the same state.
- **AC-098** A buyer sees only their purchases and a seller only their sales; an unrelated user receives
  `404`; `counterpartyContact` is `null` before payment and populated after payment.

## 5. Architecture and interface contracts (Architect)
Components: `trading.api` (`OrderController`), `trading.application` (`CreateOrder`, `PayOrder`,
`CancelOrder`, `ConfirmReceipt`, `ExpireOrders`, `AutoCompleteOrders`), `trading.domain` (`Order`,
`Payment`, `Ledger`, `PaymentGateway` port), `trading.infrastructure` (`SimulatedGateway`, repositories,
scheduler). Contracts: `contracts/api-v1.md` §9. Trust boundary: only the buyer pays; only participants read.
Failure behaviour: any failure rolls back order, payment and ledger together. ADR-007.

## 6. Persistence and migration (Database Expert)
`V007__orders_payments.sql`: `marketplace_order` (DB-014, unique listing, party and total checks),
`payment` (DB-015, partial unique `CAPTURED` per order), `ledger_entry` (DB-016, unique per account and
direction, append-only triggers). Indexes for buyer/seller lists, expiry and completion jobs.
Transaction: capture writes payment, order state, listing state and ledger atomically.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/trading/**`,
`backend/src/main/resources/db/migration/V007__orders_payments.sql`,
`frontend/src/features/orders/{OrdersPage.tsx,OrderDetailPage.tsx,PaymentPanel.tsx}`.
Steps: order aggregate with transitions returning `Result`; payment port and simulated gateway; ledger
writer with balance assertion; idempotency integration; expiry and auto-complete jobs; contact-detail
projection gated by status; controllers; frontend order list and detail with simulated-payment labelling;
tests tagged `feature-008`.
Discretion: provider reference format, ledger description field, UI payment confirmation copy.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-801 | AC-090 | buy-now fixed price | order fields, listing SOLD |
| TEST-802 | AC-091 | pay order | PAID, ledger sums to zero |
| TEST-803 | AC-092 | replay payment key | same response, one payment |
| TEST-804 | AC-093 | seller buys own listing | 403 |
| TEST-805 | AC-094 | pay after due date | 409 |
| TEST-806 | AC-095 | expire job twice | EXPIRED once, listing state |
| TEST-807 | AC-096 | cancel before/after payment | CANCELLED / 409 |
| TEST-808 | AC-097 | confirm twice; auto-complete | COMPLETED idempotent |
| TEST-809 | AC-098 | order visibility and contact gating | scoped reads, contact null before PAID |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-008`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/orders`;
`backend-regression` = `mvn -B -f backend/pom.xml test -Dgroups=regression`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-090…AC-098 verified; checks pass; ledger balance test passes; no blocker/major findings; UI labels money
as simulated; no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-003 answered 2026-12-11**: deterministic internal capture that always succeeds, double-entry ledger,
fee 0, no refunds, no wallets. Consequences: AC-091/AC-092/AC-094/AC-096 stand as written; a paid order
cannot be cancelled by either party in baseline 1 (no refunds), which is the accepted POC behaviour; the
`payment` table keeps only `CAPTURED`/`FAILED` states. Assumptions A-05…A-08 confirmed. Review:
same-session QA pass, not independent.
