---
issue: 518
story: PROOF-M8-5
title: "Prove exit M8-5: administrators find their messages in the portal, and get no email for them"
platform: backend
status: pending
depends_on: [265, 490, 491, 492, 493]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M8-5"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-5 · Prove exit M8-5: administrators find their messages in the portal, and get no email for them (Backend)

Read `domain/README.md`, `domain/message.md` and `domain/admin-role.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-5 is proven on master: "Admin rows land in the portal inbox, and no message type sends admin email."

## Acceptance criteria
- [ ] AC1 Each of the eight types for administrators (m02 and m09 to m15) is in the answer that the portal's inbox asks for.
- [ ] AC2 None of the acts behind them sends an email to an administrator, apart from the one that brings a new administrator the first password.
- [ ] AC3 None of the eight leaves the server by push.
- [ ] AC4 `python3 scripts/check-exits.py --prove M8-5` says `proven`.

## Contract
None changes.

## Steps
What the tests must show; how is yours to decide.
1. **The inbox**: do the act for each of the eight types through the API, and the job for the monthly report. Log in as the recipient the way the portal does, and ask `GET /api/v1/messages` with the parameters that `web/src/features/messages/api.ts` sends. The message is there, unread, and the unread count rises by one.
2. **No email**: put a mail server in the test that keeps every email (the mocked `JavaMailSender` is enough), and give each administrator an address of their own. Over all eight acts, the only email to an administrator is the one with the first password. An email to a member, for example after an approval, is allowed.
3. **No push**: a small HTTP server in the place of Google gets no request, also when an administrator's id stands in a device registration by mistake.
4. **Faults**, at least one per test: the monthly report is addressed to a member, an email goes out beside the message, one of the eight is pushed.
5. In the row `M8-5` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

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
python3 scripts/check-exits.py --prove M8-5
```
The last command must print `M8-5: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
