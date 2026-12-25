---
issue: 547
story: PROOF-M9-5
title: "Prove exit M9-5: the merged report's member gets push, and no rejection is counted"
platform: backend
status: pending
depends_on: [532, 534, 490, 502, 551]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M9-5"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M9-5 · Prove exit M9-5: the merged report's member gets push, and no rejection is counted (Backend)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate), `domain/message.md` and `domain/issue-state.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M9-5 is proven on master: "The merged report's member gets push when the main issue changes state, and r01 counts no rejection for the merge."

## Acceptance criteria
- [ ] AC1 After a merge, a change of the main issue's state sends one push to the phone of the merged report's member, with the id of the main issue and the new state. Every legal move does.
- [ ] AC2 The row r01 has the same number of rejected issues before and after a merge, for the sector, the ward and the pod, and one more after a real rejection.
- [ ] AC3 The merge itself sends no push and leaves no state history.
- [ ] AC4 `python3 scripts/check-exits.py --prove M9-5` says `proven`.

## Contract
None changes. The push stands in `domain/message.md`, Push. The route of r01: see `specs/contracts/openapi.json` when M10 has built it.

## Steps
What the tests must show; how is yours to decide.
**Look first**: r01 comes with milestone M10. When no route answers it yet, change nothing and end with `BLOCKED: r01 does not exist yet`. No test may stand in for it.
1. **The push** (a small HTTP server in the place of Google, and a key that the test makes): two members, each with a phone registered through the API. Both report, a sector admin merges, and the state goes through every legal move with the route a person uses. Compare which installation got what, the whole body included.
2. **Who gets none**: a member of another issue, and the merged report's member after they turned push off.
3. **r01**: ask the report's route for all three levels before the merge, after it, and after a real rejection of another issue. Compare the number of rejected issues, and that of opened ones with what `domain/dashboard.md` says about merged reports.
4. **Faults**, at least one per test: the merge sets the report to `rejected`, only the main issue's reporter is told, the push names the merged report's id, the merge writes a history row.
5. In the row `M9-5` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not call Google, and do not use the key of the laptop.
- Do not prove r01 through the table of state history. The exit names the report.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M9-5
```
The last command must print `M9-5: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
