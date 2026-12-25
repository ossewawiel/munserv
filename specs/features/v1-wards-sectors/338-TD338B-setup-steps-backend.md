---
issue: 338
story: TD338B
title: "Setup steps are marked when they are really done"
platform: backend
status: pending
depends_on: [426, 428, 430]
touches: [backend/src/main/kotlin/com/munserv/pod, backend/src/main/kotlin/com/munserv/sectors, backend/src/main/resources/db/migration, specs/contracts/openapi.json]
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

# #338 · Setup steps are marked when they are really done (Backend)

Read `domain/README.md` and `domain/pod.md` (the table of setup steps) first. This handoff is complete on its own.

This is one of two handoffs for #338. The other, TD338W, is the web part and merges second. Write `Refs #338` in the PR body, not `Closes`.

`depends_on` B40 matters: its migration empties a new pod, and the backfill here must run after it. The other way round, a new pod would count as set up.

## Outcome
The setup status of a pod says what is really done, and a pod admin can read it.

## Acceptance criteria
- [ ] AC1 Backend: each setup step is marked complete when its real condition is met (boundaries drawn, wards and sectors configured, first admin created). Existing pods get a backfill.
- [ ] AC2 Backend: pod admins can read setup status, or the portal gets it from an endpoint they can call.

## Contract
`GET /api/v1/pod/status` (`getPodSetupStatus`) keeps its path, operation id, tag and body: `{"isComplete": false, "missingSteps": ["pod_boundaries", "wards_sectors"]}`. It now answers a pod admin too. Every other route in `PodController` still needs a pod chief.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/pod/api/PodSetupStepsTest.kt` (new; class annotations of `AdminManagementWardScopeTest`, `@Transactional`). Delete the rows of `pod_setup_steps` and set `pods.setup_completed_at` to null in the test, then:
   - `` `should mark each step when its own action succeeds` ``: save the name, the pod's boundary, a sector with a boundary, and an administrator through the API, and read the status after each. After the fourth, `isComplete` is true and `setup_completed_at` is set.
   - `` `should leave a step open when its action is refused` ``: an invalid boundary, an overlapping sector, an administrator with an email that is taken.
   - `` `should keep a step done when the sector is archived later` ``.
   - `` `should answer the status to a pod admin and refuse a ward chief` ``, and `GET /pod/settings` still gives the pod admin `403`.
2. `pod/service/PodBoundaryService.kt`: after a save, `podService.completeSetupStep(podId, SetupStep.POD_BOUNDARIES)`.
3. `sectors/service/SectorAdministrationService.kt`: after a save that leaves the sector active and with a boundary, `SetupStep.WARDS_SECTORS`. A ward alone does not finish the step.
4. `pod/service/PodAdministratorService.kt`: on `AdminResult.Created`, `SetupStep.FIRST_ADMIN` for the pod of `createdBy` (`PodIdResolver`). Creating the pod chief in `BootstrapService` does not count.
   Add one case to the unit test of each of the three services: marked on success, not called on a refusal.
5. `pod/api/PodSetupController.kt` (new): move `getSetupStatus` here from `PodController`, with `@RequireRole(AdminRole.POD_ADMIN)` on the class. The aspect runs the annotation on the class as well as the one on the method, so a method in `PodController` cannot ask for less. Move its cases from `PodControllerTest`.
6. `V0NN__backfill_setup_steps.sql` (the next free number on master): a pod that has a sector and an administrator who is not a pod chief was in use before the steps were real. Insert all four steps for it with `ON CONFLICT DO NOTHING`, and set `setup_completed_at` where it is null. The demo pod stays complete that way.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes. The description of the operation names the condition of each step.

## Do not
- Do not work out a step from the tables on each read. A step that is done stays done (`domain/pod.md`), also after the last sector is archived.
- Do not give `PodController` a lower role. Settings, logo and name stay with the pod chief.
- Do not add an "un-setup", a new step or a new route.
- Do not change the web. TD338W does.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A pod admin can read the setup status
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/getPodSetupStatus
  probe:
    method: GET
    path: /api/v1/pod/status
    expect_status: 200
    expect_body: missingSteps
  steps: [Read the answer in the automatic evidence.]
  expect: The answer is 200 and holds the list of missing steps.
  covers: [AC2]
- id: E2
  title: The demo pod counts as set up
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Settings/getPodSetupStatus
  probe:
    method: GET
    path: /api/v1/pod/status
    expect_status: 200
    expect_body: '"isComplete":true'
  steps: [Read the answer in the automatic evidence.]
  expect: The answer says that the setup is complete.
  covers: [AC1]
```
