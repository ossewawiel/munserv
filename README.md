# MunServ

Community infrastructure issue tracker. Members report potholes, leaks and broken lights from a mobile app with photos and GPS. Administrators manage the issues in a web portal. A backend serves both.

## What it is

Each deployment is a **pod**: one independent instance with its own database. A pod serves one or more communities, split into sectors (and optionally wards).

1. A member photographs a problem and reports it from the Flutter app. The app attaches the GPS position.
2. The issue appears on the map for its sector.
3. A ground admin verifies it on site. Administrators move it through its states in the web portal.
4. The member sees each state change.

Issue types: pothole, water leak, sewage leak, broken traffic light, broken street light, illegal dumping, other. [`domain/`](domain/README.md) defines every term, its states and its code names on each platform. Read it before you read any code.

```
┌─────────────────────────────────────────┐
│                  Pod                    │
│  ┌─────────┐  ┌─────────┐  ┌─────────┐  │
│  │ Sector  │  │ Sector  │  │ Sector  │  │
│  │ Ward 42 │  │ Ward 43 │  │ Ward 44 │  │
│  └─────────┘  └─────────┘  └─────────┘  │
└─────────────────────────────────────────┘
```

## Stack

Versions come from the build files.

| Layer | Technology | Version | Source |
|---|---|---|---|
| Backend | Kotlin, Spring Boot, Hibernate Spatial, Flyway | Kotlin 2.3.21, Spring Boot 4.1.1, JDK 21, Gradle 9.7.1 | `backend/build.gradle.kts` |
| Web | React, TypeScript, MUI, React Query, Vite, Vitest | React 19.2, TypeScript 6.0, MUI 9.4, React Query 5, Vite 8, Vitest 5 | `web/package.json` |
| Mobile | Flutter, Riverpod, Freezed | Flutter 3.47.2 (CI), Dart SDK ^3.10.4, Riverpod 3.4, Freezed 4 | `mobile/pubspec.yaml`, `.github/workflows/ci.yml` |
| Database | PostgreSQL with PostGIS | PostgreSQL 18, PostGIS 3.6 (`postgis/postgis:18-3.6`) | `infrastructure/docker/docker-compose.yml` |
| Tooling | Node, pnpm | Node 24, pnpm 10 | `mise.local.toml`, CI |

Flyway migrations live in `backend/src/main/resources/db/migration/`. Photos go to a private S3 bucket. Nothing is deployed anywhere yet: see `infrastructure/CLAUDE.md`.

## Run it

Prerequisites: JDK 21, Node 24 with pnpm 10, Flutter, Docker. `mise.local.toml` pins them for [mise](https://mise.jdx.dev).

```bash
# Dev database (PostGIS 18) on localhost:5435
cd infrastructure/docker && docker compose up -d
# Backend on http://localhost:8080 (Swagger at /swagger-ui.html)
cd backend && SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
# Web portal on http://localhost:3000, login admin@ward42.example.com / admin123
cd web && pnpm install && pnpm dev
# Mobile app; the Android emulator reaches the backend on 10.0.2.2:8080 (API_HOST, API_PORT)
cd mobile && flutter pub get && flutter run
```

Extra accounts (a second member, a ground admin, a pending verification): `python3 scripts/dev-seed.py`. Mail goes to Mailpit with `SPRING_PROFILES_ACTIVE=local,mailpit`. To work on mobile without the backend, run the mock API (`cd infrastructure/mock-api && npm start`, port 3001) and `flutter run --dart-define=API_PORT=3001`.

The run commands are also in [`CLAUDE.md`](CLAUDE.md). The factory console (`./dashboard.sh`) and the operator TUI (`./tui.sh`) show services, PRs and eyeball checks.

### Operator TUI

`./tui.sh` runs in a terminal, over SSH too. It talks to the console's API (`scripts/tui/`) and shows services, logs and LAN links.

| Screen | Keys |
|---|---|
| Eyeball (`y`) | A card per check from the handoff's Eyeball block. `j`/`k` move, `p` pass, `f` fail, `n` note, `1`-`9` run a command step, `[`/`]` switch PR, `s` twice submits and labels the PR like the console |
| Phone (`p`) | Pairing wizard (Android 11+, wireless debugging) and device list. `i` build and install from the eyeball checkout (API 8080), `s` from the showcase checkout (API 8090), `o` open the app, `l` app log |
| Showcase | `u` update, `b` build, `d` start, `e` stop, `z` twice to put it back to invented data (or `python3 scripts/showcase-reset.py`; `--check` only looks). Web on :4000, API on :8090, from the worktree `../munserv-demo` |

## Repository layout

```
munserv/
├── backend/         # Kotlin + Spring Boot API, Flyway migrations
├── web/             # React admin portal
├── mobile/          # Flutter app
├── database/        # Database card (naming and migration rules)
├── infrastructure/  # Docker compose, mock API, systemd units, telemetry
├── domain/          # Ubiquitous language: the source of truth for terms
├── design/          # Tokens, component registries, design canvases
├── specs/           # Requirements, contracts, architecture, features, archive
├── scripts/         # Factory console, TUI, tick, validators, CI helpers
├── site/            # GitHub Pages landing page and dashboard
└── .claude/         # Agents, skills, hooks
```

## How the factory works

Agents in `.claude/agents/` deliver the work. `/factory` orchestrates them.

| Agent | Model | Does |
|---|---|---|
| `feature-planner` | Opus | Turns a paragraph into stories, issues, a spec and one handoff per story per platform |
| `investigator` | Opus | Takes a bug to its root cause, writes the investigation and the fix handoffs |
| `designer`, `design-reviewer` | Opus | Draw the canvas for a UI story; compare the build against it |
| `backend-implementer`, `web-implementer`, `mobile-implementer` | Sonnet | Build one handoff in an isolated worktree, tests first |
| `prover` | Opus | Writes the tests that prove a v1 exit, after someone else built it |
| `reviewer` | Opus | Gives a verdict per acceptance criterion |
| `clerk`, `syncer` | Haiku | Status tables, labels and boards; spec and issue bookkeeping after a merge |

The path of one story:

1. A story that traces to a `v1.md` exit counts as approved; a person approves the others. The `design-reviewer` approves a UI story's canvas against the look the owner picked (`design/direction.md`).
2. An implementer builds the handoff on a branch and cannot finish while its platform gate is red.
3. Pushing the branch opens a PR (`auto-pr.yml`) and arms auto-merge.
4. CI runs. The reviewer checks the PR against the handoff, and no app code merges without its approval.
5. After the merge, a Claude session on the PC runs the handoff's Eyeball block on a throwaway copy of the system (`scripts/try-copy.sh`). A server change ends there, with the label `eyeball:claude`. For a page or the app, the owner judges the screenshots. `scripts/eyeball-up.sh <pr>` still opens a PR for a person who wants to click through it.
6. GitHub squash-merges when `CI status`, `CI edit guard`, `Infra review guard` and `Baseline guard` are green. A PR that changes CI files holds until the owner reads the diff and runs `gh pr edit <n> --add-label ci-edit-approved`. A PR that changes `backend/`, `web/`, `mobile/`, the proof of an exit or the factory's own machinery holds until the `reviewer` agent approves the change. The syncer updates specs and labels.

Progress is public on the [dashboard](https://ossewawiel.github.io/munserv/dashboard/) and the [project board](https://github.com/users/ossewawiel/projects/5). The design catalogues are on [Pages](https://ossewawiel.github.io/munserv/): [Storybook](https://ossewawiel.github.io/munserv/storybook/) for web, [Widgetbook](https://ossewawiel.github.io/munserv/widgetbook/) for mobile.

### Factory tick (unattended runs)

`scripts/factory-tick.sh` builds up to two ready stories without anybody at the keyboard. **The owner decides when it runs** (since 2026-12-27): nothing starts it by itself, on Windows or on Linux, until the owner asks for the schedule. **One machine runs it at a time**: two would build the same story and each spend the day's budget. Since 2027-01-01 that is the owner's Linux PC; "Moving the factory" below has the steps for another move. Each tick:

1. Exits if another tick holds the lock. Then it applies your switches (below) and exits if `~/.config/munserv-factory/pause` exists.
2. Fast-forwards `master` in `REPO_DIR`. It stops on another branch, uncommitted tracked changes or a failed fast-forward.
3. Sums today's `total_cost_usd` in `~/.local/state/munserv-factory/ticks.jsonl`. It exits when the sum reaches `DAILY_BUDGET_USD`.
4. Checks the Claude plan (`scripts/usage_gate.py`): its 5-hour window and its week. When one is used too fast, it waits for room, or leaves the work to a later tick. It looks again before every story. See "Room in the Claude plan" below.
5. Asks the clerk on Haiku, with structured output, for up to `STORIES_PER_TICK` stories it can dispatch now. A story qualifies only when it waits on no person: it is ready, has a pending handoff, its dependencies are closed, and a UI story has its design approved.
6. Runs `claude -p "/factory story <n>"` on Sonnet for each pick, with `--max-turns 150` and `--permission-mode acceptEdits`. The budget is the smaller of `RUN_BUDGET_USD` and what is left today. `OTEL_RESOURCE_ATTRIBUTES=story.id=<n>` joins the run to the cost meter. `acceptEdits` accepts edits anywhere in the worktree except under `.claude/`, so `Edit` rules do not limit a tick. Shell commands outside the allow list are denied. The ledger's `permission_denials` joins the result's list with the denials in the run's subagent transcripts, because a background implementer's denials never reach the result. Permissions are never bypassed.
7. Appends one ledger line per Claude run, with the report's `CI:` and `Plan:` lines as its summary and any denied commands. It keeps the raw result in `~/.local/state/munserv-factory/runs/<tick>-<n>.json`, sends one `notify-send` line and comments on the pinned **Factory log** issue (#239). The comment carries each run's full report, so commands the run hands to a person reach your phone.

**Switches.** You steer the factory from any browser by opening an issue with one of these titles. The Factory page of the Operation V1 site has a button for each, which opens the form filled in.

| Title | Effect |
|---|---|
| `Switch: pause` / `Switch: resume` | Creates or removes the pause file |
| `Switch: approve #254` | Moves the story from `status:triage` to `status:ready`; takes several numbers |
| `Switch: first #254` | Labels it `priority:critical`, which the clerk picks before anything else |

The next tick applies open switches, oldest first, then answers and closes each one (`scripts/switchboard.py`). It reads only issues opened by the repo's owner, because the repo is public. When GitHub cannot be read or a switch fails, the tick stops, because a pause may be waiting there. A resume never undoes a pause made after it.

**Requirement rows.** After the fast-forward, each tick runs `scripts/render-requirements.py --check`. When a row has drifted from GitHub, it pushes a `chore/sync-requirements-<tick>` branch from a throwaway worktree, and `auto-pr.yml` opens and merges it. No Claude run is involved. It waits while such a PR is open, and a failure never stops the tick. CI checks only the rows a PR changes, so an issue closing elsewhere never turns an unrelated PR red.

**Weekly retro.** On Mondays (`RETRO_WEEKDAY`), the day's first tick runs `claude -p "/factory-retro"` on Opus before the clerk, capped at `RETRO_BUDGET_USD` ($5). It runs once a day: a `retro` line in today's ledger or a `specs/metrics/last-retro` of today skips it, and a failed retro never stops the tick. The skill (`.claude/skills/factory-retro/SKILL.md`) reads the evidence since `last-retro` through `scripts/retro-gather.py`. The evidence is reviewer and design-reviewer verdicts on merged PRs, `source:eyeball`, `source:review` and `source:smoke` issues, red CI logs, `BLOCKED:` reasons, the ledger and the cost meter. It clusters the findings and names the earliest check that missed each cluster. It lands one fix per cluster, choosing in this order: hook or lint rule, skill line, card line, accept. It writes `specs/metrics/retro-<date>.md` with card and skill sizes and opens one PR. Unattended runs cannot write under `.claude/`, so a skill, agent or hook fix arrives as a proposal in the PR body for you to land. Run it by hand with `/factory-retro` in a session, or preview the evidence with `python3 scripts/retro-gather.py`.

All settings live in `~/.config/munserv-factory/tick.env`. The template is `infrastructure/systemd/tick.env.example`. Each machine needs its own copy of that file and something that starts the tick.

**On Linux, where the factory runs.** Its checkout is a folder that only the factory uses, with a `mise.local.toml` of its own, which git ignores.

```bash
# Install: writes tick.env once (never overwrites it) and installs both units, with the timer switched off
scripts/install-factory-tick.sh
# Run one tick now, and keep the machine awake until it ends
systemd-inhibit --what=sleep:idle --who=munserv --why="Factory run" systemctl --user start munserv-factory.service
# Follow a tick's output
journalctl --user -u munserv-factory -f
# Only when the owner wants a schedule: start it on the hours of tick.env
scripts/install-factory-tick.sh --on-schedule
# Keep a run or the timer alive after you log out
loginctl enable-linger "$USER"
# Switch the schedule off again
scripts/install-factory-tick.sh
```

The run itself does not keep the machine awake; `systemd-inhibit` in the command above does, also when the schedule is off. A run on the schedule has no such guard: switch the machine's sleep off first. A run that is cut short by sleep goes on when the machine wakes.

**In WSL, on Windows.** No factory runs there since 2027-01-01; this is for a later move. The checkout of the factory is `~/munserv-factory` in WSL (Ubuntu), apart from any folder you work in. Run these there; `mise.local.toml` in it, which git ignores, pins Node, pnpm, Flutter and the GitHub CLI (the one of Ubuntu 24.04 is too old for `gh pr edit`), and names the Android SDK and the JDK.

```bash
# Install: writes tick.env once, and registers the Windows task switched off
scripts/install-factory-tick.sh
# Only when the owner wants a schedule again: start it on the hours of tick.env
scripts/install-factory-tick.sh --on-schedule
# Run one tick now; it prints its output when it ends
scripts/factory-tick-wsl.sh
# Read what the last ticks printed; add -f to follow one that runs
tail -n 80 ~/.local/state/munserv-factory/tick.log
```

To start a run from Windows, and keep the PC awake until it ends, run the starter in PowerShell. A tick outside `TICK_FIRST_HOUR` to `TICK_LAST_HOUR` ends at once.

```powershell
# One run now, with the path of your checkout in WSL
powershell -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\munserv-factory\factory-tick-windows.ps1" -Distro Ubuntu -Repo /home/<you>/munserv-factory
```

Nothing wakes the PC from sleep, also not the schedule. A run needs you logged in, also behind a locked screen, and Docker Desktop running: without Docker the tick waits 3 minutes, then stops and says so in the Factory log issue. A tick that runs longer than 345 minutes is ended. In PowerShell, `Get-ScheduledTaskInfo 'MunServ factory tick'` shows the last and the next run (its result is always 0; the exit code of each run is in `%LOCALAPPDATA%\munserv-factory\starts.log`), and `Disable-ScheduledTask 'MunServ factory tick'` stops it.

**Moving the factory** to another machine, in this order, when no tick runs:

1. On the old machine, rerun `scripts/install-factory-tick.sh` without `--on-schedule`, so that its schedule is off. From here on, start no tick there.
2. Copy `~/.config/munserv-factory/tick.env` and `~/.local/state/munserv-factory/`. The ledger in the second counts what today's runs cost, so the day's budget holds across the move.
3. In the new `tick.env`, empty `REPO_DIR` or give it the new path. Clone the repository into a folder that only the factory uses, and write its `mise.local.toml`.
4. Log in to GitHub and Claude there, install the plugin `bob-core@prject-bob`, and run `scripts/install-factory-tick.sh`.
5. Try `scripts/factory-tick.sh --dry-run`. Then change the machine's name here and in `CLAUDE.md`.

**On both:**

```bash
# See the picks without dispatching anything (one Haiku call, about $0.01)
scripts/factory-tick.sh --dry-run
# Pause: every tick reads your switches and then exits while the file exists
touch ~/.config/munserv-factory/pause
# Resume
rm ~/.config/munserv-factory/pause
# Today's spend in dollars
jq -nR --arg d "$(date +%F)" '[inputs | fromjson? | select(.date == $d) | .total_cost_usd] | add // 0' ~/.local/state/munserv-factory/ticks.jsonl
```

**Room in the Claude plan.** All Claude sessions of the account share one 5-hour window and one weekly limit, and the factory must not use them up. Each has a line, in percent of the limit, that rises evenly while the window runs. The factory starts a run only when the use is at or below the line.

| Limit | When the window opens | When it resets | Settings in `tick.env` |
|---|---|---|---|
| 5 hours | 50% | 80% | `USAGE_5H_START`, `USAGE_5H_STOP` |
| Week | 20% | 90% | `USAGE_WEEK_START`, `USAGE_WEEK_STOP` |

- **Too fast:** the tick waits up to `USAGE_MAX_WAIT_MINUTES` (45) for the line to catch up. When that takes longer, it ends, writes a `throttle` line in the ledger and says so once a day in the Factory log. A later tick goes on.
- **Your own work comes first.** It counts too, so the factory slows down when you work a lot, and the part above the line stays free for you.
- **A run that meets a limit half-way** waits for the reset and then goes on, with Claude Code's own `CLAUDE_CODE_RETRY_WATCHDOG`, when the reset is at most `USAGE_RUN_WAIT_MINUTES` (180) away. When it is further, such as the week's, the run ends at once, and its story stays `status:in-progress`.
- **When the usage cannot be read**, or one of the two limits is missing, the tick stops and says so. `USAGE_CHECK=0` turns the check off.

```bash
# How much is used now, and is there room? Costs about $0.0002
python3 scripts/usage_gate.py
```

**Budget.** The defaults are $10 a day and $5 per story run (decision D6). The clerk's call costs about $0.01 and counts toward the day. To change the caps, edit `DAILY_BUDGET_USD` and `RUN_BUDGET_USD` in `tick.env`; the next tick reads the new values. To change the hours, edit `TICK_FIRST_HOUR`, `TICK_LAST_HOUR` and `TICK_EVERY_HOURS`, then rerun the installer, which rewrites the timer or the task. A run that hits its cap ends with subtype `error_max_budget_usd` in the ledger. Its PR or branch stays as it was.

## Documentation

| Where | What |
|---|---|
| [`domain/`](domain/README.md) | The vocabulary; `scripts/validate-domain-language.py` checks it against the code in CI |
| [`specs/`](specs/README.md) | Requirements, API contract, shared types, architecture decisions, feature specs and handoffs |
| [`design/`](design/README.md) | Tokens, component registries, design canvases |
| [`backend/CLAUDE.md`](backend/CLAUDE.md), [`web/CLAUDE.md`](web/CLAUDE.md), [`mobile/CLAUDE.md`](mobile/CLAUDE.md), [`database/CLAUDE.md`](database/CLAUDE.md), [`infrastructure/CLAUDE.md`](infrastructure/CLAUDE.md) | The rules for each platform |
| [`backend/README.md`](backend/README.md), [`web/README.md`](web/README.md), [`mobile/README.md`](mobile/README.md) | Platform setup |
| [`specs/archive/`](specs/archive/README.md) | History from discovery and the MVP build; not maintained |

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md).
