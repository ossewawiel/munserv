---
issue: 481
story: PROOF-M3-1
title: "Prove exit M3-1: a page over its speed budget fails the build"
platform: web
status: pending
depends_on: [473, 474, 475, 476, 477]
touches: [specs/requirements/exits.yaml, web/src/test/exits]
ui: false
user_facing: false
proves: "M3-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M3-1 · Prove exit M3-1: a page over its speed budget fails the build (Web)

Read `web/CLAUDE.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M3-1 is proven on master: "CI prints the budget table on every PR: initial route at 200 KB gzip or less, dashboard LCP at 2.5 s or less, CLS at 0.1 or less on a mobile profile."

## Acceptance criteria
- [ ] AC1 On a build of master, the login download is 200 KB gzip or less, the dashboard's LCP is 2.5 s or less and its CLS is 0.1 or less.
- [ ] AC2 A page over a budget makes `pnpm budgets` exit 1, and the table names the row.
- [ ] AC3 `python3 scripts/check-exits.py --prove M3-1` says `proven`.

## Contract
None changes. `web/perf/measure.ts` exports `buildPortal()` and `measurePortal(folder)`, and `web/perf/budgets.ts` exports the limits, `evaluate` and `toMarkdown`. "Initial route" is `/login`, the first page of a new visitor.

## Steps
What the tests must show; how is yours to decide.
1. Build the portal from the source as it stands and measure it in Chrome. Write the three limits of the exit in the test itself: 200,000 bytes, 2,500 ms and 0.1. A test that reads them from `budgets.ts` still passes after somebody raises a limit there.
2. Start the command itself, as CI does, on a portal that is over a budget. It exits 1, and the table names the row with `fail`. Give the tests a time limit of 5 minutes, and `// @vitest-environment node`.
3. **Faults**, at least one per test that the row names, each a mistake a person could make, all in `web/src` and not in `web/src/test`. For example: `App.tsx` imports the map page directly again; the dashboard waits for a timer before it draws; a banner pushes the dashboard down after it has drawn. Each fault must fail an assertion, not the build.
4. In the row `M3-1`, name the tests and faults and remove `missing`. The test of step 2 may catch no fault in the app, because its portal is over budget already. Then leave it out of the row; it still runs in the gate.
5. That CI runs the command on every PR is not a matter of product code. Open the job `Speed budgets` of your own PR, which changes no page, and link its table in your summary.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not measure only once when a run is close to a limit. The command takes the median of three for this reason.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M3-1
```
The last command must print `M3-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
