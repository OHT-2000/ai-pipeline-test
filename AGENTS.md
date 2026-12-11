# OpenHands software delivery pipeline

Read `.agents/skills/shared-protocol/SKILL.md` for all pipeline work. This repository supports two explicit phases: SPECIFY and DEVELOP. Preserve existing repository guidance. Never start development merely because the user requested specifications. No destructive changes, secret disclosure, push, merge, or deploy without separate authorization.

## SPECIFY
The top-level conversation acts as Software PM. Read `.agents/skills/software-pm/SKILL.md` and the original source in `specifications/source/`. Delegate to the named file-based agents in order: business-analyst, solution-architect, database-expert (if storage), tech-lead, qa-reviewer (specification review). Require each to return concrete files, and check their contents before delegating the next stage. Resolve conflicts through the owner. If named subagents are not available, report this and ask whether same-session role passes are acceptable. Never describe a role pass as an independent agent. Consolidate complete feature documents and the plan; run `python pipeline/runner/pipeline.py validate`. The provided skeleton is not a real specification. Stop for Product Owner approval before implementation; record approval in the appropriate baseline and plan.

## DEVELOP
Use `pipeline/runner/pipeline.py` for structural validation, baseline initialization and deterministic execution. The runner's `run` command requires real coder and reviewer command adapters; see README. If running in Cloud without an adapter, follow the bounded native conversation workflow in `pipeline/native-development.md`; this does NOT update runner-owned state or claim deterministic gate enforcement. Do not mix the two modes without reconciliation. Always implement only one eligible feature at a time, run approved checks, obtain separate reviewer evidence, and stop on blockers or specification conflicts. Do not edit the approved baseline or test criteria to make a feature pass.

## Project state (update this section when the baseline changes)

- Source brief: `specifications/source/marketplace-requirements-v1.md` (SRC-1, unmodified).
- Specification package: `baseline-1` revision r2, 13 features `FEAT-001`…`FEAT-013`, all `ready`,
  100 acceptance criteria, 33 plan checks.
- Product Owner decisions Q-001…Q-009 recorded in `specifications/decisions/open-questions.md`.
  Key change: contact details are public only with the seller's explicit consent (RULE-906).
- Status: **baseline `baseline-1` approved and frozen (2026-12-11)**; runner state initialised once.
  All 13 features are `ready`; none implemented. Start only the next eligible feature when the Product
  Owner asks. Do not edit `specifications/`, this file or `development/development-plan.json` — the runner
  fingerprints them and any edit stops execution until state is reconciled.
- Deployment target: local development POC started with `docker compose up` (Q-009); no production scope.
- Environment: no JDK/Maven/Docker in the Cloud sandbox, so no check can be executed here.
- Structural validation: `python pipeline/runner/pipeline.py validate` passes; semantic approval is not
  verified by the runner.
- `development/development-state.json` must not exist until approval and `init`.
- Provenance: all specialist stages so far are same-session role passes, not independent agents
  (`development/reports/handoffs.md`).
