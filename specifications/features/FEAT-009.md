# FEAT-009 — Buyer–seller inquiry threads

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-006 answered 2026-12-11: seller email/phone visible only with the
  seller's explicit contact-sharing consent; threads remain the private channel)
- Business owner / source references: SRC-1 "contact details", "personal data security in accordance of EU
  GDPR guidelines"
- Depends on (FEAT IDs): FEAT-003, FEAT-005
- Requirement / RULE / NFR IDs: FR-901…FR-907, RULE-901…RULE-905, RULE-902, RULE-906, NFR-001, NFR-013,
  DB-017, DB-018

## 1. Business objective and boundaries (BA)
Buyers need to ask sellers questions (condition, dimensions, collection) without either party publishing
personal contact data. Threads keep conversations inside the platform, protect privacy and give moderators
evidence when something goes wrong.

Actors: buyer (opens thread, sends messages), seller (answers, closes thread), admin (audited
investigation read only). In scope: open-or-get thread, message list, send message, close thread, read
receipt timestamps, rate limiting, contact-detail gating on orders (consumed from FEAT-008).
Exclusions: attachments, push/email notifications (EXC-04), message editing or deletion, group threads,
real-time sockets, translation.

## 2. Functional requirements and workflows (BA)
- **FR-901** An authenticated buyer opens an inquiry on a listing; an existing thread is returned instead of
  a duplicate.
- **FR-902** Participants list their threads by role (buyer/seller) ordered by last activity.
- **FR-903** A participant reads a thread with its messages in chronological order.
- **FR-904** A participant sends a message of 1–2000 plain-text characters; the thread's last activity
  updates.
- **FR-905** The seller closes a thread; a closed thread rejects new messages but remains readable.
- **FR-906** A thread can be opened whether or not the seller enabled contact sharing; when sharing is
  enabled the listing already exposes email and phone (RULE-902 case 1) and the thread remains an
  alternative channel.
- **FR-907** No inquiry request or response contains an email address or phone number, even when the seller
  enabled contact sharing (RULE-902).

Flows: open thread → seller replies → buyer replies → seller closes. Failure: non-participant read →
`404`; own listing → `403`; closed thread message → `409`; invalid body → `400`; rate limit → `429`.

## 3. Business rules and edge cases (BA)
RULE-901 (one thread per listing and buyer), RULE-902 (three-case contact exposure), RULE-903 (message
content and rate limit), RULE-904 (closed thread read-only), RULE-905 (confidentiality), RULE-906 (seller
contact-sharing consent).

Edge cases: opening a thread on a sold listing is allowed while the listing is reachable; opening on a
suspended listing returns `404`; a message containing `<script>` is rejected rather than sanitised;
whitespace-only message is rejected; the seller replying first is allowed; an erased user's messages are
replaced by `[deleted]` (FEAT-013); a thread with no messages still appears in the seller's list; a seller
who enables sharing after a thread started does not retroactively add contact details to existing
messages, but the listing detail shows them immediately; a seller who disables sharing keeps existing
threads readable but their contact details disappear from the listing.

## 4. Acceptance criteria (BA)
- **AC-100** A buyer opening an inquiry on an `ACTIVE` listing receives a thread with exactly the buyer and
  the seller as participants; opening it again returns the same thread id and creates no second thread.
- **AC-101** The seller attempting to open an inquiry on their own listing receives `403
  MARKETPLACE_SELF_PURCHASE`, and no thread is created.
- **AC-102** A user who is neither buyer nor seller receives `404 MARKETPLACE_NOT_FOUND` when reading or
  writing in a thread, while both participants receive `200`.
- **AC-103** Sending a message containing HTML or longer than 2000 characters returns `400
  MARKETPLACE_INVALID_MESSAGE`; a valid message is stored with sender and timestamp and updates the thread's
  last activity.
- **AC-104** After the seller closes a thread, a new message returns `409 MARKETPLACE_THREAD_CLOSED`, and
  both participants can still read the full history.
- **AC-105** No inquiry endpoint returns an email address or phone number of either participant in any
  status, regardless of the seller's contact-sharing setting; only display name and city are exposed.
- **AC-106** A buyer can open a thread on a listing whose seller enabled contact sharing, and on one whose
  seller did not; in the first case the listing detail already contains the seller's email and phone and the
  thread response still omits them, and in the second case the detail exposes only display name and city
  and the thread is the only channel offered.

## 5. Architecture and interface contracts (Architect)
Components: `communication.api` (`InquiryController`), `communication.application` (`OpenInquiry`,
`ListInquiries`, `GetInquiry`, `SendMessage`, `CloseInquiry`), `communication.domain` (`Inquiry`, `Message`),
`communication.infrastructure` (repositories). Contracts: `contracts/api-v1.md` §10. Trust boundary:
participant-only access enforced by relationship check, not by id knowledge. Failure behaviour: message
write and thread activity update in one transaction. RULE-905 (admin read is audited).

## 6. Persistence and migration (Database Expert)
`V008__inquiries.sql`: `inquiry_thread` (DB-017, unique `(listing_id, buyer_id)`, party check),
`inquiry_message` (DB-018, body length check). Indexes for buyer/seller thread lists ordered by
`last_message_at` and for message history. No backfill. Retention: messages removed on erasure.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/communication/**`,
`backend/src/main/resources/db/migration/V008__inquiries.sql`,
`frontend/src/features/inquiries/{InquiryListPage.tsx,InquiryThreadPage.tsx,MessageComposer.tsx}`.
Steps: thread aggregate with open-or-get semantics; participant guard; message validation (trim, HTML
rejection, length); close transition; projections without personal data; controllers; frontend thread list
and composer with optimistic update disabled; tests tagged `feature-009`.
Discretion: read-receipt marking policy, pagination of long threads, polling interval.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-901 | AC-100 | open twice | same thread id |
| TEST-902 | AC-101 | seller opens on own listing | 403, no thread |
| TEST-903 | AC-102 | stranger reads/writes | 404 |
| TEST-904 | AC-103 | HTML, 2001 chars, valid | 400, 400, stored |
| TEST-905 | AC-104 | message after close | 409, history readable |
| TEST-906 | AC-105 | serialized responses with sharing on and off | no email/phone fields |
| TEST-907 | AC-106 | thread on sharing-on and sharing-off listing | thread opens; contact only on listing detail |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-009`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/inquiries`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-100…AC-106 verified; checks pass; no blocker/major findings; no contact details in any inquiry response;
no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-006 answered 2026-12-11** (different from the recommendation): seller email and phone **are** shown
publicly, but only after the seller explicitly enables contact sharing (RULE-906, FEAT-003 AC-028); the
thread remains the private channel and never echoes contact details. Consequence for this feature: the
"contact details hidden" assumption is replaced by a three-case model (AC-105, AC-106), and the seller
gains a privacy setting that is audited. Review: same-session QA pass, not independent.
