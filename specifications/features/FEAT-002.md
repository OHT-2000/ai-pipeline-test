# FEAT-002 — Frontend application shell, routing and API client

- Baseline / revision: `baseline-1` / r1
- Specification status: **ready** (content complete; Product Owner baseline approval pending)
- Business owner / source references: SRC-1 ("React TS for frontend", "human readable code")
- Depends on (FEAT IDs): none
- Requirement / RULE / NFR IDs: FR-201…FR-207, RULE-101, RULE-603, NFR-003, NFR-009, NFR-010, ADR-008

## 1. Business objective and boundaries (BA)
Every user-facing feature needs one application shell: layout, navigation, routing, authentication state
display, error presentation and a single typed API client. This feature delivers that shell so later
features add pages without inventing structure.

In scope: Vite + React + TypeScript project, router with public/protected/role-gated routes, layout with
header/footer, auth context placeholder, TanStack Query client, API client with problem+json mapping,
error boundary and toast/banner components, design tokens, accessibility baseline, test setup with MSW.

Exclusions: no business pages (catalog, listing, bidding, admin) beyond placeholders; no real
authentication logic (FEAT-003 provides the endpoints); no SSR.

## 2. Functional requirements and workflows (BA)
- **FR-201** The SPA builds to static assets and is served at `/` with deep-link fallback to `index.html`.
- **FR-202** Routes: `/` (home), `/catalog`, `/listings/:id`, `/login`, `/register`, `/sell`, `/account`,
  `/orders`, `/inquiries`, `/moderation`, `/admin`, `*` (not found). Protected routes redirect anonymous
  users to `/login` with a `returnTo` parameter.
- **FR-203** Role-gated routes (`/moderation`, `/admin`) are unreachable for users without the role and show
  a "no access" page; the server remains the enforcement point.
- **FR-204** The API client sends `Authorization: Bearer` when an access token exists, sends
  `X-Correlation-Id`, refreshes once on `401` and retries the original request, and never loops.
- **FR-205** Every `problem+json` response becomes an `ApiError { code, status, message, violations }`;
  the UI shows the message for the `code` and falls back to a generic message for unknown codes.
- **FR-206** Header shows public actions for anonymous users (Browse, Log in, Register) and account
  actions plus role-conditional links for authenticated users.
- **FR-207** An unexpected render error shows a recoverable error page, not a blank screen.

Flows: anonymous visit → home renders banner slot placeholder and catalog link; authenticated visit →
header shows account menu; expired access token → single refresh → retry; refresh fails → redirect to
login and clear client state.

## 3. Business rules and edge cases (BA)
RULE-101 (error shape), RULE-603 (pagination contract used by list pages). Edge cases: unknown route →
not-found page; `returnTo` must be a same-origin relative path (open-redirect protection); API down →
banner "service unavailable" with retry; unknown error code → generic message plus correlation id shown
for support.

## 4. Acceptance criteria (BA)
- **AC-010** `npm run build`, `npm run lint` and `npm run typecheck` succeed with no errors.
- **AC-011** An unknown route renders the not-found page with a link home and no console error.
- **AC-012** A mocked `409 MARKETPLACE_BID_TOO_LOW` response renders the mapped message and exposes the
  code and correlation id in the error detail area; an unmapped code renders the generic message.
- **AC-013** Anonymous users see Browse/Log in/Register; a user with `MODERATOR` sees the moderation link
  and not the admin link; an `ADMIN` sees both.
- **AC-014** A `401` on a data request triggers exactly one refresh call and one retry; a second `401`
  redirects to `/login` without further refresh attempts.
- **AC-015** Home and login pages pass automated axe accessibility checks with no serious or critical
  violations at 360 px and 1280 px widths.

## 5. Architecture and interface contracts (Architect)
Components: `frontend/src/app` (router, providers, layout), `frontend/src/lib/apiClient.ts`,
`frontend/src/lib/errors.ts`, `frontend/src/components` (header, footer, error boundary, banners),
`frontend/src/features/*` placeholders. Consumes `contracts/api-v1.md` §2–3 and
`contracts/error-codes.md`. Trust boundary: tokens held in memory only; refresh cookie is HttpOnly and
never read by JS. ADR-008 (React SPA).

## 6. Persistence and migration (Database Expert)
N/A — the shell stores no server data. Client-side persistence limited to non-sensitive UI preferences in
`localStorage` (e.g. last sort order); no tokens, no personal data.

## 7. Implementation design (Tech Lead)
Proposed paths: `frontend/package.json`, `vite.config.ts`, `tsconfig.json`, `eslint.config.js`,
`src/main.tsx`, `src/app/{router.tsx,providers.tsx,layout.tsx}`, `src/lib/{apiClient.ts,errors.ts}`,
`src/components/**`, `src/test/setup.ts`, `src/test/server.ts` (MSW), `infra/nginx.conf` fallback rule.
Steps: scaffold Vite; add router and layouts; implement `apiClient` with single-flight refresh; add error
boundary and toast; add design tokens; wire MSW and axe; add npm scripts `lint`, `typecheck`, `test`.
Discretion: component library composition, toast implementation, exact placeholder copy.

## 8. Test plan and gates (Tech Lead / QA)
| TEST ID | AC | Input | Expected |
|---|---|---|---|
| TEST-201 | AC-010 | run build/lint/typecheck | exit 0 |
| TEST-202 | AC-011 | navigate `/nope` | not-found page |
| TEST-203 | AC-012 | mocked 409 and unknown code | mapped/generic message |
| TEST-204 | AC-013 | render header for 3 role sets | expected links |
| TEST-205 | AC-014 | 401 then refresh 401 | one refresh, then redirect |
| TEST-206 | AC-015 | axe on home/login | no serious/critical |
Checks: `frontend-lint` = `npm --prefix frontend run lint`; `frontend-typecheck` =
`npm --prefix frontend run typecheck`; `frontend-tests` = `npm --prefix frontend run test -- --run src/app`.
Prerequisites: Node 20+ and `npm ci` (available here); no backend needed (MSW).

## 9. Definition of done
AC-010…AC-015 verified; all three checks pass; no blocker/major findings; no specification or plan edits.

## 10. Open questions and review status (PM)
No blocking question. Branding is an assumption (A-02). Review: same-session QA pass, not independent.
