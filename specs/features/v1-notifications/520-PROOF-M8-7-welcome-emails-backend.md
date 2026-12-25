---
issue: 520
story: PROOF-M8-7
title: "Prove exit M8-7: members and pod chiefs still get their welcome email"
platform: backend
status: pending
depends_on: [494, 495]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-7"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-7 · Prove exit M8-7: members and pod chiefs still get their welcome email (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/bootstrap.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-7 is proven on master: "Member welcome and pod chief welcome keep their email."

## Acceptance criteria
- [ ] AC1 Approving a member sends one email to that member, and the password in it logs them in.
- [ ] AC2 Creating the first pod chief sends one email to that person, and the password in it logs them in to the portal.
- [ ] AC3 `python3 scripts/check-exits.py --prove M8-7` says `proven`.

## Contract
None changes. Routes: `POST /auth/register/web`, `POST /admin/members/{id}/approve`, `POST /bootstrap/pod-chief`, `POST /auth/member/login`, `POST /auth/admin/login`.

## Steps
What the tests must show; how is yours to decide.
1. **The member**: register through the portal's route, approve as a sector administrator, and take the password from the email only. Log in with it, and see that a new password is asked for.
2. **The pod chief**: on a database without one, log in as the super user, create the pod chief through the API, take the password from the email only, and log in through the portal's route.
3. Each email goes to that one address, and names the address to log in with. The one for the member has the link to the app, the other one the link to the portal.
4. **Faults**, at least one per test: the approval sends no email, the email holds another password than the one that is stored, the pod chief's email goes to the super user.
5. In the row `M8-7` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not take the password from an answer or from the database. If an answer has one, exit M8-8 is not true.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-7
```
The last command must print `M8-7: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
