# Handoff and provenance log — baseline-1 (SPECIFY phase)

## Provenance statement

No delegation tool (subagent invocation) was exposed in this session. Only the repository's role
**skills** were available. The named file-based agents in `.agents/agents/` (`business-analyst`,
`solution-architect`, `database-expert`, `tech-lead`, `qa-reviewer`) could therefore not be invoked as
independent agents. AGENTS.md requires this to be reported rather than hidden.

Consequently every stage below is a **same-session role pass** performed sequentially by one assistant,
not an independent review. The QA verdict in `development/reports/SPEC-REVIEW.md` is a self-review and
must not be treated as an independent gate. If the Product Owner requires independent review, the stages
must be re-run in separate conversations with the agents actually available, and the plan re-validated.

## Stage log

| # | Stage | From → To | Inputs | Outputs | Gate result |
|---|---|---|---|---|---|
| H-001 | Intake | PO → PM | `specifications/source/marketplace-requirements-v1.md` (SRC-1) | scope, actors, exclusions, NFRs, source traceability table | passed |
| H-002 | Business analysis | PM → BA (role pass) | SRC-1 | `business-specification.md`, `business-rules.md` (87 rules), `domain-model.md`, `decisions/assumptions.md`, `decisions/open-questions.md` | passed with 8 blocking questions |
| H-003 | Architecture | PM → Architect (role pass) | H-002 artifacts | `architecture.md`, `decisions/ADR-001…010.md`, `contracts/api-v1.md`, `contracts/error-codes.md` | passed |
| H-004 | Data design | PM → Database Expert (role pass) | H-002, H-003 | `database.md`, `database/schema.sql` (27 tables), `database/migrations.md` | passed |
| H-005 | Engineering design | PM → Tech Lead (role pass) | H-002…H-004 | 13 feature files `FEAT-001…FEAT-013`, `coding-standards.md`, checks and test mapping | passed with conditions |
| H-006 | Specification review | PM → QA (role pass) | H-002…H-005, plan | `development/reports/SPEC-REVIEW.md` | conditional |
| H-007 | Consolidation | PM | all artifacts | `development/development-plan.json`, `decisions/baseline-approval.md`, this log | validator passed; approval pending |

## Constraints carried through every stage

- Original source preserved unmodified; nothing invented is presented as a source requirement.
- No code was written, no test was executed, no check was run, no schema was applied.
- No secrets, no credentials, no personal data in any artifact.
- No push, merge or deployment was performed.
- Business policy (pricing, retention, moderation, anonymous capability) is proposed, never approved by
  the assistant.

## Validation evidence

Command: `python pipeline/runner/pipeline.py validate`
Result: `Structural validation passed: 13 features; semantic approval not verified.`
The runner does not verify semantic approval; that is the Product Owner's decision.

## Returned artifact paths

```
specifications/source/marketplace-requirements-v1.md
specifications/business-specification.md
specifications/business-rules.md
specifications/domain-model.md
specifications/architecture.md
specifications/database.md
specifications/database/schema.sql
specifications/database/migrations.md
specifications/coding-standards.md
specifications/contracts/api-v1.md
specifications/contracts/error-codes.md
specifications/decisions/ADR-001…ADR-010 (10 files)
specifications/decisions/assumptions.md
specifications/decisions/open-questions.md
specifications/decisions/baseline-approval.md
specifications/features/FEAT-001…FEAT-013 (13 files)
development/development-plan.json
development/reports/SPEC-REVIEW.md
development/reports/handoffs.md
```

## Revision r2 — Product Owner decisions applied (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-008 | Decision application | PO → PM → BA/Architect/DB/Tech Lead (same-session role passes) | Answers to Q-001…Q-009 | `open-questions.md` resolution log, `assumptions.md` (A-13 added), RULE-602/902/906/1301/1306, `domain-model.md` INV-09, `database.md` + `schema.sql` (`contact_sharing_enabled`, `CONTACT_SHARING`), `contracts/api-v1.md` (`SellerSummary.contact`), FEAT-003/005/006/007/008/009/010/011/013, `development-plan.json` (13/13 ready), `baseline-approval.md` | validator passed; approval signature pending |

Material change in this revision: **Q-006**. The seller's email and phone are now publicly visible, but
only after the seller explicitly enables contact sharing (opt-in, revocable, audited). This replaced the
earlier "contact details never public" rule in RULE-602/RULE-902, added RULE-906, added
`app_user.contact_sharing_enabled`, added the `CONTACT_SHARING` consent type, and added AC-028 (FEAT-003),
AC-067 (FEAT-006) and AC-106 (FEAT-009).

Scope clarification: **Q-009** — the deliverable is a development POC pulled to a local environment;
NFR-011 (backup/RPO/RTO) is deferred and no production deployment is in scope.

Provenance is unchanged: every stage remains a same-session role pass, not an independent agent.

## Revision r3 — performance requirement decision (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-009 | NFR-002 decision recorded | PO → PM | "NFR-002 approved", instruction not to start implementation | NFR-002 row in `business-specification.md` §6, `decisions/baseline-approval.md`, `SPEC-REVIEW.md` finding 2, this log | recorded; baseline still awaiting signature |

NFR-002 is now a non-gated design target for the POC: no performance check is added, and no acceptance
criterion claims compliance. The Product Owner explicitly instructed that implementation must not start;
no `pipeline.py init` was run, no state file was created and no code was written.

## DEVELOP started — FEAT-001 delivered in native checkpoint mode (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-010 | Coder + reviewer (same-session role passes) | baseline-1 → FEAT-001 | `specifications/features/FEAT-001.md`, approved plan checks | 35 implementation files (`backend/`, `infra/`, `frontend/`, `.gitignore`), `development/reports/FEAT-001/{native-coder.json,native-review.json}`, check logs, `development/native-progress.json` | pass: 21 tests, static analysis clean, compose valid |

Mode: **native checkpoint** (`pipeline/native-development.md`). No coder/reviewer command adapter is
configured, so `pipeline.py run` was not used and **`development/development-state.json` was not modified**;
it still reports all 13 features as `pending`. Native progress lives in `development/native-progress.json`
and the two evidence files. Reconciling the two state stores is a deliberate, separate step.

Environment established in-session: OpenJDK 21.0.13.1, Maven 3.9.9, Docker 26.1.5 with a running daemon and
working port publishing, PostgreSQL 16 (Testcontainers). Checks executed for real; logs archived.

Reviewer verdict: **pass** with seven minor findings (R-01…R-07) and no blocker/major findings. Three
deviations need Product Owner acknowledgement (D-01 test naming, D-02 coverage gate deferred to FEAT-003,
D-03 no 415 code in the frozen catalogue). The review is same-session, not independent.

## FEAT-002 delivered — frontend shell (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-011 | Coder + reviewer (same-session role passes) | FEAT-001 → FEAT-002 | `specifications/features/FEAT-002.md` | 46 frontend files (`frontend/`), `infra/nginx.conf` runtime upstream resolution, `development/reports/FEAT-002/*`, updated `development/native-progress.json` | pass: lint, typecheck, 13 tests, build, image build, deploy smoke |

Environment: Node 24.22.3, npm 12, Vite 6.4.6, React 19, Vitest 3.2.7, MSW 2, axe-core 4.10.

Deviations requiring acknowledgement: D-04 (tests use a memory router because react-router's data router
builds `Request` objects that jsdom's AbortSignal cannot satisfy), D-05 (axe colour-contrast disabled in
jsdom), D-06 (responsive widths simulated), D-07 (login form wired ahead of FEAT-003).

Review: pass, no blocker/major, five minor findings (R-08…R-12); R-08 (nginx refusing to start when the
backend host is unresolvable) was found and fixed during the review. Review remains same-session.

`development/development-state.json` is still untouched; native progress now records FEAT-001 and FEAT-002
as done.

## FEAT-003 delivered — identity (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-012 | Coder + reviewer (same-session role passes) | FEAT-002 → FEAT-003 | `specifications/features/FEAT-003.md`, `contracts/api-v1.md` §3 | `identity/{domain,application,infrastructure,api}`, `V002__identity.sql`, 10 backend tests, 4 frontend auth tests | pass with carryover: 31 backend tests, 17 frontend tests, static clean |

Implementation: Argon2id hashes, HS256 access tokens (15 min), rotating refresh families with reuse
detection, lockout after five failures, identical password-reset acknowledgements, consent evidence,
contact sharing opt-in with audit rows.

Deviations D-08…D-11 need acknowledgement; AC-028's public listing projection carries to FEAT-006.
Review: same-session, pass with carryover, six minor findings (R-13…R-18).

## FEAT-004 delivered — RBAC and role administration (2026-12-11)

| # | Stage | From → To | Inputs | Outputs | Result |
|---|---|---|---|---|---|
| H-013 | Coder + reviewer (same-session role passes) | FEAT-003 → FEAT-004 | `specifications/features/FEAT-004.md`, `contracts/api-v1.md` §4 | `access/{application,infrastructure,api}`, `V003__access_control.sql`, 6 backend tests, 2 frontend tests | pass: full verify 37 tests, 19 frontend tests, static clean |

Roles are resolved per request from the database with a 60 s cache invalidated on write, so a grant takes
effect without a new login. Grants and revocations are audited once and are idempotent; self-changes and
last-admin demotions are refused. Deviations D-12…D-15 need acknowledgement (D-15 is environment-only).
