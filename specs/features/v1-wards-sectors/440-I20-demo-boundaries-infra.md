---
issue: 440
story: I20
title: "The demo pod has boundaries, and Northcliff lies in Test Ward North"
platform: infra
status: pending
depends_on: [430, 254, 379]
touches: [scripts/dev-seed.py, infrastructure/CLAUDE.md, domain/ward.md]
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

# I20 · The demo pod has boundaries, and Northcliff lies in Test Ward North (Infra)

Read `domain/README.md`, `domain/boundary.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own. The main session builds it; there is no infra implementer.

Both demo sectors have no ward. After #254 that puts them outside every ward, so the demo ward accounts can do nothing. The showcase runs `scripts/dev-seed.py` on its first start, so it gets the same.

## Outcome
The demo ward admin has a sector to work in, and one outside the ward to be refused on.

## Acceptance criteria
- [ ] AC1 After `scripts/dev-seed.py`, the pod, Test Ward North and both demo sectors have a boundary.
- [ ] AC2 `Ward 42 - Northcliff` lies in Test Ward North, and `Ward 43 - Fairlands` in no ward.
- [ ] AC3 The demo ward admin can open an issue of Northcliff and change its state, and gets `403` for one of Fairlands.
- [ ] AC4 A second run changes nothing, and a boundary that a person changed stays.

## Contract
`GET /pod/boundaries`, `PUT /pod/boundary` (pod chief), `PUT /pod/wards/{id}` and `PUT /pod/sectors/{id}` (pod admin), as B42 (#428), B43 (#429) and B44 (#430) wrote them in `openapi.json`. The boxes, as west to east and south to north:
| What | Longitude | Latitude |
|---|---|---|
| Pod | 27.940 to 28.060 | -26.170 to -26.095 |
| Test Ward North | 27.955 to 28.000 | -26.155 to -26.115 |
| Ward 42 - Northcliff | 27.960 to 28.000 | -26.150 to -26.120 |
| Ward 43 - Fairlands | 28.000 to 28.040 | -26.150 to -26.110 |

## Steps
1. `scripts/dev-seed.py`: `ensure_boundaries(api, chief, pod_admin)`, called before the members are made. Read `GET /pod/boundaries` first. Save, in this order and only where no boundary exists yet: the pod, the ward, Northcliff with the ward's id, Fairlands without a ward. A sector that already has a boundary keeps its boundary, its name and its ward.
2. The tokens come from `admin_token` with `pod_chief` and `pod_admin` of `scripts/console/accounts.yaml`. Print one line per step, `already …` when there is nothing to do, as the other steps do. Update the text at the top of the file.
3. `infrastructure/CLAUDE.md`, the paragraph on `dev-seed.py`: it also draws the demo boundaries and puts Northcliff in the ward.
4. Run the script twice against the development stack, then check by hand: `ward_admin` can change the state of an issue of Northcliff. Then check the `403` on an issue of Fairlands; `GET /issues?sectorId=…0002` finds one. Put the answers in the summary.

## Do not
- Do not link the ward in a migration. `AdminManagementWardScopeTest` and others need the sectors without a ward.
- Do not write to the database directly. The script goes through the API, so the rules hold for the demo data too.
- Do not draw over a boundary that somebody changed.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 -m py_compile scripts/dev-seed.py
python3 scripts/dev-seed.py
python3 scripts/dev-seed.py
```
The database, Mailpit and the backend must run (`SPRING_PROFILES_ACTIVE=local,mailpit`). The second run prints only `already` lines. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
