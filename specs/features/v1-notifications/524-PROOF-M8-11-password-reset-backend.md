---
issue: 524
story: PROOF-M8-11
title: "Prove exit M8-11: a member and an administrator reset a forgotten password by email"
platform: backend
status: pending
depends_on: [497, 506, 513, 425]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features, mobile/test]
ui: false
user_facing: false
proves: "M8-11"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M8-11 · Prove exit M8-11: a member and an administrator reset a forgotten password by email (Backend)

Read `domain/README.md` and `domain/password-reset.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M8-11 is proven on master: "A logged-out member or admin resets a forgotten password by email, from the app or the portal. The token works once and expires, and an unknown address gets the same reply as a known one."

## Acceptance criteria
- [ ] AC1 A member and an administrator who are logged out each get a link by email, choose a new password, and log in with it. The old one no longer works.
- [ ] AC2 A link works once and for 60 minutes.
- [ ] AC3 Nobody can tell from the answer whether an address is known, not from the status, the body, the headers or the time it takes.
- [ ] AC4 The app and the portal send exactly the requests that the server tests use, and the portal opens the link that the email holds.
- [ ] AC5 `python3 scripts/check-exits.py --prove M8-11` says `proven`.

## Contract
None changes. `POST /auth/password-reset` and `POST /auth/password-reset/confirm` stand in `specs/contracts/openapi.json`, the link in `domain/password-reset.md` and in B78.

## Steps
What the tests must show; how is yours to decide.
No test here runs the app or the portal against the real server, so the halves meet in the request bodies and in the link.
1. **The server, twice**, for a member and for an administrator: ask, take the link from the email, confirm, log in through the login of the app and of the portal, and fail with the old password.
2. **Once**: the same link again, two at the same moment, and a second link of the same account after the first was used. **60 minutes**: one second before and one after, with the clock of the test.
3. **The same answer**: a known address, an unknown one, a suspended member, a person who waits and the super user. Compare status, body and headers. For the time, let the mail server of the test take two seconds, and see that the answer to a known address does not wait for it.
4. **The portal** (web tests with the fake server): from the login to the request, and from the link, in the exact form that step 1 found, to the confirm request. The token is no longer in the address.
5. **The app** (whole app with the fake server): from the PIN page and from the email login to the request. An unknown address looks the same.
6. **Faults**, at least one per test: the token is not marked as used, the time is not looked at, an unknown address gets `404`, the email goes out before the answer, the portal reads the token from the query, the app sends another field name.
7. In the row `M8-11` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M8-11
```
The last command must print `M8-11: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
