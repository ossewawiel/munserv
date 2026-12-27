---
issue: 258
story: FIX258
title: "override-state needs a sector chief, obeys the legal transitions and writes history"
platform: backend
status: completed
depends_on: [254, 255]
touches: [backend/src/main/kotlin/com/munserv/verification, specs/contracts/openapi.json, domain/issue-state.md, domain/verification.md]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/verification/api/VerificationController.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationResult.kt
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/test/kotlin/com/munserv/issues/api/IssueAdminEndpointsAccessTest.kt
  - backend/src/test/kotlin/com/munserv/issues/api/IssueSectorScopeAccessTest.kt
  - backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt
  - domain/issue-state.md
  - domain/verification.md
  - specs/contracts/openapi.json
tests_added:
  - "IssueAdminEndpointsAccessTest: should answer 403 and change nothing when a sector admin calls override-state"
  - "IssueAdminEndpointsAccessTest: should answer 422 and change nothing when a sector chief overrides to an illegal state"
  - "IssueAdminEndpointsAccessTest: should move the state, write history and expire pending verifications when a sector chief overrides"
  - "VerificationServiceTest.AdminOverrideState: should expire pending verifications when the transition is legal"
  - "VerificationServiceTest.AdminOverrideState: should return InvalidTransition and expire nothing when the transition is illegal"
  - "VerificationServiceTest.AdminOverrideState: should return Forbidden and expire nothing when the issue is outside the area"
---

# #258 · override-state obeys the domain (Backend)

Read `domain/README.md`, `domain/issue-state.md`, `domain/verification.md` and `domain/admin-role.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

It uses `IssueService.updateState` with `AdminActor` from #254, and the history actors from #255. The decision to keep the endpoint is made; do not reopen it.

## Outcome
A sector chief or higher can settle an issue without waiting for a ground admin, by one legal move that leaves a history row; today any sector admin can jump to any state and leave no trace.

## Acceptance criteria
- [ ] AC1 A `sector_admin`, and a support grant with that role, gets `403` `FORBIDDEN` from `POST /issues/{issueId}/override-state`. The issue, its history and its pending verifications stay unchanged.
- [ ] AC2 A `sector_chief` who asks for a move that `domain/issue-state.md` does not list gets `422` `INVALID_STATE_TRANSITION`. Nothing changes, and pending verifications stay `pending`.
- [ ] AC3 A legal move by a `sector_chief` answers `200` `{ "status": "updated" }`, changes the state and writes one history row with `changed_by` set to the chief.
- [ ] AC4 The same call sets the issue's pending verifications to `expired`, in the same transaction. A support grant with the `sector_chief` role succeeds too, and its row has `changed_by_grant_id`.
- [ ] AC5 A chief outside the issue's area still gets `403` (#254), and `specs/contracts/openapi.json` lists `422` and the new floor.

## Contract
`overrideIssueState` gains a `422` response, with the same `{ error: { code: INVALID_STATE_TRANSITION, message } }` body as `updateIssueState`. Its description changes. The request and the `200` body do not. No client calls the endpoint.

## Steps
Write step 1 first. Run it and see the refusal cases fail with `200`.
1. `backend/src/test/kotlin/com/munserv/issues/api/IssueAdminEndpointsAccessTest.kt`. Give `overrideState` a `state` parameter with the default `confirmed`; `fixed` is not legal from `reported`.
   - New: `` `should answer 403 and change nothing when a sector admin calls override-state` ``, with `assertRefusedAndNothingChanged` and admin `…0020`.
   - New: `` `should answer 422 and change nothing when a sector chief overrides to an illegal state` ``: chief `…0021`, a pending verification, `closed` from `reported`. Compare the state, history and verification rows with a snapshot.
   - New: `` `should move the state, write history and expire pending verifications when a sector chief overrides` ``: one new row, `changed_by` `…0021`, verification `expired`.
   - Change `` `should answer 200 on all three when the token is an admin` ``: `…0020` runs only the first two calls. The other five also run the override, and end in `confirmed` with their id in `changed_by`.
   - Change `` `should answer 200 when a support grant calls request-verification or override-state` ``: a `SECTOR_ADMIN` grant gets `403` on the override, and a `SECTOR_CHIEF` grant gets `200`. A pod holds one active grant, so revoke the first before you create the second.
2. `backend/src/main/kotlin/com/munserv/verification/service/VerificationResult.kt`: add `InvalidTransition(from: IssueState, to: IssueState)`.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`, `adminOverrideState`: call `issueService.updateState(issueId, newState, actor)` first, and only on `Success` expire the pending verifications. Map `NotFound`, `InvalidTransition`, `Unauthorized` (to `Forbidden`) and `ValidationError`. Delete the direct load, the area check from #254 and the save: `updateState` does all three. Update the KDoc. Test: `VerificationServiceTest.AdminOverrideState`: `` `should expire pending verifications when the transition is legal` ``, `` `should return InvalidTransition and expire nothing when the transition is illegal` ``, `` `should return Forbidden and expire nothing when the issue is outside the area` ``, and the existing not-found case.
4. `backend/src/main/kotlin/com/munserv/verification/api/VerificationController.kt`:
   - `overrideState`: `@RequireRole(AdminRole.SECTOR_CHIEF)`. Description: "A sector chief or higher moves the issue to a legal next state without a ground admin. Writes the state history and expires pending verifications."
   - Add `ApiResponse(responseCode = "422", description = "Invalid state transition")`, and "sector chief" to the `403` text.
   - Map `InvalidTransition` to `422` with the message format of `IssueController.updateIssueState`. The other three `when` blocks are exhaustive, so give them the same branch through one private helper.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/issue-state.md`, Invariants: add "A sector chief or higher may override: the same legal transitions and the same history row, and the issue's pending verifications expire." `domain/verification.md`, Values: after the status row, add the line "`expired` is set when a sector chief overrides the issue's state."

## Do not
- Do not remove the endpoint, add a force flag, or allow a state outside `canTransitionTo`.
- Do not expire verifications before the transition is accepted.
- Do not change `PATCH …/state`. It stays at `sector_admin` and does not expire verifications.
- Do not add a `note` field to the request.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A sector admin cannot override
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/overrideIssueState
  probe: {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/override-state, body: {state: confirmed}, expect_status: 403, expect_body: FORBIDDEN}
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 403 with the code FORBIDDEN.
  covers: [AC1]
- id: E2
  title: A sector chief cannot make an illegal move
  as: sector_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/overrideIssueState
  probe: {method: POST, path: /api/v1/issues/550e8400-e29b-41d4-a716-446655440100/override-state, body: {state: reported}, expect_status: 422, expect_body: INVALID_STATE_TRANSITION}
  steps:
    - Read the answer in the automatic evidence.
  expect: The answer is 422 with the code INVALID_STATE_TRANSITION.
  covers: [AC2]
- id: E3
  title: A sector chief makes a legal move and it shows in the history
  as: sector_chief
  services: [db, backend, web]
  url: http://localhost:3000/issues
  steps:
    - Log in as the sector chief and open an issue in the Reported state.
    - Copy the issue id from the address bar.
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "chief@munserv.local", "password": "chief123"} and copy the accessToken.'
    - Press Authorize, paste the token, then press Authorize again.
    - Open http://localhost:8080/swagger-ui/index.html#/Verifications/overrideIssueState and press Try it out.
    - 'Enter the issue id, send {"state": "confirmed"}, then press Execute.'
    - Reload the issue in the portal.
  expect: The answer is 200, and the issue shows Confirmed with a new timeline entry.
  covers: [AC3]
```
