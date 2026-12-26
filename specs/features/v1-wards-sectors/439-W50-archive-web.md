---
issue: 439
story: W50
title: "Pod admins archive wards and sectors and bring them back"
platform: web
status: pending
depends_on: [437, 431, 432]
touches: [web/src/features/wards-sectors, web/src/locales, design/registry]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W50 · Pod admins archive wards and sectors and bring them back (Web)

Read `domain/README.md`, `domain/ward.md` and `domain/sector.md` (both have a table on archiving) first. This handoff is complete on its own.

It extends the page of W48 (#437). `useUpdateWard` and `useUpdateSector` of W45 (#434) archive with `archived: true` and bring back with `archived: false`.

## Outcome
A pod admin can close a ward or a sector that is no longer used, and open it again.

## Acceptance criteria
- [ ] AC1 Before archiving, a dialog says what stops and what goes on in the sector, and asks to confirm.
- [ ] AC2 An archived ward or sector leaves the list, the map and the menu, and shows under a filter for archived ones.
- [ ] AC3 A ward with active sectors cannot be archived, and the page says which rule holds.
- [ ] AC4 An archived ward or sector can be brought back. When its place is taken, the page names what is in the way.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-wards-sectors/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the dialog for a sector, the dialog for a ward, a ward that still has sectors, the list of archived ones, that list when it is empty, and a return that the server refuses.

## Contract
Through W45. A `PUT` replaces everything, so send the `name`, `boundary` and `wardId` that were read. Refusals as a `SaveProblem`: `ward_has_sectors` with the names of the sectors; on a return `overlaps`, `outside`, or `invalid_input` when the sector's ward is archived.

## Steps
1. `web/src/features/wards-sectors/components/ArchiveDialog.tsx` (new), on `ConfirmDialog`. For a sector it says, in this order: nobody can register or report there any more; its members keep their account; open issues can still be finished; it can be brought back. For a ward: it leaves the lists, and its administrators keep their account. Test: `ArchiveDialog.test.tsx`: both texts, and nothing is sent before the confirmation.
2. `WardsSectorsPage.tsx`: the action to archive on each active row, and a filter for archived ones in the address (`?archived=true`), through the `filterPanel` or tabs of `DataTableCard`. Archived rows carry an action to bring them back, and no other. Their outline does not show on the map. Test: the filter, the row that moves after an archive, and the row that comes back.
3. A ward with active sectors: the action opens the dialog with the names of the sectors and no way to confirm. The page knows them already. The refusal of the server uses the same text. Test: both.
4. A return that is refused shows the `SaveProblemAlert` of W48 above the list. Test: `overlaps` with a name.
5. `web/src/locales/{en,af,zu}/translation.json` under `wardsSectors.archive.*`, and stories for each state. Take the baselines from CI.

## Do not
- Do not use the word "delete". Nothing is deleted.
- Do not archive the sectors of a ward together with it.
- Do not offer to change an archived ward or sector. Bring it back first.
- Do not work out in the browser whether a return fits. Ask the server.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Archiving a sector explains itself
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Create a small sector on free ground, then choose Archive on it.
    - Read the dialog, then confirm.
    - Turn on the filter for archived ones.
  expect: The dialog says what stops and what goes on, and the sector moves from the normal list to the archived one.
  covers: [AC1, AC2]
- id: E2
  title: A sector comes back, unless its place is taken
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors?archived=true
  steps:
    - Draw another sector over the place of the archived one.
    - Bring the archived sector back and read the answer.
    - Archive the other sector, then bring the first one back again.
  expect: The first try names the sector in the way, and the second try works.
  covers: [AC4]
- id: E3
  title: A ward with sectors stays
  as: pod_admin
  services: [db, backend, web]
  url: http://localhost:3000/wards-sectors
  steps:
    - Choose Archive on a ward that has a sector.
  expect: The page names the sectors that must go first, and offers no way to confirm.
  covers: [AC3]
```
