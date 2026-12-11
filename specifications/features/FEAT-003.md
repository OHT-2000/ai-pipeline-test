# FEAT-003 — Identity: registration, login, logout and session security

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (Q-007 answered 2026-12-11: email + password only; email verification and
  admin MFA deferred to a later change request)
- Business owner / source references: SRC-1 "login, logout, authentication and authorization",
  "personal data security in accordance of EU GDPR"
- Depends on (FEAT IDs): FEAT-001
- Requirement / RULE / NFR IDs: FR-301…FR-312, RULE-301…RULE-309, RULE-906, NFR-001, NFR-013, ADR-004,
  DB-001…DB-006

## 1. Business objective and boundaries (BA)
People must be able to create an account, sign in, stay signed in securely, sign out, and recover access.
Identity is the prerequisite for selling, bidding, buying, messaging, moderation and privacy rights.

Actors: visitor (register/login/reset), user (profile, password), system (lockout, token rotation).
In scope: email/password registration, login, refresh, logout, password reset request/confirm, profile
read/update, password change, consent capture, account status gating, lockout, rate limits.
Exclusions: email verification and MFA (Q-007), social login, SSO, organisation accounts, account
migration, marketing emails.

## 2. Functional requirements and workflows (BA)
- **FR-301** A visitor registers with email, password, display name, mandatory terms/privacy acceptance and
  optional marketing consent; the response returns the user and an access token and sets a refresh cookie.
- **FR-302** Registration rejects an existing email with `409 MARKETPLACE_EMAIL_TAKEN` and stores nothing.
- **FR-303** Login validates credentials, applies lockout rules and issues a new token family.
- **FR-304** Refresh rotates the refresh token and returns a new access token.
- **FR-305** Logout revokes the presented token family and clears the cookie; it always returns `204`.
- **FR-306** Password reset request always returns `202` with an identical body; a valid token lets the
  user set a new password, which revokes all sessions.
- **FR-307** An authenticated user can read and update display name, phone, city and the
  **contact-sharing** setting (default off).
- **FR-308** An authenticated user can change the password by supplying the current one; all sessions are
  revoked afterwards.
- **FR-309** Suspended, pending-deletion and deleted accounts are gated per RULE-309.
- **FR-310** Authentication endpoints are rate limited per RULE-106.
- **FR-311** Consent is recorded with document version and timestamp for terms, privacy, marketing and
  contact sharing.
- **FR-312** Enabling contact sharing publishes the seller's email and phone on their active listings;
  disabling it removes them on the next request (RULE-906).

Flows: register → consent rows + account + tokens; login → lockout check → tokens; refresh → rotate or
revoke family on reuse; reset → token issued (logged, not emailed) → confirm → new password.

## 3. Business rules and edge cases (BA)
RULE-301…RULE-309 apply directly. Edge cases: email with different case is the same account; password
equal to the email local part is rejected; 5 failures within 15 min lock for 15 min even if the next
password is correct; refresh token reuse revokes the family and forces re-login on all devices; deleting a
password never leaves an `ACTIVE` account without credentials; a suspended user's refresh attempt returns
`403 MARKETPLACE_ACCOUNT_SUSPENDED` and revokes the token. Contact sharing can only be enabled by the
account owner and is never enabled implicitly by registration, listing publication or an order; enabling
sharing without a phone number is allowed (email only); a suspended or erased account exposes no contact
details regardless of the flag.

## 4. Acceptance criteria (BA)
- **AC-020** Registration with a unique email and a compliant password returns `201`, creates an `ACTIVE`
  account, and stores only an Argon2id hash (no plaintext in the database).
- **AC-021** Registration with an existing email in different case returns `409 MARKETPLACE_EMAIL_TAKEN`
  and creates no second account.
- **AC-022** Registration with a password shorter than 12 characters or missing character classes returns
  `400 MARKETPLACE_WEAK_PASSWORD` with a field error and creates no account.
- **AC-023** Login with valid credentials returns an access token with a 15-minute expiry and sets a
  refresh cookie with `HttpOnly`, `Secure`, `SameSite=Lax` and `Path=/api/v1/auth`.
- **AC-024** Five failed logins within 15 minutes cause the next attempt to return `423
  MARKETPLACE_ACCOUNT_LOCKED` even with the correct password.
- **AC-025** Refresh rotates the token; replaying a consumed refresh token returns `401
  MARKETPLACE_INVALID_REFRESH_TOKEN` and revokes every token in the family.
- **AC-026** Logout returns `204`, revokes the token family, and a subsequent refresh returns `401`.
- **AC-027** Password reset for an unknown email returns the same `202` body as for a known email, and a
  successful confirm revokes all existing sessions.
- **AC-028** Enabling contact sharing through `PATCH /api/v1/me` returns `200`, records a `CONTACT_SHARING`
  consent row with a timestamp, writes an audit entry, and makes the seller's email and phone appear in the
  public listing detail of their active listings; disabling it removes both fields from the next response.
  There is no endpoint that enables sharing for another account.

## 5. Architecture and interface contracts (Architect)
Components: `identity.api` (`AuthController`, `ProfileController`), `identity.application`
(`RegisterUser`, `LoginUser`, `RefreshSession`, `LogoutUser`, `RequestPasswordReset`,
`ConfirmPasswordReset`, `ChangePassword`, `UpdateProfile`), `identity.domain` (`Account`, `Session`,
`Consent`, `PasswordPolicy`, `ContactSharing`, plus a `SetContactSharing` use case),
`identity.infrastructure` (JPA adapters, Argon2 encoder, JWT issuer, mail stub). Contracts:
`contracts/api-v1.md` §3. Trust boundary: credentials cross the boundary only over TLS; tokens are never
logged; only the owner can change their own sharing consent. Failure behaviour: mail stub logs instead of
sending (A-10). ADR-004.

## 6. Persistence and migration (Database Expert)
`V002__identity.sql`: `app_user` (DB-001), `refresh_token` (DB-003), `consent_record` (DB-004),
`password_reset_token` (DB-005), `login_attempt` (DB-006). Unique `email`, unique `token_hash`, index
`(email_hash, attempted_at DESC)` for lockout, partial index on active refresh tokens by user.
Anonymization columns exist from the start (RULE-1303). No backfill.

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/identity/**`,
`backend/src/main/resources/db/migration/V002__identity.sql`,
`frontend/src/features/auth/{LoginPage.tsx,RegisterPage.tsx,ForgotPasswordPage.tsx,ResetPasswordPage.tsx}`,
`frontend/src/features/account/ProfilePage.tsx`.
Steps: account aggregate and password policy; Argon2 encoder; JWT issuer/validator; refresh rotation with
family tracking; lockout counter from `login_attempt`; consent writer; reset token; controllers; frontend
forms with Zod schemas; tests tagged `feature-003`.
Discretion: exact Argon2 parameter object, cookie name constant, token `jti` generation.
Local POC note (Q-009): the refresh cookie is `Secure` by default; a `COOKIE_SECURE=false` setting is allowed
**only** in the `local` profile so the POC also works when opened over plain HTTP on a non-localhost host.
`SameSite=Lax` and `HttpOnly` are never configurable.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-301 | AC-020 | register valid user | 201, hash stored |
| TEST-302 | AC-021 | register same email different case | 409, one row |
| TEST-303 | AC-022 | short password | 400, no row |
| TEST-304 | AC-023 | login | token TTL 900 s, cookie flags |
| TEST-305 | AC-024 | 5 failures then correct password | 423 |
| TEST-306 | AC-025 | replay consumed refresh | 401 + family revoked |
| TEST-307 | AC-026 | logout then refresh | 204 then 401 |
| TEST-308 | AC-027 | reset unknown vs known email | identical 202; sessions revoked |
| TEST-309 | AC-028 | enable then disable sharing | consent + audit rows; contact appears then disappears |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-003`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/auth`;
`frontend-typecheck` = `npm --prefix frontend run typecheck`.
Prerequisites: JDK 21, Maven, Docker (Testcontainers), Node 20+.

## 9. Definition of done
AC-020…AC-028 verified; checks pass; no blocker/major findings; no secrets in code; contact sharing is
opt-in and audited; no spec/plan edits.

## 10. Open questions and review status (PM)
**Q-007 answered 2026-12-11**: email + password only; email verification and admin MFA are deferred. If
verification is added later, registration needs a `PENDING_VERIFICATION` state, a token table and a mail
flow (change request). **Q-006 answered**: contact sharing is an account-level consent implemented here and
consumed by FEAT-006/FEAT-009. Assumptions A-10 (stub mailer) and A-13 (account-level granularity) apply.
Review: same-session QA pass, not independent.
