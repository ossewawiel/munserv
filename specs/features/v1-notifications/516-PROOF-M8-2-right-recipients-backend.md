---
issue: 516
story: PROOF-M8-2
title: "Prove exit M8-2: every message type reaches its recipient and nobody else"
platform: backend
status: pending
depends_on: [265, 267, 490, 491, 492, 493, 673]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-2 · Prove exit M8-2: every message type reaches its recipient and nobody else (Backend)

Read `domain/README.md`, `domain/message.md`, `domain/ground-admin.md` and `domain/admin-role.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-2 is proven on master: "Every kept type reaches the right recipient: #265 is closed, and `member_registration` has a caller."

## Acceptance criteria
- [ ] AC1 For each of the fifteen types, the act that causes it in real use puts one message in the inbox of each right recipient.
- [ ] AC2 No other member and no other administrator of the pod gets a message from that act.
- [ ] AC3 The test fails when the code knows a message type that the test does not cover.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-2` says `proven`.

## Contract
None changes. The recipients stand in `domain/message.md`, Who gets what.

## Steps
What the tests must show; how is yours to decide.
1. Build one pod with two wards, two sectors in one of them and one outside, and in each place every role of administrator, a deleted administrator, two plain members and two ground admins.
2. For each type in the Messages table of `specs/requirements/v1.md`, do the act through the API: apply, invite, accept, decline, approve, refuse, revoke, ask to step down, report, move, register, create an administrator. The two kinds of verification start by themselves, after a report and after a move to `fixed` (B128, #673); a request by an administrator is a second way, so do both. For `monthly_report` run the job.
3. After each act, ask `GET /api/v1/messages` as **every** person of the pod, and compare the set of those who got something new with the table. Write the expected set as a table in the test, one row for each type.
4. Take the list of types from `MessageType`, and fail when a row is missing.
5. **Faults**, at least one per test: a message to members in place of administrators (the bug of #265), one to the sector next door, one to the ward's administrators too, one to a deleted administrator, the declined invitation goes to the member.
6. In the row `M8-2` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing` and `waits_on`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not leave out a type because its story has its own test.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-2
```
The last command must print `M8-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
