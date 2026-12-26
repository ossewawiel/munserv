---
issue: 442
story: PROOF-M4-1
title: "Prove exit M4-1: an empty database reaches setup complete through the portal"
platform: backend
status: pending
depends_on: [426, 428, 430, 338, 434, 437, 438]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/pod, web/src/features/wards-sectors]
ui: false
user_facing: false
proves: "M4-1"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M4-1 · Prove exit M4-1: an empty database reaches setup complete through the portal (Backend)

Read `domain/README.md`, `domain/pod.md`, `domain/bootstrap.md` and `domain/boundary.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M4-1 is proven on master: "A fresh pod reaches setup complete from an empty database through the portal alone, drawing its boundaries there."

## Acceptance criteria
- [ ] AC1 From an empty database without demo data, only calls that the portal makes take the pod from the super user's login to a complete setup status.
- [ ] AC2 Each setup step is open until its own action succeeds, and a refused action leaves it open.
- [ ] AC3 In the portal, a boundary drawn on the map with clicks is what the server receives, for the pod and for a sector, and each open step leads to the screen that finishes it.
- [ ] AC4 A person can register in the sector that was drawn.
- [ ] AC5 `python3 scripts/check-exits.py --prove M4-1` says `proven`.

## Contract
None changes. The portal's calls, in order: `POST /auth/admin/login`, the bootstrap route for the pod chief, the two onboarding routes, `PATCH /pod/settings`, `PUT /pod/boundary`, `POST /pod/sectors`, `POST /pod/administrators`, and `GET /pod/status` after each.

## Steps
What the tests must show; how is yours to decide. No test here runs a browser against the real backend. So the proof has two halves that meet in the request bodies: the backend half sends what the web half shows the portal to send.
1. **The empty database.** A Spring context with a new container and `spring.flyway.placeholders.demo-data=remove`. First show that there is no ward, sector, member or administrator. No test may write a row with SQL: everything goes through the API, as the portal does it. The pod chief's password comes from the captured mail.
2. **The path.** Super user, pod chief, password, profile, name, outline, one sector, one administrator. `GET /pod/status` names exactly the steps that are left after each, and is complete at the end. No ward is needed.
3. **Refusals.** An outline that crosses itself, a sector outside the pod, and an administrator whose email is taken leave their steps open.
4. **The use of it.** A person registers in the sector that was drawn, and the pod chief approves them.
5. **The portal** (web tests with the fake server). For a pod with every step open, the dashboard shows a banner for each, and each banner leads to a page that can finish the step. On the pages for the outline and for a sector, clicks on the map and Save send a body with exactly the clicked corners, in order, latitude and longitude not swapped. After the save, the banner is gone. Render the real pages with their routes, not the editor alone.
6. **Faults**, at least one per test, each a mistake a person could make. For example: a step that is never marked, a step that is marked on a refusal, a demo row that the migration forgets, latitude and longitude swapped in the editor, a banner that leads to a page the pod chief may not open.
7. In the row `M4-1`, name the tests and faults and remove `missing`.

## Do not
- Do not change app code, `openapi.json` or a handoff other than this one. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.
- Do not use the demo accounts or the ids of the demo data. The exit is about a pod that has neither.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd ../web && pnpm lint && pnpm typecheck && pnpm test:run
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M4-1
```
The last command must print `M4-1: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
