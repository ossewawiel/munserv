---
issue: 434
story: W45
title: "The portal can read and save wards, sectors and boundaries"
platform: web
status: pending
depends_on: []
touches: [web/src/features/wards-sectors, web/src/test/mocks, domain]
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

# W45 · The portal can read and save wards, sectors and boundaries (Web)

Read `domain/README.md` and `domain/boundary.md` first. This handoff is complete on its own.

No screen calls these hooks yet. W48 (#437), W49 (#438) and W50 (#439) do. The backend stories B42 (#428), B43 (#429) and B44 (#430) build the routes; when they are on master, check the types against `specs/contracts/openapi.json`.

## Outcome
A screen can read and save every boundary through typed hooks, and learns in a typed way why a save was refused.

## Acceptance criteria
- [ ] AC1 Hooks read the boundaries and save the pod boundary, a ward and a sector, with types that match the contract.
- [ ] AC2 After a save, the lists of wards, sectors, boundaries and the setup status are read again.
- [ ] AC3 Each error code of the contract becomes a typed error with the names it carries. An unknown error becomes one general error.
- [ ] AC4 The mock server answers all routes, and lint, typecheck, tests and build pass.

## Contract
`GET /api/v1/pod/boundaries`:
```json
{"pod": {"id": "…", "name": "Town pod", "boundary": [{"latitude": -26.17, "longitude": 27.94}]},
 "wards": [{"id": "…", "name": "Ward 42", "archived": false, "boundary": []}],
 "sectors": [{"id": "…", "name": "Northcliff", "wardId": "…", "archived": false, "center": {"latitude": -26.13, "longitude": 27.98}, "boundary": []}]}
```
`boundary` holds the corners in order, the first not repeated. `boundary` and `wardId` are absent when there is none.
- `PUT /pod/boundary` `{"boundary": […]}` answers with `pod`.
- `POST /pod/wards` `{"name", "boundary"?}` and `PUT /pod/wards/{id}` `{"name", "boundary"?, "archived"}` answer with a ward.
- `POST /pod/sectors` `{"name", "wardId"?, "boundary"}` and `PUT /pod/sectors/{id}` `{"name", "wardId"?, "boundary"?, "archived"}` answer with a sector. A `PUT` replaces everything: what is left out is taken away.

A refusal is `{"error": {"code", "message", "details"}}`. `400`: `VALIDATION_ERROR`, or `INVALID_BOUNDARY` with `details.reason` `too_few_corners`, `too_many_corners`, `crosses_itself` or `too_small`. `409`: `NAME_TAKEN`, or `BOUNDARY_OUTSIDE`, `BOUNDARY_OVERLAPS`, `BOUNDARY_EXCLUDES`, `WARD_HAS_SECTORS`, each with `details.names`.

## Steps
1. `web/src/features/wards-sectors/types.ts` (new): `Boundary` as `readonly GeoPoint[]` (`GeoPoint` from `@/shared/types/common`), `PodBoundaries`, `WardOutline`, `SectorOutline`, the request types, `BOUNDARY_PROBLEMS` as an `as const` array with its union, and `SaveProblem`: a union on `kind` with `invalid_boundary` (and its problem), `name_taken`, `outside`, `overlaps`, `excludes`, `ward_has_sectors` (each with `names`), `invalid_input` and `unknown`.
2. `web/src/features/wards-sectors/saveProblem.ts` (new): `toSaveProblem(error: unknown): SaveProblem`. Read the body with a guard, never with a cast. Test: `saveProblem.test.ts`, one case per code, a network error, a body without `details`, and an unknown code.
3. `web/src/features/wards-sectors/api.ts` (new): the six calls through `apiClient`. Test: `api.test.ts`, the path and the body of each.
4. `web/src/features/wards-sectors/hooks.ts` (new): `useBoundaries()` with the key `['pod', 'boundaries']`, and `useSavePodBoundary`, `useCreateWard`, `useUpdateWard`, `useCreateSector`, `useUpdateSector`. Each save invalidates `['pod', 'boundaries']`, `['pod', 'wards']`, `['sectors']` and `['pod', 'status']`; the last is the key of TD338W (#338). Test: `hooks.test.tsx`, that each save makes the lists load again, and that a refusal does not.
5. `web/src/test/mocks/handlers.ts`: the six routes, with the demo pod, `Test Ward North` and the two demo sectors. The saves answer with what was sent. A refusal is up to each test.
6. `domain/boundary.md`, code names, and `domain/language.yaml`, `boundary.code.typescript`: `Boundary` and `PodBoundaries`.

## Do not
- Do not add a component, a page or a route.
- Do not turn the corners around or into GeoJSON. Leaflet takes `[latitude, longitude]`, and W47 does that.
- Do not write a message for a person here. The screens translate a `SaveProblem`.
- Do not save optimistically. The server may refuse, and then the drawing must stay as it was.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
