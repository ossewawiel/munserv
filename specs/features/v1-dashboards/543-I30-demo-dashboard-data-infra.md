---
issue: 543
story: I30
title: "The demo pod fills every dashboard panel"
platform: infra
status: pending
depends_on: [440, 531, 533]
touches: [scripts/dev-seed.py, scripts/console/accounts.yaml, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# I30 · The demo pod fills every dashboard panel (Infra)

Read `domain/README.md`, `domain/dashboard.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it; there is no infra implementer. The demo has no issue fixed in Northcliff, nobody who waits for approval and no duplicate to merge. The showcase runs `scripts/dev-seed.py` on its first start, so it gets the same.

## Outcome
Every role of the demo sees a full dashboard, and there is a duplicate to merge.

## Acceptance criteria
- [ ] AC1 After `scripts/dev-seed.py`, `GET /admin/dashboard` for the pod, for Test Ward North and for Northcliff has a number above 0 at fixed this month and an average days to fix, and no empty list.
- [ ] AC2 Northcliff has at least one member who waits for approval, one issue that waits for a verification, and one active ground admin against a minimum of 2.
- [ ] AC3 Thandi has reported the pothole at 45 Beyers Naude Drive a second time, a few metres away, so that a tester can merge it.
- [ ] AC4 A second run changes nothing. A run in a new month adds one fixed issue for that month. A run after the tester has merged the duplicate makes no new one.

## Contract
Routes as in `openapi.json`: `POST /issues` with a client id (`id`, from #411: the same id again answers `200` with the issue that it made), `PATCH /issues/{id}/state`, `POST /auth/register/web`, `GET /admin/dashboard`.

## Steps
1. `scripts/dev-seed.py`, `ensure_dashboard_data(api, admin, member)`, after the members and the ground admin:
   - **Fixed this month**: when `fixedThisMonth` of the sector is 0, report a street light as Thandi with the id `uuid5(NAMESPACE_URL, "munserv-demo-fixed-<year>-<month>")`, and take it through `confirmed`, `in_progress` and `fixed` as the sector admin. When a run stopped half way, go on from the state that the issue has.
   - **The duplicate**: report a pothole as Thandi at -26.1381, 27.9846 with a fixed id and the text `Same hole as at number 45`. The repeated id makes the second run harmless, also after a merge.
   - **Somebody who waits**: register Lerato Mokoena, `lerato.mokoena@example.com`, `+27821234570`, and leave her waiting. `409` means that she is there already. When #449 is on master, the registration needs the consent that `ensure_member` sends.
2. Print one line per step, `already …` when there is nothing to do. Update the text at the top of the file.
3. `scripts/console/accounts.yaml`, `other_member`: Thandi has reported two issues now. Look for checks that count on "reported nothing" with `grep -rn other_member scripts specs/features` and name them in the summary.
4. `infrastructure/CLAUDE.md`, the paragraph on `dev-seed.py`: one sentence. The card holds at most 80 lines.
5. Run it twice, then ask the dashboard as `pod_admin`, `ward_admin` and `sector_admin`, and put the three answers in the summary. Merge the duplicate, run it a third time, and look that no new report is there.

## Do not
- Do not write to the database. The script goes through the API, so the rules hold for the demo data too.
- Do not add seed rows in a migration. A real pod runs the same migrations.
- Do not add Lerato to `accounts.yaml`. She cannot log in.
- Do not merge the duplicate in the script. It is there for the tester.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 -m py_compile scripts/dev-seed.py
python3 scripts/dev-seed.py
python3 scripts/dev-seed.py
```
The database, Mailpit and the backend must run (`SPRING_PROFILES_ACTIVE=local,mailpit`). The second run prints only `already` lines. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
