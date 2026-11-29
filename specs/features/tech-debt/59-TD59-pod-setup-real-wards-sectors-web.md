---
issue: 59
story: TD59
title: "Portal menus list the pod's real wards and sectors"
platform: web
status: completed
depends_on: [59-TD59-pod-wards-endpoint-backend]
touches: [web/src/shared/hooks, web/src/features/pod-settings, web/src/features/pod-chief, web/src/features/reports, web/src/test/mocks]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - web/src/test/mocks/handlers.ts
  - web/src/features/pod-settings/types.ts
  - web/src/features/pod-settings/api.ts
  - web/src/features/pod-settings/api.test.ts
  - web/src/features/pod-settings/hooks.ts
  - web/src/features/pod-settings/hooks.test.tsx
  - web/src/features/pod-settings/PodSettingsPage.stories.tsx
  - web/src/shared/hooks/usePodSetup.ts
  - web/src/shared/hooks/usePodSetup.test.ts
  - web/src/features/pod-chief/components/CreatePodAdminDialog.test.tsx
  - web/src/features/reports/ReportsPage.stories.tsx
tests_added:
  - "web/src/features/pod-settings/api.test.ts: should return the pod's wards"
  - "web/src/features/pod-settings/hooks.test.tsx: should return wards when enabled"
  - "web/src/features/pod-settings/hooks.test.tsx: should not request wards when disabled"
  - "web/src/features/pod-settings/hooks.test.tsx: should return sectors as id and name"
  - "web/src/shared/hooks/usePodSetup.test.ts: should not request wards when user is sector admin"
  - "web/src/shared/hooks/usePodSetup.test.ts: should return the pod's wards from the server"
  - "web/src/shared/hooks/usePodSetup.test.ts: should return sectors from the server as id and name"
  - "web/src/shared/hooks/usePodSetup.test.ts: should hide area dashboards when pod has no wards or sectors"
  - "web/src/shared/hooks/usePodSetup.test.ts: should keep pod admins visible while lists load"
---

# TD59 · Portal menus list the pod's real wards and sectors (Web)

Read `domain/README.md`, `domain/ward.md` and `domain/sector.md` first. This handoff is complete on its own. Start only after `59-TD59-pod-wards-endpoint-backend.md` is merged. Title `fix(web): usePodSetup reads real wards and sectors (#59)`; the PR body says `Plan step: S30` and `Closes #59`.

## Outcome
Pod chiefs and pod admins see the wards and sectors the pod really has in the Ward Dashboards, Sector Dashboards and Reports menus, the reports scope names and the pod administrator ward lists.

## Acceptance criteria
- [ ] AC1: Web: `usePodSetup` uses React Query against the real endpoint(s); mock data removed; existing tests updated with MSW handlers
- [ ] AC2: Sidebar and dashboard submenus reflect real pod configuration

Scope, fixed: only `wards` and `sectors` become real. `isComplete` and `missingSteps` stay "setup complete" on purpose: the backend never marks `pod_boundaries`, `wards_sectors` or `first_admin` done, so reading `GET /pod/status` would hide Pod Administrators and replace the pod chief dashboard with setup banners in every pod. Finishing the setup steps is tracked in #338.

## Visual (ui stories only)
None. No screen changes shape: the same menus show, filled from the server. A pod without wards hides Ward Dashboards, as the code already does for an empty list.

## Contract
- `GET /api/v1/pod/wards` (`listPodWards`, pod_admin or higher) → `PodWardListResponse { items: PodWardResponse[] }`, item `{ id: string, name: string }`, ordered by name (made true by the backend story).
- `GET /api/v1/sectors` (`listSectors`, public) → `SectorsListResponse { items: SectorResponse[] }`, item `{ id: string, name: string, center: { latitude: number, longitude: number } }`. Already called by `authApi.getSectors` in `web/src/features/auth/api.ts`.

## Steps
1. `web/src/test/mocks/handlers.ts`: add `http.get('*/pod/wards', ...)` returning `{ items: [{ id: '550e8400-e29b-41d4-a716-446655440030', name: 'Test Ward North' }] }` (the seeded ward). Leave the `*/sectors` handler as it is; auth tests read its names. Test: step 3.
2. `web/src/features/pod-settings/types.ts`: add `interface PodWard { id: string; name: string }` and `interface PodWardListResponse { items: PodWard[] }`.
3. `web/src/features/pod-settings/api.ts`: add `listWards: () => apiClient.get<PodWardListResponse>('/pod/wards').then((r) => r.data.items)`. Test: `web/src/features/pod-settings/api.test.ts` `should return the pod's wards`.
4. `web/src/features/pod-settings/hooks.ts`: add `wards: ['pod', 'wards'] as const` to `podSettingsKeys`; `usePodWards({ enabled })` (`staleTime` 5 minutes); `usePodSectors({ enabled })` with `queryKey: ['sectors']` and `queryFn: authApi.getSectors` (the key `useSectors` in `features/auth/hooks.ts` uses, so they share one cache entry; map to `{ id, name }` with `select`, never in `queryFn`). Do not import `features/auth/hooks`: `PodAdministratorsPage.test.tsx` and `DashboardLayout.test.tsx` mock that module. Test: `web/src/features/pod-settings/hooks.test.tsx` `should return wards when enabled`, `should not request wards when disabled` (count requests in a `server.use` handler), `should return sectors as id and name`.
5. `web/src/shared/hooks/usePodSetup.ts`: call `usePodWards` and `usePodSectors` with `enabled: isPodLevel`. Delete `mockStatus`, the MVP sentence and both `Tracked in #59` lines. Add `const SETUP_ASSUMED_COMPLETE = { isComplete: true, missingSteps: [] as SetupStep[] }` with a one-line comment citing #338. Pod level: `status` is never null; it is `{ ...SETUP_ASSUMED_COMPLETE, wards: wards.data ?? [], sectors: sectors.data ?? [] }`, so menus fill in after loading and the dashboard never flashes banners. `isLoading` is true while either query loads. A failed query gives an empty list. Keep `PodSetupStatus`, `PodSetupState` and `SetupStep` exported unchanged.
6. `web/src/shared/hooks/usePodSetup.test.ts`: render through a `QueryClientProvider` wrapper (`retry: false`), keep the `useAuth` mock, drop every fetch stub. Tests: keep the four non-pod-level cases and add `should not request wards when user is sector admin`; `should return the pod's wards from the server` (exact `Test Ward North` and id); `should return sectors from the server as id and name` (exact `sector-1` / `Ward 42`); `should hide area dashboards when pod has no wards or sectors` (`server.use` both empty); `should keep pod admins visible while lists load`.
7. `web/src/features/pod-chief/components/CreatePodAdminDialog.test.tsx`: the dialog now needs a `QueryClient`; wrap `render` and `rerender` in a `QueryClientProvider` helper. No assertion changes.
8. `web/src/features/reports/ReportsPage.stories.tsx`: the old mock named the sectors `Ward 42 - Northcliff` / `Ward 43 - Fairlands` and the Reports menu shows them in the baselines. Add to `meta` a `beforeEach` that calls `worker.use(http.get('*/sectors', ...))` (`worker` from `@/test/mocks/browser`) with those two names and ids `550e8400-e29b-41d4-a716-446655440001` / `...0002`, so the screenshots stay identical. In `web/src/features/pod-settings/PodSettingsPage.stories.tsx` change the comment "usePodSetup's mock data always returns one ward" to "the shared MSW handler returns one ward".

## Do not
- Do not call `GET /api/v1/pod/status` or change `isComplete` / `missingSteps` (see Scope).
- Do not use `useEffect`/`useState` for these lists, or `vi.mock` the hooks in `usePodSetup.test.ts`; the data path under test is MSW.
- Do not change the shared `*/sectors` handler, `Sidebar.tsx` or `DashboardPage.tsx`; they already read `status.wards` / `status.sectors`.
- Do not re-record visual baselines; CI's visual job must pass with no PNG change.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Pod chief sees the pod's wards and sectors under Reports
  as: pod_chief
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/reports/general
  page: {expect_text: [Test Ward North, Ward 42 - Northcliff, Ward 43 - Fairlands]}
  steps:
    - Log in as the pod chief.
    - Open Reports in the menu.
  expect: The Reports menu lists General, Test Ward North, Ward 42 - Northcliff and Ward 43 - Fairlands.
  covers: [AC2]
- id: E2
  title: A ward added in the database shows up in the menu
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/dashboard
  steps:
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"INSERT INTO wards (id, pod_id, name) VALUES ('550e8400-e29b-41d4-a716-446655440039', '550e8400-e29b-41d4-a716-446655440000', 'Eyeball Ward South')\"`"
    - Log in as the pod chief and reload the page.
    - Open Ward Dashboards in the menu.
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"DELETE FROM wards WHERE id = '550e8400-e29b-41d4-a716-446655440039'\"`"
  expect: Ward Dashboards lists Eyeball Ward South next to Test Ward North.
  covers: [AC1, AC2]
- id: E3
  title: Pod admin sees the same menus
  as: pod_admin
  auto: true
  services: [db, backend, web]
  url: http://localhost:3000/reports/general
  page: {expect_text: [Test Ward North, Ward 43 - Fairlands]}
  steps:
    - Log in as the pod admin.
    - Open Reports in the menu.
    - Open Sector Dashboards in the menu.
  expect: Both menus show the same wards and sectors as for the pod chief.
  covers: [AC1, AC2]
```
