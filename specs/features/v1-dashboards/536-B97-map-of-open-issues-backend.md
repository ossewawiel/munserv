---
issue: 536
story: B97
title: "The map route can answer with open issues only"
platform: backend
status: pending
depends_on: [472]
touches: [backend/src/main/kotlin/com/munserv/issues, specs/contracts/openapi.json]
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

# B97 · The map route can answer with open issues only (Backend)

Read `domain/README.md`, `domain/issue-state.md` and `domain/issue.md` first. This handoff is complete on its own.

B33 (#472) built `GET /issues/map` with a filter for one state. The dashboard's map (d11) and the choice of a main issue need all four open states, in one request that is cut at 500.

## Outcome
One request gives the open issues of a sector or of a piece of map.

## Acceptance criteria
- [ ] AC1 With `open=true`, `GET /issues/map` answers with issues in an open state only, and `total` counts only those.
- [ ] AC2 It works together with the sides of the map, `sectorId`, `type` and `state`. An issue must fit all of them, so `open=true` with `state=fixed` answers with an empty list.
- [ ] AC3 Without the parameter, or with `open=false`, the answer is as before.

## Contract
`GET /api/v1/issues/map` gains the optional query parameter `open` (boolean, default false). The answer keeps its shape: `{"items": IssueSummaryResponse[], "total": number}`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/issues/api/IssueMapTest.kt` (from #472): one issue in each of the seven states, and one test per criterion. For AC1 compare with `IssueState.isOpen`, so that a new state cannot be forgotten.
2. `backend/src/main/kotlin/com/munserv/issues/api/IssueMapController.kt`: the parameter, with a description. Turn it into the set of states that `IssueListFilter` holds: the open states, cut with `state` when that is given. An empty cut answers an empty list without a query.
3. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not write the open states into the SQL or the controller. `IssueState.isOpen` is the list.
- Do not change `GET /issues`. No screen of this milestone needs it there.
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
  title: Only open issues come back
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listIssuesOnMap
  probe:
    - {method: GET, path: "/api/v1/issues/map?sectorId=550e8400-e29b-41d4-a716-446655440001&open=true", expect_status: 200, expect_body: ['"items":[{', '"total"']}
    - {method: GET, path: "/api/v1/issues/map?open=true&state=fixed", expect_status: 200, expect_body: ['"items":[]', '"total":0']}
  steps:
    - Take a token for the pod admin and paste it under Authorize.
    - Open the address above and run it with sectorId 550e8400-e29b-41d4-a716-446655440001 and open true.
    - Run it with open true and state fixed.
  expect: The first answer lists only open issues of Northcliff, and the second is empty.
  covers: [AC1, AC2]
- id: E2
  title: Without the new field nothing changed
  as: pod_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/listIssuesOnMap
  probe:
    method: GET
    path: /api/v1/issues/map?state=fixed
    expect_status: 200
    expect_body: ['"state":"fixed"']
  steps:
    - Run the address above with state fixed and nothing else.
  expect: The answer lists the fixed issue in Fairlands.
  covers: [AC3]
```
