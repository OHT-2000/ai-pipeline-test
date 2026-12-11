# Proposed assumptions (A-01 … A-13)

Defaults proposed by the BA/Architect passes where `SRC-1` is silent. None is an explicit Product Owner
statement; approving `baseline-1` confirms them unless overridden. Assumptions whose substance is entailed
by a Product Owner answer are marked "covered by Q-xxx".

| ID | Assumption | Affected features | Status | Risk if wrong |
|---|---|---|---|---|
| A-01 | Single currency `EUR`, single locale `en`, single region. | 001, 005, 006, 008 | pending baseline approval | Model and UI changes; low effort |
| A-02 | No branding defined; UI uses the neutral name "Marketplace". | 002, 011 | pending baseline approval | Cosmetic |
| A-03 | Flat, admin-managed categories seeded with Electronics, Fashion, Home & Garden, Collectibles, Other. | 005, 006 | pending baseline approval | Data reseed only |
| A-04 | Condition values `NEW, LIKE_NEW, GOOD, FAIR, FOR_PARTS`. | 005, 006 | pending baseline approval | Enum change |
| A-05 | Shipping and tax out of scope; order total equals item price. | 008 | covered by Q-003 | Schema/UI change |
| A-06 | Platform fee 0 %; order carries a fee field fixed to 0. | 008, 013 | covered by Q-003 | Pricing/ledger change |
| A-07 | Buyer confirms receipt; automatic completion after 14 days. | 008 | covered by Q-003 | Lifecycle change |
| A-08 | Payment window 48 hours; unpaid orders expire without a second-chance offer. | 008 | covered by Q-003 | Lifecycle change |
| A-09 | Auction: duration 1 hour–30 days, optional reserve, optional buy-now, minimum increment, no anti-sniping extension, bids final. | 005, 007 | seller choice covered by Q-001; sub-parameters pending baseline approval | Core mechanic change |
| A-10 | Email delivery stubbed (logging adapter); no verification email. | 003, 013 | covered by Q-007 | Trust/abuse impact |
| A-11 | Images use an S3-compatible object store (MinIO locally) with short-lived pre-signed URLs; limits per RULE-510. | 005, 011 | pending baseline approval | Storage/deployment change |
| A-12 | Post-moderation: listings publish immediately, moderators act on reports. | 005, 010 | covered by Q-004 | Workflow change |
| A-13 | Contact sharing is an **account-level** consent (`contactSharingEnabled`, default off, revocable, audited). Per-listing granularity is out of baseline 1 (Q-015). | 003, 006, 009, 013 | derived from Q-006 | Per-listing control would need a listing column and UI |

## Confirmation record

| Assumption | Decision | Date | Evidence |
|---|---|---|---|
| A-05…A-08, A-10, A-12 | covered by Product Owner answers Q-003, Q-007, Q-004 | 2026-12-11 | `open-questions.md` resolution log |
| A-09 (mode selection) | covered by Product Owner answer Q-001 | 2026-12-11 | `open-questions.md` resolution log |
| A-01…A-04, A-09 (sub-parameters), A-11, A-13 | pending | — | Confirmed by approving `baseline-1`, unless overridden |
