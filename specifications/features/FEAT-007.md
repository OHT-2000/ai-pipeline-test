# FEAT-007 — Auction bidding engine and automatic close

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-001 and Q-002 answered 2026-12-11: seller chooses the selling mode;
  bidders must be authenticated)
- Business owner / source references: SRC-1 "bidding system for products", "buyer can be anonymous or
  logged in"
- Depends on (FEAT IDs): FEAT-005, FEAT-006
- Requirement / RULE / NFR IDs: FR-701…FR-712, RULE-701…RULE-710, NFR-002, NFR-012, ADR-006, DB-012, DB-013

## 1. Business objective and boundaries (BA)
Auctions create urgency and a fair, transparent price discovery mechanism. A bidder must see the current
price and place a valid bid; the platform must close the auction exactly once at the announced time and hand
the winner to the order flow.

Actors: bidder (authenticated user), seller (cannot bid), system scheduler (closes auctions).
In scope: bid placement and validation, public bid history (via FEAT-006), buy-now on auctions, automatic
close with reserve handling, winner and loser marking, order hand-off, idempotent retries, concurrency.
Exclusions: bid retraction, proxy/automatic bidding (Q-012), anti-sniping extension, second-chance offers,
reserve-price visibility, shill-bid detection, notifications (EXC-04).

## 2. Functional requirements and workflows (BA)
- **FR-701** A bidder submits an amount; the platform validates eligibility, auction state and amount.
- **FR-702** The accepted bid becomes the high bid, the previous high bid becomes `OUTBID`, and the auction
  counters update atomically.
- **FR-703** A rejected bid returns the reason and the current minimum acceptable amount.
- **FR-704** A bidder may buy now when the seller offered a buy-now price and the auction is open.
- **FR-705** At `endsAt` the scheduler closes every due auction exactly once.
- **FR-706** A close with a high bid at or above the reserve creates an order for the winner and marks the
  bid `WON`; other bids become `LOST`.
- **FR-707** A close below reserve or without bids marks the auction unsold and the listing `EXPIRED`.
- **FR-708** A suspended, archived or cancelled listing closes without a winner.
- **FR-709** Bid and buy-now endpoints require an `Idempotency-Key`; replays return the original response.
- **FR-710** Bidding is rate limited per RULE-106.
- **FR-711** The scheduler records each run in `scheduled_job_run` with claimed and failed counts.
- **FR-712** Bid attempts on a hidden listing return `404 MARKETPLACE_NOT_FOUND`.

Flows: open auction → bid (validate → lock → insert → outbid previous) → repeat → close job → order.
Failure flows: too low → `409` with minimum; self-bid → `403`; closed → `409`; lost race → `409` with new
high; missing key → `400`.

## 3. Business rules and edge cases (BA)
RULE-701 (minimum bid), RULE-702 (self-bidding), RULE-703 (eligibility), RULE-704 (open window),
RULE-705 (finality), RULE-706 (winner), RULE-707 (buy-now), RULE-708 (unsold), RULE-709 (concurrency),
RULE-710 (idempotent close). Edge cases: a bid exactly at the minimum is accepted; two identical amounts
cannot coexist (unique constraint) so the loser gets `BID_OUTBID`; a bid arriving in the same second as
`endsAt` is rejected when the server clock is at or past `endsAt`; the close job running twice produces one
order; an auction whose listing was suspended mid-flight closes `CLOSED_UNSOLD`; restart after downtime
closes all overdue auctions in one run.

## 4. Acceptance criteria (BA)
- **AC-070** A first valid bid at exactly the start price returns `201`, is `ACTIVE`, and the auction reports
  `bidCount = 1` and that amount as the current high bid.
- **AC-071** A bid below current high plus minimum increment returns `409 MARKETPLACE_BID_TOO_LOW` with
  `meta.minimumAcceptableAmountMinor` equal to the minimum accepted amount, and no bid row is created.
- **AC-072** The seller bidding on their own auction returns `403 MARKETPLACE_SELF_BIDDING`.
- **AC-073** A bid at or after `endsAt` returns `409 MARKETPLACE_AUCTION_CLOSED`, even if the close job has
  not yet run.
- **AC-074** An anonymous bid request returns `401 MARKETPLACE_UNAUTHENTICATED`.
- **AC-075** Two concurrent bids for the same amount result in exactly one accepted bid, one
  `409 MARKETPLACE_BID_OUTBID`, exactly one `ACTIVE` bid and a `bidCount` equal to the number of accepted
  bids.
- **AC-076** Closing an auction whose high bid meets the reserve sets the auction `CLOSED_SOLD`, marks the
  winning bid `WON`, sets the listing `SOLD`, creates exactly one order for the winning amount, and a second
  job run creates no additional order.
- **AC-077** Closing an auction whose high bid is below the reserve sets `CLOSED_UNSOLD`, sets the listing
  `EXPIRED`, creates no order, and marks remaining bids `LOST`.
- **AC-078** Buy-now on an auction with a buy-now price creates an order at that price, closes the auction
  `CLOSED_SOLD`, and marks all existing bids `OUTBID`.
- **AC-079** Buy-now without a configured price returns `409 MARKETPLACE_BUY_NOW_UNAVAILABLE`.
- **AC-080** A bid without `Idempotency-Key` returns `400 MARKETPLACE_IDEMPOTENCY_KEY_REQUIRED`; replaying the
  same key and body returns the original response and creates no second bid.

## 5. Architecture and interface contracts (Architect)
Components: `trading.api` (`BidController`, `BuyNowController`), `trading.application` (`PlaceBid`,
`BuyNow`, `CloseDueAuctions`), `trading.domain` (`Auction`, `Bid`, `BidPolicy`), `trading.infrastructure`
(repositories with pessimistic locking, scheduler). Contracts: `contracts/api-v1.md` §8.
Trust boundary: bids are authenticated; price is server-validated. Failure behaviour: job failure is logged
and retried next tick; no partial order. ADR-006 (close scheduler), ADR-002 (unique amount index).

## 6. Persistence and migration (Database Expert)
`V006__auction.sql`: `auction` (DB-012) with window/reserve/buy-now checks, `bid` (DB-013) with
`UNIQUE (listing_id, amount_minor)`, partial unique index for one `ACTIVE` bid, immutability triggers for
amount/identity, FK `auction.current_high_bid_id`. Lock order: auction row first, then bid rows, then
listing. Close and order creation share one transaction. No backfill.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/trading/{api,application,domain,infrastructure}`,
`backend/src/main/resources/db/migration/V006__auction.sql`,
`frontend/src/features/bidding/{BidPanel.tsx,BidHistory.tsx,BuyNowButton.tsx}`.
Steps: auction aggregate with `Result`-returning `placeBid`; repository `findForUpdate`; bid insertion and
outbid update; counters; buy-now path; close job with `SKIP LOCKED` and guarded update; order creation port
(FEAT-008 implements the port); idempotency filter integration; tests tagged `feature-007`.
Discretion: scheduler batch size, logging detail, UI countdown refresh interval.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-701 | AC-070 | bid at start price | 201, counters |
| TEST-702 | AC-071 | bid one cent below minimum | 409 + meta |
| TEST-703 | AC-072 | seller bid | 403 |
| TEST-704 | AC-073 | bid after end | 409 |
| TEST-705 | AC-074 | anonymous bid | 401 |
| TEST-706 | AC-075 | concurrent equal bids | 1 accepted, 1 conflict |
| TEST-707 | AC-076 | close above reserve twice | one order, WON |
| TEST-708 | AC-077 | close below reserve | unsold, EXPIRED |
| TEST-709 | AC-078 | buy-now | order, bids OUTBID |
| TEST-710 | AC-079 | buy-now without price | 409 |
| TEST-711 | AC-080 | missing key / replay | 400 / same response |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-007`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/bidding`;
`backend-regression` = `mvn -B -f backend/pom.xml test -Dgroups=regression`.
Prerequisites: JDK 21, Maven, Docker (PostgreSQL for lock tests), Node 20+.

## 9. Definition of done
AC-070…AC-080 verified including a real-PostgreSQL concurrency test; checks pass; no blocker/major
findings; no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-001 answered 2026-12-11**: the seller chooses the selling mode per listing; reserve, buy-now,
increment, duration and bid finality remain proposed defaults A-09 confirmed by baseline approval.
**Q-002 answered 2026-12-11**: bidders must be authenticated, so AC-074 stands and anonymous visitors only
see the listing. Review: same-session QA pass, not independent.
