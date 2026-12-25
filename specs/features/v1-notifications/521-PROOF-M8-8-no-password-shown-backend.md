---
issue: 521
story: PROOF-M8-8
title: "Prove exit M8-8: only the email carries a temporary password"
platform: backend
status: pending
depends_on: [493, 494, 495, 505]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M8-8"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-8 · Prove exit M8-8: only the email carries a temporary password (Backend)

Read `domain/README.md`, `domain/admin-role.md` and `domain/member.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-8 is proven on master: "A new admin gets the temporary password by email, and no API response or portal dialog carries a temporary password."

## Acceptance criteria
- [ ] AC1 A new administrator, made through either route, logs in with the password from the email.
- [ ] AC2 No answer of the server, on any route, holds a temporary password that the server has just made.
- [ ] AC3 The portal shows none, after an administrator, a pod chief and an approved member, also when an answer has one.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-8` says `proven`.

## Contract
None changes.

## Steps
What the tests must show; how is yours to decide.
1. **The email** (server): create an administrator of each role that can be created, through both routes. Read the password from the email, and log in with it.
2. **The answers** (server): catch every answer from the moment an account is made until its first login: creating, listing, reading and changing an administrator, the member lists, the messages of the new administrator, the pod chief's creation, the approval. Search the raw text of each for the password from the email. Then look through all answer schemas of `openapi.json` for a field for it.
3. **The portal** (web tests with the fake server): let the fake server answer with a `temporaryPassword` although the real one no longer does. Go through the three flows, and search the whole document, every input value and the clipboard for it.
4. **Faults**, at least one per test: the field comes back in one answer, the message of the approval names the password, the welcome message in the inbox holds it, one dialog shows it.
5. In the row `M8-8` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-8
```
The last command must print `M8-8: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
