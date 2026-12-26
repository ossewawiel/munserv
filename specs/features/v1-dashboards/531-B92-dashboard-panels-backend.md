---
issue: 531
story: B92
title: "The dashboard answer holds the lists and counts of each level"
platform: backend
status: pending
depends_on: [530, 430]
touches: [backend/src/main/kotlin/com/munserv/admin, backend/src/main/kotlin/com/munserv/issues/repository, backend/src/main/kotlin/com/munserv/messages, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC7]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B92 · The dashboard answer holds the lists and counts of each level (Backend)

Read `domain/README.md`, `domain/dashboard.md`, `domain/heat.md`, `domain/ground-admin.md` and `domain/message.md` first. This handoff is complete on its own.

B91 (#530) made `GET /admin/dashboard` answer for a pod, a ward or a sector. This story adds the panels d04 to d08, d10 and d12 of `specs/requirements/v1.md`. The map, d11, uses `GET /issues/map`.

## Outcome
One request brings everything a dashboard shows, apart from the map.

## Acceptance criteria
- [ ] AC1 For a pod and a ward, `childAreas` lists each child area with its open issues and its issues fixed this month, by name. A pod has its active wards and the active sectors without a ward; a ward has its active sectors.
- [ ] AC2 For a ward and a sector, `oldestIssues` and `hottestIssues` hold at most five open issues: those reported first, and those with the most heat. With equal heat the older one comes first.
- [ ] AC3 For a ward and a sector, `groundAdmins` gives for each active sector the number of active ground admins and the minimum in the sector's settings.
- [ ] AC4 For a sector, `issuesAwaitingVerification` counts the open issues with a pending verification, each once, and `membersAwaitingApproval` the members with the status `pending_approval`.
- [ ] AC5 On every level, `unreadActionMessages` counts the unread action messages of the caller, whatever area they look at. For a support grant it is 0.
- [ ] AC6 A panel that the level does not have is left out of the answer. A panel with nothing in it is an empty list or 0.
- [ ] AC7 The number of SQL statements depends neither on the number of issues nor on the number of child areas.

## Contract
New fields of `GET /api/v1/admin/dashboard`, beside those of B91 (#530):
```json
{"childAreas": [{"level": "sector", "id": "…", "name": "Ward 42 - Northcliff", "open": 4, "fixedThisMonth": 1}],
 "oldestIssues": [{"id": "…", "type": "street_light", "state": "in_progress", "heat": 45, "reportCount": 1, "address": "Corner of Doreen and Cross Roads", "daysOpen": 7, "sectorName": "Ward 42 - Northcliff"}],
 "hottestIssues": [],
 "groundAdmins": [{"sectorId": "…", "sectorName": "Ward 42 - Northcliff", "active": 1, "minimum": 2}],
 "issuesAwaitingVerification": 1, "membersAwaitingApproval": 0, "unreadActionMessages": 2}
```
| Field | pod | ward | sector |
|---|---|---|---|
| `unreadActionMessages` | yes | yes | yes |
| `childAreas` | yes | yes | no |
| `oldestIssues`, `hottestIssues`, `groundAdmins` | no | yes | yes |
| `issuesAwaitingVerification`, `membersAwaitingApproval` | no | no | yes |

`address` is left out when the issue has none. `daysOpen` counts whole days since `createdAt`, as the heat report does.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/admin/api/DashboardPanelsTest.kt` (new; set up as `AreaDashboardTest`, `@Transactional`). One test per criterion, with an archived ward, an archived sector, a sector without issues, seven open issues with equal and different heat, two pending verifications on one issue, a ground admin `on_hold`, a deleted member, and messages: unread, read, `view`, and one of another administrator. For AC6, compare the field names of each level as a whole set. For AC7, ask with 1 and with 20 child areas.
2. `backend/src/main/kotlin/com/munserv/issues/repository/IssueCountRepository.kt`: add `openAndFixedByChildArea(area, period)`: one query with a row for each child area, also when it has no issue. The fixed count follows the rule of `countMoves`.
3. `backend/src/main/kotlin/com/munserv/issues/repository/TopIssuesRepository.kt` (new): `oldest(area, limit)` and `hottest(area, limit)`, with the sector's name in the row. Order by `created_at, id` and by `heat DESC, created_at, id`. Use `COUNTED_ISSUE` and `Area.condition()`.
4. `backend/src/main/kotlin/com/munserv/admin/repository/AreaPeopleRepository.kt` (new, JDBC): `groundAdminsBySector(area)`, with the rule of `Member.isCurrentGroundAdmin` and `sector_settings.minimum_ground_admins`; `countIssuesAwaitingVerification(sectorId)`. For the members use `countPendingApproval` of B32 (#471) when it is on master, else add it here. A sector without a settings row gets `DEFAULT_MINIMUM_GROUND_ADMINS`; make that constant readable.
5. `messages/domain/MessageRepository.kt`: `countUnreadActionMessages(recipientId, recipientType)`: `unread`, with an action type that is not `view`. `MessageService` passes it on. Test: `MessageServiceTest`.
6. `admin/domain/DashboardStats.kt`: one sealed type for what each level adds, `PodPanels`, `WardPanels` and `SectorPanels`, so that a wrong combination cannot be built. `DashboardService` fills it. Test: `DashboardServiceTest`.
7. `admin/api/AdminResponse.kt`: map it to optional fields. Null fields are left out by `default-property-inclusion: non_null`; an empty list is sent.
8. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not send a reporter's name, id or phone number. No panel needs one.
- Do not load issues and sort them in Kotlin.
- Do not make a route for each panel. The dashboard has a time budget, and each request costs a trip.
- Do not count an archived ward or sector as a child area. Its issues stay in the totals of the area above.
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
  title: The sector admin gets the lists of the sector
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  probe:
    method: GET
    path: /api/v1/admin/dashboard
    expect_status: 200
    expect_body: [oldestIssues, hottestIssues, groundAdmins, issuesAwaitingVerification, membersAwaitingApproval, unreadActionMessages, '"minimum":2']
  steps:
    - Take a token for the sector admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: The answer has the oldest and hottest issues, the ground admins with a minimum of 2, both waiting counts and the unread messages.
  covers: [AC2, AC3, AC4, AC5]
- id: E2
  title: The pod admin gets one row for each ward and free sector
  as: pod_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/getAdminDashboard
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above and run it with both fields empty.
  expect: The answer lists Test Ward North and Ward 43 - Fairlands under childAreas, and has no oldestIssues.
  covers: [AC1, AC6]
```
