# OpenHands pipeline starter 1.1

A repository overlay adapted from the previous v1.0 package. No Cloud account has been configured. The root AGENTS.md is a template; merge it with existing repository instructions rather than overwrite them. The spec files are empty scaffolding, not approved requirements. The preferred `.agents/agents/*.md` and `.agents/skills/<name>/SKILL.md` formats follow OpenHands documentation. Cloud deployment and availability of custom subagents may differ by backend/version. Restart a conversation after adding files and verify that the named agents are actually offered by the delegation tool.

## Cloud UI setup
1. Create a test/private repository or use an authorized test branch; copy this overlay including hidden `.agents/` files. Review files before committing, merge existing instructions. Add your actual business specification under `specifications/source/`.
2. In https://app.all-hands.dev/ connect your Git provider and open a conversation on that repository and branch. Use OpenHands agent. Enable subagents if your interface/profile supports it. Verify available agent names; if absent, do not claim independent delegation.
3. Paste: `SPECIFY. Act as Software PM. Read AGENTS.md and the pipeline-software-pm and pipeline-shared-protocol skills. Use named specialist subagents; process the business documents in specifications/source/. Write the actual feature specs and dependency plan. Validate the package and stop for my approval. Do not implement yet.`
4. Review and approve the baseline explicitly, after resolving blocking business decisions. Persist the files on the authorized branch.
5. Start a new conversation on the approved branch. Paste: `DEVELOP one feature in native checkpoint mode. Read pipeline/native-development.md. Use a fresh coding-agent and independent qa-reviewer; run all approved checks; record actual evidence. Stop after one feature or blocker.` This is the interactive Cloud path; repeat with the next eligible feature. Do not run competing sessions on the same branch.

## Optional deterministic loop using SDK adapter
This is an external/local SDK execution path, NOT a Cloud API adapter. Install a mutually compatible OpenHands SDK and tools release (official SDK setup: https://docs.openhands.dev/sdk/getting-started). Use a disposable isolated workspace, no production secrets, and review the plan commands. Configure LLM_MODEL, LLM_API_KEY and optional LLM_BASE_URL via secure environment variables, never Git. From repo root:

```bash
python pipeline/runner/pipeline.py validate
# Only once after approval; do not overwrite existing state.
python pipeline/runner/pipeline.py init
python pipeline/runner/pipeline.py run --coder '["python","pipeline/runner/openhands_sdk_adapter.py"]' --reviewer '["python","pipeline/runner/openhands_sdk_adapter.py"]' --max-features 1 --max-attempts 3
python pipeline/runner/pipeline.py status
```

Increase --max-features only after verifying integration. The adapter creates a fresh SDK conversation per call; coder and reviewer share the workspace and are not technically isolated from writes. Reviewer read-only behavior is instruction-based; production-grade enforcement requires permissions/sandbox separation. The SDK adapter is based on the documented Hello World API but was not tested against a live SDK or LLM account. The deterministic runner was copied from v1.0; the bundled unit tests use mock agents, not live OpenHands. Do not mix native checkpoint mode with runner state without validating and migrating evidence.

## Next: fully hosted unattended execution
OpenHands Cloud Automations supports script-based coordination of multiple conversations. A Cloud-native execution adapter needs authenticated conversation dispatch, terminal-status polling/callbacks, persistent shared Git state, and feature locks; that integration is not included or deployed here. Test the first feature interactively, then configure a script automation using the actual account capabilities and API. Never put API tokens in source. Disable automatic merging until review/CI permissions and branch protection are validated.

Official documentation:
- https://docs.openhands.dev/sdk/guides/agent-file-based
- https://docs.openhands.dev/sdk/guides/task-tool-set
- https://docs.openhands.dev/overview/skills/keyword
- https://docs.openhands.dev/openhands/usage/automations/overview
- https://docs.openhands.dev/openhands/usage/use-cases/software-factory

## Running the marketplace locally
`docker compose -f infra/docker-compose.yml up --build` starts Postgres, an S3-compatible store (moto), the backend and the frontend, and seeds 100 listings.

Two storage variables matter, and mixing them up produces a confusing browser error:

- `STORAGE_ENDPOINT` is the host the backend uses for server-side calls. Inside compose that is `http://storage:9000`.
- `STORAGE_PUBLIC_ENDPOINT` is the host written into presigned URLs, because those URLs are used by the browser. That must be `http://localhost:9000`.

Running the backend outside compose? Start the store first (`docker compose -f infra/docker-compose.yml up -d storage postgres`) and leave both variables at their defaults, which point at `http://localhost:9000`. The backend refuses to start without an endpoint rather than silently falling back to AWS S3.

The storage bucket is created on startup and given a CORS policy that allows browser uploads.

The seed creates six sellers, one per city, plus two staff accounts. All of them use the password
`Demo1234!`:

| Account | Roles | Reaches |
|---|---|---|
| `demo.admin@example.test` | `ADMIN`, `USER` | `/admin` and `/moderation` |
| `demo.moderator@example.test` | `MODERATOR`, `USER` | `/moderation` |
| `demo.marta.okafor@example.test` | `USER` | seller-side views of their listings |

These exist only while `DEMO_SEED=true`, which the compose file sets for local work. Production leaves
`app.demo.seed` at its default of `false`.

MinIO's community images are no longer published to Docker Hub, Quay, GHCR or Bitnami, so the compose file uses `motoserver/moto`. Moto holds objects in memory: restarting it empties the bucket while Postgres keeps its rows. The seeder notices and rewrites the missing tiles, but a full reset is cleaner: `docker compose -f infra/docker-compose.yml down -v` then `up --build`.
