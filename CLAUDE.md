# MunServ

Community infrastructure issue tracker. Members report potholes, leaks and broken lights from a Flutter app with photos and GPS; administrators manage them in a React portal; a Kotlin backend on PostgreSQL/PostGIS serves both. Each deployment is an independent **pod**. What v1 holds, and how each part passes: `specs/requirements/v1.md`.

## Where things are
- `domain/README.md` - the vocabulary, for code, issues and UI. A term that is not there does not exist yet. Read it first.
- The card of the platform you touch: `backend/`, `web/`, `mobile/`, `database/` or `infrastructure/CLAUDE.md`.
- `specs/`: `requirements/` (stories, status), `contracts/openapi.json` (generated wire contract; guide in `contracts/api.md`), `contracts/types.md`, `architecture/decisions/` (ADRs), `features/<name>/` (spec, plan, handoffs). `archive/` is history: read it only when asked why something is the way it is.
- `.claude/skills/`: worked examples per platform, and the procedures named below. Load one when its moment comes.

## Critical rules
On every platform:
1. Immutability: `val` / `const` / `readonly`, change by copy.
2. Errors are values: sealed Result types, never exceptions for control flow.
3. Type-safe ids: a wrapper type for every entity id.
4. Feature folders: group by domain feature, not by technical layer.
5. No dead code and no TODOs: delete it, or open an issue and reference it.
6. Wire values are `snake_case`; `state` is for issues, `status` for everything else.

## Forbidden
`any` / `dynamic`; force-unwrap without a null check; business logic in controllers, widgets or components; hardcoded secrets, URLs or magic numbers; print/console debugging in committed code; wildcard imports.

## Running things
| What | Command | Where |
|---|---|---|
| Dev database | `cd infrastructure/docker && docker compose up -d` | localhost:5435 |
| Backend | `cd backend && SPRING_PROFILES_ACTIVE=local ./gradlew bootRun` | localhost:8080, Swagger at `/swagger-ui.html`; mail needs `SPRING_PROFILES_ACTIVE=local,mailpit` |
| Web | `cd web && pnpm dev` | localhost:3000, login `admin@ward42.example.com` / `admin123` |
| Mobile | `cd mobile && flutter run` | the emulator reaches the backend on 10.0.2.2:8080 |
| More accounts | `python3 scripts/dev-seed.py` | listed in `scripts/console/accounts.yaml` |
| Console, TUI | `./dashboard.sh`, `./tui.sh` | `scripts/console/README.md`; TUI keys in `README.md` |
| Remote eyeball | `scripts/eyeball-up.sh <pr>` | prints links for another machine on the LAN |

Mail, showcase stack, ports and variables: `infrastructure/CLAUDE.md`. Factory tick and its switches: `README.md`.

## Git and PRs
- Every branch starts from the latest `origin/master`: `git fetch origin && git switch -c <branch> origin/master`. Never branch from what happens to be checked out.
- Run the platform's gate before you push (commands per area, domain and design tokens too: `CONTRIBUTING.md`). Titles are conventional commits, `feat(web): ...`, with scope backend, web, mobile, db, api, infra, specs or ci.
- **A push opens the PR and arms auto-merge.** Load the `pull-request` skill before you push: it covers watching CI, the guards that hold a PR, and what to do after the merge. To stop a PR from merging, add the `hold` label in the same turn as the push.
- **Watch CI on every PR you open or push to**, with `scripts/watch-ci.sh <n>` in the background. The user does not watch it. Do not call the work done while it runs.
- Never merge a PR yourself (arming with `gh pr merge --auto --squash` is the one exception), push to `master`, force push or rewrite history. Never add `ci-edit-approved`: only the owner does, after reading the diff. Only the `reviewer` agent writes a `Reviewer verdict:` line.
- Every message that names a PR ends with its `CI:` line and its `Plan:` line (`CI: watching` while the watcher runs, `Plan: no step` when it has none).

## The plan
The Operation V1 site (https://claude.ai/artifact/3y9tTBbG7o2a7NLm8MnVut, source `specs/site/`) shows the user what is built, what comes next and what waits on them. Load the `operation-plan` skill before you start a plan step, after every merge, and when a step, an exit or anything the site says changes. Keep the site current without being asked: a stale page is a defect. Every artifact you create for this project goes into its library in the same turn.

## Who approves what
- A story that traces to an exit in `specs/requirements/v1.md` counts as approved. New scope and deleting a feature go to the user.
- The user picked the look, Signpost. `design/direction.md` records it, and only the user's word changes it. The `design-reviewer` approves each canvas against it.
- The Rome street map background, the theme colours and the logo are fixed.
- Decide technical questions yourself, with a sensible default, and say what you chose.

## When a person must act
The factory runs on the Windows PC, in WSL (`README.md`, "Factory tick"), and only when the user asks for a run: never start one or switch its schedule on yourself. One machine runs the factory at a time. Since 2027-01-01 development is moving to the user's Linux PC, in stages, each on the user's word. Until this card says that the factory or the demo has moved, run neither there, and leave no step for the user waiting on that machine. The demo runs on the Windows PC, in Ubuntu: `scripts/showcase.py start` (`infrastructure/docs/demo-vpn.md`). The PC has a desktop and a browser, and a session on it runs the checks of a merged story against a throwaway copy of the system: its own database container and Mailpit, `SPRING_PROFILES_ACTIVE=local,mailpit`, removed afterwards. Do every step you can yourself. When a step needs the user (sudo, a secret, an interactive login, a judgement), end your message with the exact commands in one fenced `bash` block, in run order, each under a one-line `#` comment. The user often reads on a phone, so prefer links on github.com and claude.ai. Give a `localhost` link only for something that runs on the PC at that moment, and say so. Plan steps, reports and Eyeball blocks follow the same rule.

## The factory
`/factory` runs delivery through the agents in `.claude/agents/`. Each builds, plans or reviews one handoff from `specs/features/<feature>/`. Opus plans, designs, investigates and reviews; Sonnet builds; Haiku keeps the books. A person's judgement goes into the handoff before the build, not into the build.
- Implementers run only where the bob-core gate holds them (`.bob/README.md`). When a hook refuses a dispatch, report the fix it names and dispatch no implementer in that session.
- Labels: `type:*`, `platform:*`, `status:*` (`triage` → `ready` → `in-progress` → `review` → `done`, or `blocked`), `priority:*`, `story:<id>`. Stories are `M*` (mobile), `W*` (web), `B*` (backend).
