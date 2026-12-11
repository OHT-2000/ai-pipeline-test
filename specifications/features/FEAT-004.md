# FEAT-004 — RBAC, roles and user administration

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (content complete; Product Owner baseline approval pending)
- Business owner / source references: SRC-1 "RBAC with roles - Admin, moderator, user each user can be
  both the buyer and a seller"
- Depends on (FEAT IDs): FEAT-003
- Requirement / RULE / NFR IDs: FR-401…FR-406, RULE-401…RULE-405, NFR-001, NFR-008, DB-002, DB-021

## 1. Business objective and boundaries (BA)
The marketplace needs privileged capabilities without giving every user administrative power. Every
account is a user (buyer and seller at once); moderators can act on abuse; admins manage roles, categories
and banners. This feature delivers the role model and its administration so later features can protect
their endpoints with a single mechanism.

Actors: user (holds `USER`), moderator (`USER` + `MODERATOR`), admin (`USER` + `ADMIN`).
In scope: role model, effective-role resolution, grant/revoke endpoints, last-admin protection,
self-change protection, audit of role changes, user administration listing.
Exclusions: per-object permissions, delegated administration, custom roles, organisation accounts,
suspension (FEAT-010).

## 2. Functional requirements and workflows (BA)
- **FR-401** Every authenticated account implicitly holds `USER`; `MODERATOR` and `ADMIN` are additive.
- **FR-402** An admin lists users with search by email/display name, filter by role and status, paginated.
- **FR-403** An admin grants `MODERATOR` or `ADMIN` to a user; the grant is idempotent.
- **FR-404** An admin revokes `MODERATOR` or `ADMIN`; revoking the last active `ADMIN` is rejected.
- **FR-405** No user may grant or revoke a role on themselves.
- **FR-406** Every grant/revoke writes an immutable audit entry with actor, target, role and correlation id.

Normal flow: admin opens user list → selects user → grants moderator → target gains moderator endpoints
without re-login. Failure flow: last admin demotion → `409 MARKETPLACE_LAST_ADMIN`; non-admin call →
`403 MARKETPLACE_FORBIDDEN`; self-change → `403 MARKETPLACE_SELF_ROLE_CHANGE`.

## 3. Business rules and edge cases (BA)
RULE-401 (role model, 60 s cache), RULE-402 (administration and last-admin), RULE-403 (capability and
ownership), RULE-404 (suspension effect, owned by FEAT-010), RULE-405 (audit). Edge cases: granting an
already-held role returns 200 without a second audit row; revoking a role the user does not hold returns
200 (idempotent); a suspended user can still receive roles but cannot use them; deleting an admin account
requires the last-admin rule to be re-checked (FEAT-013).

## 4. Acceptance criteria (BA)
- **AC-030** A newly registered user has roles `["USER"]` and receives `403 MARKETPLACE_FORBIDDEN` from
  `GET /api/v1/admin/users`.
- **AC-031** After an admin grants `MODERATOR`, the target user can call a moderator endpoint successfully
  without logging in again (within the 60 s role cache window or immediately after cache invalidation).
- **AC-032** A `MODERATOR` attempting to grant a role receives `403 MARKETPLACE_FORBIDDEN`, and no role row
  or audit entry is written.
- **AC-033** An admin attempting to revoke their own `ADMIN` role receives `403 MARKETPLACE_SELF_ROLE_CHANGE`
  and keeps the role.
- **AC-034** Revoking the only remaining `ADMIN` role returns `409 MARKETPLACE_LAST_ADMIN` and leaves the
  role intact.
- **AC-035** Each successful grant and revoke produces exactly one `audit_log` row with actor, target and
  role, and audit rows cannot be modified or deleted through the API.

## 5. Architecture and interface contracts (Architect)
Components: `access.api` (`AdminUserController`), `access.application` (`GrantRole`, `RevokeRole`,
`ListUsers`), `access.domain` (`Role`, `RoleGrant`, `LastAdminRule`), `access.infrastructure` (role
repository, role cache with invalidation on write), `platform.security` (`@PreAuthorize` helpers,
`CurrentActor`). Contracts: `contracts/api-v1.md` §4. Trust boundary: role checks are server-side only;
role claims in the JWT are informational. ADR-004 (roles resolved per request).

## 6. Persistence and migration (Database Expert)
`V003__access_control.sql`: `user_role` (DB-002) with PK `(user_id, role)`, `CHECK role IN
('MODERATOR','ADMIN')`, FK to `app_user`, `granted_by` FK. Index on `role` for admin listings. Audit rows
use `audit_log` (DB-021) from FEAT-001. No backfill; the first admin is created by an environment-seeded
bootstrap command documented in the runbook (not a migration).

## 7. Implementation design (Tech Lead)
Proposed paths: `backend/src/main/java/com/marketplace/access/**`,
`backend/src/main/resources/db/migration/V003__access_control.sql`,
`frontend/src/features/admin-users/{UserListPage.tsx,RoleEditor.tsx}`,
`frontend/src/features/moderation/` (route guard only).
Steps: role enum and grant aggregate; repository; role resolution service with cache; grant/revoke use
cases with last-admin and self-change guards; audit writer; admin controller; frontend list and role
editor; tests tagged `feature-004`.
Discretion: cache implementation (Caffeine vs. simple map), bootstrap admin mechanism.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-401 | AC-030 | new user calls admin endpoint | 403 |
| TEST-402 | AC-031 | grant then call moderator endpoint | 200 |
| TEST-403 | AC-032 | moderator grants role | 403, no rows |
| TEST-404 | AC-033 | admin revokes own admin | 403, role kept |
| TEST-405 | AC-034 | revoke last admin | 409, role kept |
| TEST-406 | AC-035 | grant/revoke then query audit | one row each, immutable |
Checks: `backend-tests` = `mvn -B -f backend/pom.xml test -Dgroups=feature-004`;
`frontend-tests` = `npm --prefix frontend run test -- --run src/features/admin-users`.
Prerequisites: JDK 21, Maven, Docker, Node 20+.

## 9. Definition of done
AC-030…AC-035 verified; checks pass; no blocker/major findings; bootstrap admin documented; no spec/plan
edits.

## 10. Open questions and review status (PM)
No blocking question. Q-007 is answered (email + password only), so FEAT-003 is ready; FEAT-004 executes
after it in plan order (priority 3 → 4). Role administration needs no change from the Q-006 decision.
Review: same-session QA pass, not independent.
