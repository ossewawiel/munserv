---
issue: 603
story: PROOF-M11-7
title: "Prove exit M11-7: the same fault gives a hint, another one does not"
platform: backend
status: pending
depends_on: [584, 590, 596]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv, web/src/features]
ui: false
user_facing: false
proves: "M11-7"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M11-7 · Prove exit M11-7: the same fault gives a hint, another one does not (Backend)

Read `domain/README.md`, `domain/ai-helper.md` and `domain/issue.md` (Merging a duplicate) first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M11-7 is proven on master: "A second photo of the same fault close by gives the admin a duplicate hint beside the merge button, and a different fault close by does not."

## Acceptance criteria
- [ ] AC1 When the service says that two pictures show one fault, the administrator reads the hint beside the merge button, and gets from there to one issue.
- [ ] AC2 When it says that they do not, there is no hint. The same goes for a fault 60 metres away, of another type, or in another sector, for which nobody asks.
- [ ] AC3 The last verdict run is inside its marks for the pairs, on at least 20 of the same fault and 40 of different ones, and belongs to master.
- [ ] AC4 A member gets no trace of the hint.
- [ ] AC5 `python3 scripts/check-exits.py --prove M11-7` says `proven`.

## Contract
None changes. `duplicateHint` on `GET /issues/{id}`. `backend/src/test/resources/ai/results.json` with one entry per verdict run: date, helper, model, SHA-256 of the instructions, the schema and the manifest, and counts per label.

## Steps
What the tests must show; how is yours to decide.
1. **The server**: Use a fake server of your own on the address in `munserv.ai.base-url`, not `FakeClaude` of the building stories. It gets the pictures and answers by what it gets: compare the bytes of the question with the pictures that you uploaded, so that the test shows that the right two were compared, in the right order.
2. **The portal**: draw the issue with the hint, and without one. From the hint to the merged issue with clicks. The hint stands in the same part of the page as the merge button.
3. **The numbers**: the pairs in `results.json`, as PROOF-M11-3 reads the photos: at least 8 in 10 of the same fault, at most 1 in 20 of different ones.
4. **Faults**, at least one per test: the distance is 500 metres, the number of the picture is off by one, the hint names the new issue itself, the members' answer has the field, one word more in the instructions.
5. In the row `M11-7` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not run the measurement, and do not change `results.json`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
cd web && pnpm lint && pnpm typecheck && pnpm test:run && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M11-7
```
The last command must print `M11-7: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
