# FEAT-006 — Public catalog, search and listing detail (anonymous)

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-002 and Q-006 answered 2026-12-11)
- Business owner / source references: SRC-1 "buyer can be anonymous or logged in", "product description",
  "product price"
- Depends on (FEAT IDs): FEAT-005
- Requirement / RULE / NFR IDs: FR-601…FR-608, RULE-601…RULE-605, RULE-602, RULE-906, NFR-001, NFR-002,
  NFR-009, DB-001, DB-008, DB-012, DB-013

## 1. Business objective and boundaries (BA)
Most visitors arrive without an account. They must be able to browse, search, compare and inspect listings
without registering, while never seeing drafts, suspended content or other users' personal data.

Actors: visitor (anonymous), user (same view plus action flags). In scope: listing cards, keyword search,
filters, sorting, pagination, listing detail with image gallery, public bid history, derived auction state,
banner and category reference data used by the catalog page.
Exclusions: bidding and buying actions (FEAT-007/008), saved searches, recommendations, SEO sitemaps,
price-history charts, seller profile pages.

## 2. Functional requirements and workflows (BA)
- **FR-601** Anonymous visitors list `ACTIVE` listings paginated by 20 (max 100).
- **FR-602** Visitors search by keyword over title and description with the semantics of RULE-604.
- **FR-603** Visitors filter by category, sale mode and price range, and sort by newest, ending soon, price
  ascending or descending.
- **FR-604** Visitors open a listing detail with description, condition, category, images and a seller
  summary: display name and city always, email and phone only when the seller enabled contact sharing
  (RULE-902, RULE-906).
- **FR-605** Auction details show current high bid (or start price), bid count, `endsAt`, server-computed
  remaining time and reserve-met state without exposing the reserve amount.
- **FR-606** Sold and expired listings remain reachable by direct link with their final state and price, and
  are excluded from default search results.
- **FR-607** Detail responses include `canBid` and `canBuyNow` flags computed for the caller (both `false`
  for anonymous visitors and for the seller's own listing).
- **FR-608** When the seller enabled contact sharing, the seller summary contains `email` and `phone`;
  otherwise `contact` is `null` and the detail page offers an "ask the seller" action that requires an
  account (Q-002).

Flows: browse → filter/sort → open detail → (anonymous) prompt to log in for actions. Failure: hidden or
unknown listing → `404 MARKETPLACE_NOT_FOUND`; invalid filter → `400 MARKETPLACE_INVALID_FILTER`.

## 3. Business rules and edge cases (BA)
RULE-601 (visibility), RULE-602 (anonymous data exposure), RULE-603 (pagination), RULE-604 (search),
RULE-605 (auction display), RULE-906 (contact-sharing consent). Edge cases: a listing suspended between search and detail returns 404 on
detail; a search query of one character is treated as no keyword; price filters use minor units and reject
negative values; sorting is stable with a tiebreaker id; `timeRemainingSeconds` never goes negative
(clamped to 0); an auction closing during pagination may appear on two pages — accepted.

## 4. Acceptance criteria (BA)
- **AC-060** An anonymous request to the catalog returns only `ACTIVE` listings, with drafts, suspended and
  archived listings absent even when they match the query.
- **AC-061** A keyword query matches title and description case-insensitively; a one-character query
  returns the unfiltered browse page rather than an error.
- **AC-062** Filters for category, sale mode and price range combine with AND semantics, and an invalid
  filter value returns `400 MARKETPLACE_INVALID_FILTER`.
- **AC-063** Pagination returns `page`, `size`, `totalElements`, `totalPages` and never more than 100 items;
  requesting `size=500` is capped or rejected with `400`.
- **AC-064** Listing detail for an anonymous visitor contains no email or phone when the seller has not
  enabled contact sharing, contains no moderation data for any user, and has `canBid`/`canBuyNow` `false`.
- **AC-065** Auction detail exposes the reserve-met flag but never the reserve amount, and
  `timeRemainingSeconds` is 0 after the end time.
- **AC-066** A `SOLD` or `EXPIRED` listing is absent from default catalog results but reachable by direct
  link with its final state and price.
- **AC-067** When the seller enables contact sharing, an anonymous listing detail returns `seller.contact`
  with email and phone; when the seller disables it, the next response returns `seller.contact = null`
  within 60 seconds; a suspended seller's listings never expose contact details even if the flag is set.

## 5. Architecture and interface contracts (Architect)
Components: `catalog.api` (`CatalogController`), `catalog.application` (`SearchListings`, `GetListingDetail`,
`GetBidHistory`), `catalog.domain` (read projections), `catalog.infrastructure` (query repository using
full-text search and projections). Read-only module; no writes. Contracts: `contracts/api-v1.md` §7.
Trust boundary: public read; no personal data in projections. ADR-002 (FTS index), NFR-002 (query budgets).

## 6. Persistence and migration (Database Expert)
`V005__catalog_search.sql`: generated `listing.search_vector` (`tsvector`), GIN index, partial indexes for
`status='ACTIVE'` newest and category, `auction (status, ends_at)` for "ending soon". Read-only queries;
no schema change to existing columns. Query plan reviewed for the proposed 50 000-listing volume.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/catalog/**`,
`backend/src/main/resources/db/migration/V005__catalog_search.sql`,
`frontend/src/features/catalog/{CatalogPage.tsx,ListingCard.tsx,SearchFilters.tsx,ListingDetailPage.tsx}`.
Steps: projection records; repository with criteria and FTS ranking; sort mapping; detail assembly with
auction state and caller flags; public bid history projection with masked display names; frontend grid with
filters in the URL query string; skeleton and empty states; tests tagged `feature-006`.
Discretion: ranking weights, filter UI layout, image gallery behaviour.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-601 | AC-060 | catalog with mixed statuses | only ACTIVE |
| TEST-602 | AC-061 | query "cam", "c" | matches / browse |
| TEST-603 | AC-062 | combined filters, bad filter | AND results / 400 |
| TEST-604 | AC-063 | size=500 | capped or 400, totals correct |
| TEST-605 | AC-064 | anonymous detail | no PII, flags false |
| TEST-606 | AC-065 | auction detail | reserveMet flag, no amount, 0 remaining |
| TEST-607 | AC-066 | sold listing | hidden in list, visible by id |
| TEST-608 | AC-067 | toggle sharing; suspend seller | contact present then null; never for suspended |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-006`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/catalog`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-060…AC-067 verified; checks pass; no blocker/major findings; query timings recorded in the test log (not
claimed as NFR-002 compliance without a load test); no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-002 answered 2026-12-11**: anonymous visitors browse and view detail only; bidding, buying and
contacting require an account, so `canBid`/`canBuyNow` are `false` for anonymous callers and the
"ask the seller" action redirects to login. **Q-006 answered**: seller contact details appear only when the
seller consented (AC-067). Review: same-session QA pass, not independent.
