---
issue: 525
story: PROOF-M8-12
title: "Prove exit M8-12: a sector administrator suspends and reinstates, in their own sector only"
platform: backend
status: pending
depends_on: [499, 507]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M8-12"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-12 · Prove exit M8-12: a sector administrator suspends and reinstates, in their own sector only (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/admin-role.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-12 is proven on master: "A sector admin suspends and reinstates a member in their own sector, and each event sends an email. An admin outside the sector gets 403."

## Acceptance criteria
- [ ] AC1 A sector administrator suspends a member of the own sector, who gets an email with the reason and cannot log in.
- [ ] AC2 The same administrator reinstates the member, who gets an email and logs in with the password from before.
- [ ] AC3 Every administrator whose area does not hold the member gets `403` for both, and nothing changes and no email goes out.
- [ ] AC4 The members page sends the requests that the server tests use.
- [ ] AC5 `python3 scripts/check-exits.py --prove M8-12` says `proven`.

## Contract
None changes. `POST /admin/members/{id}/suspend` and `/reinstate` stand in `specs/contracts/openapi.json`.

## Steps
What the tests must show; how is yours to decide.
1. **There and back** (server): through the API only, with the logins of a sector administrator and of a member. Read both emails from the mail server of the test: one each, to the member, with the reason in the first.
2. **Outside**: an administrator of each role whose area does not hold the member (another sector, another ward, a ward the sector is not in), a member, a support grant and no login. Each gets the refusal, and the member's row, the emails and the messages are as before.
3. **Inside**: a ward administrator of the right ward and a pod administrator can do both.
4. **The page** (web tests with the fake server): the sector administrator suspends with a reason and reinstates. Compare both requests with those of step 1, word for word, and see the new status in the row.
5. **Faults**, at least one per test: the area is not checked for the reinstatement, the email of the suspension leaves the reason out, no email for the reinstatement, the page sends the reason under another name.
6. In the row `M8-12` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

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
python3 scripts/check-exits.py --prove M8-12
```
The last command must print `M8-12: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
