---
issue: 598
story: PROOF-M11-2
title: "Prove exit M11-2: without AI a report goes through as before"
platform: backend
status: pending
depends_on: [582, 583, 584, 589, 590, 592, 425]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features, mobile/test/features]
ui: false
user_facing: false
proves: "M11-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-2 · Prove exit M11-2: without AI a report goes through as before (Backend)

Read `domain/README.md`, `domain/ai-helper.md`, `domain/photo-check.md` and `domain/queued-report.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-2 is proven on master: "With no key, a used-up limit or a service that is down, a report goes through as before and no AI part shows."

## Acceptance criteria
- [ ] AC1 A report with two photos goes through the API with the same answers in the same order whether there is no key, the limit is used up, the service is down, or it hangs for 30 seconds. None of its calls takes a second longer.
- [ ] AC2 In the app the same report goes through the form in each of these cases, without a suggestion, a message or a wait.
- [ ] AC3 In the portal the issue shows no result by AI, no duplicate hint, and no sign that something is missing.
- [ ] AC4 `python3 scripts/check-exits.py --prove M11-2` says `proven`.

## Contract
None changes. `POST /issues/suggestion` answers `204` for nothing, `GET /ai-helpers` says whether suggestions are on.

## Steps
What the tests must show; how is yours to decide.
1. **The four cases** (server): Use a fake server of your own on the address in `munserv.ai.base-url`, not `FakeClaude` of the building stories. Compare the raw answers of `POST /issues` and of both uploads with those of a pod that never had a key, apart from ids and times. Run the worker too, and see that the report is the same afterwards.
2. **The form** (app): go through all four steps with a server that answers `204`, `500`, nothing, and "off". Compare what goes to the queue with a run without any suggestion route.
3. **The page** (portal): draw the issue with the answers that the server gives in these cases.
4. **Faults**, at least one per test: the upload asks the service itself, a failed suggestion becomes an error, the form waits on the type step, a missing result reads as `needs_a_look`, the page draws an empty hint.
5. In the row `M11-2` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not test only the case without a key. A service that hangs is the hard one.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-2
```
The last command must print `M11-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
