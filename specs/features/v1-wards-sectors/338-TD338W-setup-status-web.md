---
issue: 338
story: TD338W
title: "The portal shows the real setup status"
platform: web
status: pending
depends_on: [TD338B]
touches: [web/src/shared/hooks, web/src/features/pod-settings, web/src/features/pod-chief, web/src/test/mocks]
ui: false
user_facing: true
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

# #338 · The portal shows the real setup status (Web)

Read `domain/README.md` and `domain/pod.md` (the table of setup steps) first. This handoff is complete on its own.

This is the second of two handoffs for #338, so write `Closes #338` in the PR body. `usePodSetup` already reads the wards and sectors from the server. Only the completion is still assumed.

## Outcome
A pod chief of a new pod sees what is left to set up, and sees each step go away when it is done.

## Acceptance criteria
- [ ] AC1 Web: `usePodSetup` reads `isComplete` and `missingSteps` from the server, and `SETUP_ASSUMED_COMPLETE` is removed.

## Contract
`GET /api/v1/pod/status` (`getPodSetupStatus`), pod admin or higher:
```json
{"isComplete": false, "missingSteps": ["pod_boundaries", "wards_sectors", "first_admin"]}
```

## Steps
1. `web/src/features/pod-settings/{types,api,hooks}.ts`: `PodSetupStatusResponse`, `podSettingsApi.getSetupStatus()` and `usePodSetupStatus({ enabled })` with the key `podSettingsKeys.status = ['pod', 'status']`. Test: `hooks.test.tsx`.
2. `web/src/test/mocks/handlers.ts`: `GET */pod/status` answers complete, as the demo pod does.
3. `web/src/shared/hooks/usePodSetup.ts`: take `isComplete` and `missingSteps` from step 1, and delete `SETUP_ASSUMED_COMPLETE`. While the status loads, `isLoading` is true. When it cannot be read, treat the pod as complete with no missing steps: a failed call must not tell a running pod that it is not set up. Test (`usePodSetup.test.ts`): an open status, a complete one, a failed one, and no call for a role below pod admin.
4. `web/src/features/pod-chief/components/SetupBanners.tsx`: show a step only to someone who can do it. A pod admin sees `wards_sectors` and nothing else; a pod chief sees all four. Test: `SetupBanners.test.tsx`, both roles.
5. `web/src/features/pod-chief/hooks.ts` and `web/src/features/pod-settings/hooks.ts`: creating an administrator and saving the pod's name read the status again (`podSettingsKeys.status`). Test: one case each.
6. Go through the pages that use `usePodSetup` (`Sidebar`, `DashboardPage`, `PodAdministratorsPage`, `CreatePodAdminDialog`, `PodSettingsPage`, `ReportsPage`) with an open status. Add one test to `DashboardPage.test.tsx`: the banners show, and go away after the status changes.

## Do not
- Do not add a screen or change how a banner looks. The links of the banners change in W48 (#437).
- Do not call the status for a role below pod admin. It answers `403`.
- Do not work out the steps from the list of sectors. The server owns them.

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
  title: The demo pod shows no setup banner
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - Log in as the pod chief.
    - Look at the top of the dashboard and at the menu.
  expect: No banner asks for setup, and the menu shows Pod Administrators.
  covers: [AC1]
- id: E2
  title: An open step shows a banner
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "DELETE FROM pod_setup_steps WHERE step = ''first_admin''"`'
    - Log in as the pod chief and look at the top of the dashboard.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "INSERT INTO pod_setup_steps (pod_id, step) SELECT id, ''first_admin'' FROM pods"`'
    - Load the page again.
  expect: One banner asks for the first administrator, and it is gone after the second command.
  covers: [AC1]
```
