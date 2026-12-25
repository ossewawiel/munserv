Factory retro for 2026-12-07 to 2026-12-14. Report: `specs/metrics/retro-2026-12-14.md`.

The window was quiet. It had 4 merged PRs, 1 APPROVE, 1 red run, no gate issues and no BLOCKED lines. The red run led to a wider finding: four open PRs have fallen out of the factory.

## Clusters

**1. An open PR that cannot merge falls out of the factory (4 PRs: #182, #362, #363, #369).**
The #74 tick run judged its red a flake and stopped without a rerun or a review. The skill offers one action for red: re-dispatch the implementer. The tick skips a story with an open PR, so no run comes back.
- Landed, tier 1: `scripts/retro-gather.py` lists open, non-draft PRs untouched for 48 hours with a failed check or a merge state other than `CLEAN`. One case in `scripts/test-retro-gather.py` (9/9 pass). On live data it names the four PRs above.
- Proposed, tier 2: the flake rerun line below.
- Proposed, tier 1: the tick resumes a stalled story PR (`scripts/factory-tick.sh`, behind `Infra review guard`, so its own PR).

**2. The backend test database accepts connections before Postgres is ready (run 47845918641).**
`TestContainersConfig.kt:32` replaces the PostgreSQL module's log wait with `Wait.forListeningPort()`. Flyway connects while Postgres still says `the database system is starting up`.
- Filed: #372 (`type:bug`, `platform:backend`). The fix deletes one line under `backend/src/test/`, which a retro does not edit.

**3. Agents shape commands that unattended runs deny (12 denials in 2 runs).**
Same shapes as the last three retros: `cd <absolute path> && ./gradlew …`, `/tmp` heredocs for PR and review bodies, inline `--body`, shell variables, `git -C`. The earlier proposals stand; no person has applied them.

## Proposals for a person

The harness refuses agent edits under `.claude/`.

**`.claude/skills/factory/SKILL.md`, step 5 (cluster 1).**

Old:
> Red → dispatch the same implementer once more with `effort: low` and the failing job's log excerpt appended to the prompt. Red twice

New:
> Red → dispatch the same implementer once more with `effort: low` and the failing job's log excerpt appended to the prompt. A red the change cannot have caused (the failed tests sit outside the diff and the other event's run of the same commit passed that job) is a flake: run `gh run rerun <id> --failed` once and watch again, and never end the story on it. Red twice

`Bash(gh run *)` is already in the allowlist, so no settings change is needed.

Carried: the reviewer posting line and the implementer and factory lines from the 2026-11-30 and 2026-12-07 retros.

## Stalled PRs today
- #369 (story #74): BEHIND, red `Backend (Kotlin)` from the flake. A rebase onto master starts fresh runs.
- #362 (story #97): BEHIND, red visual regression since 2026-12-03 (2026-12-07 cluster 2).
- #363 (story #61): BEHIND, held by `Baseline guard`; it waits on the `design-approved` label.
- #182 (W16 spec sync): BEHIND since 2026-10-29.

Plan step: none

🤖 Generated with [Claude Code](https://claude.com/claude-code)
