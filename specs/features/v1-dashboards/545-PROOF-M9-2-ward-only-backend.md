---
issue: 545
story: PROOF-M9-2
title: "Prove exit M9-2: a ward admin sees only their ward"
platform: backend
status: pending
depends_on: [530, 531, 536, 433, 551, 556, 557]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M9-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M9-2 · Prove exit M9-2: a ward admin sees only their ward (Backend)

Read `domain/README.md`, `domain/dashboard.md`, `domain/admin-role.md` and `domain/ward.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M9-2 is proven on master: "A ward admin sees only their ward, and the server answers 403 for another ward's data, including `/admin/dashboard`."

## Acceptance criteria
- [ ] AC1 A ward admin and a ward chief get `403` on every dashboard and heat route for another ward, for a sector of another ward, for a sector without a ward and for the pod. No refusal holds a name or a number of that area.
- [ ] AC2 The same callers get a success answer for their own ward and for each sector in it, and nothing in it comes from outside the ward.
- [ ] AC3 A new route that answers with figures of an area, and that the test does not know, fails the test.
- [ ] AC4 `python3 scripts/check-exits.py --prove M9-2` says `proven`.

## Contract
None changes. Refusals are `{"error": {"code": "FORBIDDEN", "message": "…"}}`; routes that need a pod chief may answer with their own text.

## Steps
What the tests must show; how is yours to decide.
1. **The routes**: walk `specs/contracts/openapi.json` and sort every `GET` under `/admin` and `/pod` into a list in the test: figures of an area, or not, with the reason. An operation on no list fails the test, and so does a line for a route that is gone.
2. **Outside**: call each route on the first list as both ward roles, for the four areas of AC1, with real rows in them. Give the areas and issues outside rare names, and search the raw answer for them. A `404` proves nothing.
3. **Inside**: the same calls for the own ward and its sectors succeed. Compare the figures with a count by hand while the neighbour ward holds ten times as many issues, so that a leak shows. Search the raw answer for the rare names.
4. **After a move**: a pod admin moves a sector into the ward and out again through the API. The answers follow at once.
5. **Faults**, at least one per test: a sector without a ward counts as inside, the check looks at the sector and not at `wardId`, the refusal comes after the figures are in the body, the child areas are those of the pod.
6. In the row `M9-2` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not count `GET /issues` and `GET /issues/map` as a leak. Every signed-in person may read issues; say so in the list.
- Do not copy the matrix of PROOF-M4-2 (#443). It is about acting in a sector; this one is about figures.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M9-2
```
The last command must print `M9-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
