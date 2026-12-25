---
issue: 515
story: PROOF-M8-1
title: "Prove exit M8-1: a state change and a new issue each leave their message"
platform: backend
status: pending
depends_on: [489, 490]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-1 · Prove exit M8-1: a state change and a new issue each leave their message (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/issue-state.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-1 is proven on master: "Message types for an issue state change and for a new issue exist in the domain folder and the database, and both fire."

## Acceptance criteria
- [ ] AC1 Both types stand in `domain/message.md`, in `domain/language.yaml` and in the database enum of a migrated database.
- [ ] AC2 Every legal move of an issue, made in every way there is, leaves exactly one message for its reporter that names the new state.
- [ ] AC3 A new issue leaves one message for each administrator of its sector.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-1` says `proven`.

## Contract
None changes. Routes: `POST /issues`, `PATCH /issues/{id}/state`, `POST /issues/{id}/override-state`, `POST /issues/{id}/verify`, `GET /messages`.

## Steps
What the tests must show; how is yours to decide.
1. **The words.** Read the enum from a migrated database, and both files of the domain folder. The two types are in all three.
2. **Every move.** Take the legal moves from `domain/issue-state.md`, and walk an issue through all of them, `reopened` and `closed` too. Make each move with the route a person uses: the state route, the override by a chief, and a ground admin's answer for the moves it can make. After each move ask `GET /api/v1/messages` as the reporter, and find one new message with that issue and that state.
3. **No move, no message**: an illegal move and one by an administrator of another sector.
4. **A new issue**: report it as the member, and find the message through `GET /api/v1/messages` as each administrator of the sector.
5. **Faults**, at least one per test: the override writes no message, the message goes out before the check of the move, the state in the message is the old one, one of the two types is missing in the migration, the new issue tells only the first administrator.
6. In the row `M8-1` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not read the messages from the table where a route gives them. A person gets the answer of the route.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-1
```
The last command must print `M8-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
