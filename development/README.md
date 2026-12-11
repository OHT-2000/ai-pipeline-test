# Development runtime

The plan is an input specification; runtime state and reports are created by the runner. Never manually
mark work complete. Review, approve and freeze the plan before initialization; replace all placeholders.
See the distribution README for execution and adapter contract.

## Current baseline

- `baseline_id`: `baseline-1`, revision r2 — 13 features, all `ready`; Product Owner decisions Q-001…Q-009
  applied (contact sharing per Q-006, local POC scope per Q-009).
- Specification approval: **approved and frozen 2026-12-11** (`specifications/decisions/baseline-approval.md`).
- `development/development-state.json` exists and is **runner-owned**: all features are `pending` with zero
  attempts. Do not edit it by hand; use `pipeline.py status` / `pipeline.py reset`.
- Frozen inputs (do not edit without a change request): `specifications/**`,
  `development/development-plan.json`, `AGENTS.md`.

## Environment prerequisites for the approved checks

The plan's `checks[].argv` are real, project-specific commands. They require:

| Tool | Version | Used by |
|---|---|---|
| JDK | 21 | all backend checks (`mvn`) |
| Maven | 3.9+ | backend build, tests, static analysis |
| Docker daemon | any current | Testcontainers (PostgreSQL, MinIO), `docker compose config` |
| Node.js | 20+ (24 works) | frontend lint, typecheck, tests |

This Cloud sandbox has Node but **no JDK, Maven, Docker daemon or PostgreSQL**, so no check can run here.
Q-009 confirms the POC is pulled to a **local developer machine**; run the checks there (or in a CI image
with the same four tools). No check has been executed in this conversation.

## Current progress

- `FEAT-001` delivered in **native checkpoint mode**: 21 backend tests green, static analysis clean, compose valid.
- `FEAT-002` delivered: 13 frontend tests green, lint/typecheck/build clean, image builds, deep-link smoke passes.
- Evidence in `development/reports/FEAT-00{1,2}/`; native state in `development/native-progress.json`.
- `development/development-state.json` is still runner-owned and untouched (all features `pending`), because
  no coder/reviewer command adapter is configured. Do not hand-edit it; reconcile deliberately.

## Commands

```bash
python pipeline/runner/pipeline.py validate          # structural validation (safe, no state)
python pipeline/runner/pipeline.py init              # ONLY after Product Owner approval
python pipeline/runner/pipeline.py next              # show the next eligible feature
python pipeline/runner/pipeline.py status            # runner-owned state
```

`init` fingerprints `development/development-plan.json`, `AGENTS.md` and every file under
`specifications/`. Any later edit to those files stops execution until state is reconciled.

## Native checkpoint mode

If no coder/reviewer adapter is configured, follow `pipeline/native-development.md` one feature per
conversation, recording evidence in `development/reports/<FEAT-ID>/`. Do not mix native progress with
runner state without reconciliation.
