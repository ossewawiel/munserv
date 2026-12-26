---
issue: 565
story: PROOF-M10-2
title: "Prove exit M10-2: another sector's report answers 403"
platform: backend
status: pending
depends_on: [551, 552, 555, 556, 557, 433]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv]
ui: false
user_facing: false
proves: "M10-2"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M10-2 · Prove exit M10-2: another sector's report answers 403 (Backend)

Read `domain/README.md`, `domain/area-report.md`, `domain/dashboard.md` (Area) and `domain/admin-role.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M10-2 is proven on master: "A sector admin's request for another sector's report answers 403."

## Acceptance criteria
- [ ] AC1 A sector admin and a sector chief get `403` on every route under `/admin/reports` for another sector, for a ward, also the one that their sector lies in, and for an id that does not exist. No refusal holds a name or a number of that area.
- [ ] AC2 The same callers get a success answer for their own sector, and nothing in it comes from another one.
- [ ] AC3 A new route under `/admin/reports` is tested without a change to the test, or fails it.
- [ ] AC4 `python3 scripts/check-exits.py --prove M10-2` says `proven`.

## Contract
None changes. Routes: `GET /admin/reports/summary`, `/admin/reports/issues`, `/admin/reports/performance`. Refusals are `{"error": {"code": "FORBIDDEN", "message": "…"}}`.

## Steps
What the tests must show; how is yours to decide.
1. **The routes**: take every `GET` under `/api/v1/admin/reports` from `specs/contracts/openapi.json`, the heat report too. Send the parameters that the file gives for it.
2. **Outside**: call each as both roles, with real rows in the other sector: issues, moves, members. Give them rare names, and search the raw answer. A sector in the same ward is one of them.
3. **Inside**: the same calls for the own sector, and without a parameter. The neighbour has ten times as many issues; compare the totals with a count by hand.
4. **Faults**, at least one per test: one route does not check, the check takes any sector of the same ward, a refusal turns into the caller's own area, the figures are read before the check and stand in the body.
5. In the row `M10-2` of `specs/requirements/exits.yaml`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not plant a fault that breaks the build. One text replaced in one file must make an assertion fail.
- Do not repeat the ward roles. PROOF-M9-2 (#545) has them.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M10-2
```
The last command must print `M10-2: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
