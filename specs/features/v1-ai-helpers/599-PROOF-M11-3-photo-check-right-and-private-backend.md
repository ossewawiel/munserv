---
issue: 599
story: PROOF-M11-3
title: "Prove exit M11-3: the right people see the check, and it is right often enough"
platform: backend
status: pending
depends_on: [581, 582, 585, 589, 593, 596, 425]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features, mobile/test/features]
ui: false
user_facing: false
proves: "M11-3"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-3 · Prove exit M11-3: the right people see the check, and it is right often enough (Backend)

Read `domain/README.md`, `domain/ai-helper.md`, `domain/photo-check.md` and `domain/verification.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-3 is proven on master: "Admins, and a ground admin on an issue they verify, see a photo check on each new photo, and other members do not. On the labelled photo set, at most 2 in 100 honest photos need a look, and at least 9 in 10 unrelated ones do."

## Acceptance criteria
- [ ] AC1 For a new report, each photo gets a check that an administrator reads in the portal, and a ground admin who verifies the issue reads in the app.
- [ ] AC2 The reporter, a neighbour, a ground admin without a verification of the issue, and a ground admin who reported it get no trace of it from any route, message or page, apart from the member's own export.
- [ ] AC3 The last verdict run is inside both limits, on at least 100 honest and 30 unrelated photos, and belongs to the instructions, the model and the manifest that are on master.
- [ ] AC4 `python3 scripts/check-exits.py --prove M11-3` says `proven`.

## Contract
`backend/src/test/resources/ai/results.json` with one entry per verdict run: date, helper, model, SHA-256 of the instructions, the schema and the manifest, and counts per label.

## Steps
What the tests must show; how is yours to decide.
1. **On each photo** (server): Use a fake server of your own on the address in `munserv.ai.base-url`, not `FakeClaude` of the building stories. Report with three photos, let the worker run, and ask as each kind of viewer. For members, call every `GET` in `openapi.json` that they may call, and search the raw answers for the seven reasons and the two results.
2. **The screens**: the portal shows the reasons on the photo they belong to; the verify page in the app shows them; the issue page and My Reports in the app do not, although the server sends a check.
3. **The numbers** (server): read `results.json` and compute both shares from the counts. Work out the SHA-256 of the instructions and the manifest yourself, and compare the model with the settings. Count the labels of the part `verdict` in the manifest: they are the items of the run.
4. **Faults**, at least one per test: one word more in the instructions, another model in the settings, a reporter who counts as somebody who verifies, only the first photo gets a job, the app draws the check on the issue page.
5. In the row `M11-3` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not run the measurement. It costs money and needs the owner's key. The run of I33 (#596) is the evidence.
- Do not change `results.json`. When it does not fit, end with `BLOCKED: the verdict does not belong to master`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
cd mobile && dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-3
```
The last command must print `M11-3: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
