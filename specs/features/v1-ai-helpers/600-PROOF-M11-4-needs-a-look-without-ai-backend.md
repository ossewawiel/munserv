---
issue: 600
story: PROOF-M11-4
title: "Prove exit M11-4: reuse, time and place need no AI"
platform: backend
status: pending
depends_on: [580, 581, 589]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M11-4"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-4 · Prove exit M11-4: reuse, time and place need no AI (Backend)

Read `domain/README.md`, `domain/ai-helper.md`, `domain/photo.md` and `domain/photo-check.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-4 is proven on master: "A photo that was used in another report, or whose time or place differs from the report, needs a look, with no AI call."

## Acceptance criteria
- [ ] AC1 A photo that came with another report before, one taken two days before the report, and one taken a kilometre away each need a look with their own reason, and the portal shows it.
- [ ] AC2 The same picture saved again and scaled needs a look too. A second photo in the same report, a ground admin's photo of the same issue and another picture of the same place do not.
- [ ] AC3 All of it holds on a pod without a key, and not one question reaches the AI service on a pod with a key.
- [ ] AC4 `python3 scripts/check-exits.py --prove M11-4` says `proven`.

## Contract
None changes. `check` of `listIssuePhotos`.

## Steps
What the tests must show; how is yours to decide.
1. **Pictures of your own**: not the ones that the building story used. Draw or crop them in the test, with a time and a place written into the file.
2. **On a pod without a key**: upload through the API and read the check as a sector administrator. One photo with all three reasons shows all three.
3. **On a pod with a key**: take a server that counts questions, do not run the worker, and see that the reasons are there and the count is 0.
4. **The portal**: each of the three reasons in words, on the photo it belongs to.
5. **Faults**, at least one per test: the comparison takes the photos of the same issue too, the limit of the distance is 0, the limit is 128, the time counts from the report and not from the upload, the reasons wait for a content check.
6. In the row `M11-4` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-4
```
The last command must print `M11-4: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
