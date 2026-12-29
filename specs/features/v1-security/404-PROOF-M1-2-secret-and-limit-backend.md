---
issue: 404
story: PROOF-M1-2
title: "Prove exit M1-2: no start without JWT_SECRET, and 429 past the limit"
platform: backend
status: completed
depends_on: [395, 397]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/shared/config]
ui: false
user_facing: false
proves: "M1-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [specs/requirements/exits.yaml]
tests_added: [backend/src/test/kotlin/com/munserv/shared/config/StartWithSecretExitTest.kt, backend/src/test/kotlin/com/munserv/shared/config/AuthLimitExitTest.kt]
---

# PROOF-M1-2 · No start without JWT_SECRET, and 429 past the limit (Backend)

Read `domain/README.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M1-2 is proven on master: "The app refuses to start without `JWT_SECRET` outside local, and auth endpoints answer 429 past their limit."

## Acceptance criteria
- [ ] AC1 Outside the local profile and without `JWT_SECRET`, the app does not start.
- [ ] AC2 With `JWT_SECRET`, or with the local profile, it starts.
- [ ] AC3 Each auth route answers `429` past its limit.
- [ ] AC4 `python3 scripts/check-exits.py --prove M1-2` says `proven`.

## Contract
None changes. The `429` carries the header `Retry-After` and the code `TOO_MANY_REQUESTS`.

## Steps
What the tests must show; how is yours to decide.
1. **No start.** The app itself, `MunServApplication`, stops when no profile is active and `JWT_SECRET` is not set, and the cause names `JWT_SECRET`. Give it a working database, so that the secret is the only thing missing. Make sure that a `JWT_SECRET` on the machine that runs the test cannot reach it.
2. **Start.** The same app starts when the one difference is a `JWT_SECRET` of 32 bytes or more. It also starts with the local profile and no `JWT_SECRET`. Without this pair, step 1 can pass for the wrong reason.
3. **429.** For every operation under `/api/v1/auth/` in `specs/contracts/openapi.json`, taken from the file: calls from one address up to the limit get no `429`, and the next one does. For the member login, the administrator login and the one-time code: wrong tries for one account up to the limit get `401`, and the next gets `429` even when it is right. Set small limits through the settings, and assert once that the limits in the base settings are not zero and not absent.
4. **Faults**, at least one per test. For example: a default value for the secret in `application.yml`, a filter that skips one route, a comparison that is never true. A fault must make an assertion fail. One that breaks the start of the test itself proves nothing.
5. In the row `M1-2`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not wait for real minutes to pass. Set the window or the clock.
- Do not open `application-local.yml`. The project settings deny it, and the test only needs the profile to be active.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M1-2
```
The last command must print `M1-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
