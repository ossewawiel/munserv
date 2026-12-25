---
issue: 522
story: PROOF-M8-9
title: "Prove exit M8-9: a rejected applicant hears about it by email"
platform: backend
status: pending
depends_on: [496]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-9"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-9 · Prove exit M8-9: a rejected applicant hears about it by email (Backend)

Read `domain/README.md` and `domain/member.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-9 is proven on master: "A rejected applicant gets an email that says so."

## Acceptance criteria
- [ ] AC1 A person who registered and is rejected gets one email at the address they gave, which says that the registration was not approved.
- [ ] AC2 A person who still waits, who is approved or whose rejection was refused does not get that email.
- [ ] AC3 `python3 scripts/check-exits.py --prove M8-9` says `proven`.

## Contract
None changes. Routes: `POST /auth/register/web`, `DELETE /admin/members/{id}`, `GET /admin/members`.

## Steps
What the tests must show; how is yours to decide.
1. Register two people through the API, reject one as an administrator of the sector, and read all emails that the mail server of the test kept. One goes to the rejected person, by name, and says that the registration was not approved. The other person got none.
2. An approval sends the welcome and not the rejection. A rejection by an administrator of another sector, and one of a member who is already active, send nothing.
3. When the mail server refuses, the person is still in the list of those who wait, and a second try reaches them.
4. **Faults**, at least one per test: the email goes out before the check of the area, it goes to the administrator, the row is gone although no email went out.
5. In the row `M8-9` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-9
```
The last command must print `M8-9: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
