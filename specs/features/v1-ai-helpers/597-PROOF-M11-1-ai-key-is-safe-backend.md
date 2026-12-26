---
issue: 597
story: PROOF-M11-1
title: "Prove exit M11-1: the key is safe and each change is on record"
platform: backend
status: pending
depends_on: [577, 578, 579, 588]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M11-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-1 · Prove exit M11-1: the key is safe and each change is on record (Backend)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/audit.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-1 is proven on master: "The pod chief saves a Claude API key in Pod Settings, tests it, sets a daily limit, sees the spend and removes the key. No response and no log carries more than its last four characters, and each change writes an audit row."

## Acceptance criteria
- [ ] AC1 In the portal a pod chief saves a key, tests it, sets a limit, reads what today has cost and removes the key. No other role reaches the section or the routes.
- [ ] AC2 After all of that, no answer, no log line, no audit row and no column of the database holds five characters of the key in a row, and the stored key cannot be read without the secret.
- [ ] AC3 Each save, removal, change of the limit and test leaves exactly one audit row with the pod chief as actor.
- [ ] AC4 Fifty calls at once never cost more than the daily limit, and the shown cost is the one worked out by hand from the token counts.
- [ ] AC5 `python3 scripts/check-exits.py --prove M11-1` says `proven`.

## Contract
None changes. Routes under `/api/v1/pod/ai`, as in `openapi.json`.

## Steps
What the tests must show; how is yours to decide.
1. **The way through** (portal): the page with a server that remembers what it got. Type the key, and look at what the page, the storages of the browser and the query cache hold afterwards.
2. **The search** (server): a key with a rare text. Send the requests over a real port, not MockMvc, so that Tomcat takes part. Set the root logger to `TRACE`, also for the SDK and the HTTP client, and leave the levels that `application.yml` pins. Go through success, a refused key, a timeout, a wrong format and a missing secret. Then search the log, the answers, the errors and all tables for each run of five characters of the rare part.
3. **The money** (server): Use a fake server of your own on the address in `munserv.ai.base-url`, not `FakeClaude` of the building stories. It answers slowly with known token counts. The number of questions that arrive times their cost stays within the limit, and the next call after midnight in the pod's time zone goes out.
4. **Roles** (server): each other role and a support grant, on every route under `/pod/ai`.
5. **Faults**, at least one per test: the key in the text of the request class, the last eight characters for the last four, no audit row for the limit, the sum read without the lock, the day in UTC, the cipher left out.
6. In the row `M11-1` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not use a real key, and do not call the real service.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-1
```
The last command must print `M11-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
