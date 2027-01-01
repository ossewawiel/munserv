---
issue: 795
story: FIX795
title: "Nobody is invited or kept as a ground admin while suspended"
platform: backend
status: completed
depends_on: [503]
touches: [backend/src/main/kotlin/com/munserv/groundadmin, backend/src/test/kotlin/com/munserv/members, backend/src/test/kotlin/com/munserv/groundadmin, specs/contracts/openapi.json, domain/ground-admin.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: main session
created_at: "2027-01-01"
files_changed:
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/main/kotlin/com/munserv/groundadmin/api/GroundAdminController.kt
  - backend/src/test/kotlin/com/munserv/members/api/SuspendedGroundAdminTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - specs/contracts/openapi.json
  - domain/ground-admin.md
tests_added:
  - SuspendedGroundAdminTest.should refuse to invite a suspended member and store and send nothing
  - SuspendedGroundAdminTest.should store nothing when a member applies while a suspension is under way
  - SuspendedGroundAdminTest.should store nothing when a member is invited while a suspension is under way
  - SuspendedGroundAdminTest.should keep the role inactive when it is set to active while the role is ending
  - SuspendedGroundAdminTest.should keep the role inactive when it is set to on hold while the role is ending
  - GroundAdminServiceTest.MemberNotActive.should return Conflict and store nothing when applying while not active
  - GroundAdminServiceTest.MemberNotActive.should return Conflict and store nothing when inviting a member who is not active
---

# FIX795 · Nobody is invited or kept as a ground admin while suspended (Backend)

Read `domain/README.md`, `domain/ground-admin.md` and `domain/member.md` first. This handoff is complete on its own. Branch `fix/795-role-of-suspended`. Title `fix(backend): a suspended member is not invited and does not keep the role (#795)`; the PR body says `Plan step: S34` and `Closes #795`.

Since #503 a suspension ends the role and withdraws an open application. `approveApplication` and `acceptInvitation` lock the member first, so they wait for a suspension and then see it. Three methods of `GroundAdminService` do not. On a running system, an administrator could invite a suspended member (`200`), and in 5 of 16 tries `updateStatus` at the same moment left a suspended member with the role `on_hold`.

## Outcome
Whichever call comes first, a suspended member has no role and no open application or invitation.

## Acceptance criteria
- [ ] AC1 `POST /members/{memberId}/ground-admin/invite` for a member who is not `active` answers `409`. It stores no application and sends no message.
- [ ] AC2 An application or an invitation that comes while a suspension of the same member is under way answers `409` and stores nothing.
- [ ] AC3 `PATCH /members/{memberId}/ground-admin/status` while a suspension or a revocation of the same member is under way answers `409`, and the role stays `inactive`.

## Contract
No path and no body changes. The `409` of the two routes `inviteGroundAdmin` and `applyForGroundAdmin` also covers "Member is not active"; add that to their descriptions. The body is `{"error": {"code": "CONFLICT", "message": "Member is not active"}}`.

## Steps
Write step 1 first and see all its tests fail.
1. `backend/src/test/kotlin/com/munserv/members/api/SuspendedGroundAdminTest.kt`:
   - AC1: invite a suspended member; compare the applications and the messages with a snapshot.
   - AC2 and AC3: use the shape of `assertPromotionWaitsForSuspension`, which holds the row of the member, starts the call in another thread and waits for `awaitBlockedTransaction`. Before it commits, the test sets the member to `suspended` (AC2), or the role to `inactive` (AC3). One test each for apply, invite, `active` and `on_hold`. Widen that helper; do not copy it.
2. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`: `apply`, `invite` and `updateStatus` load the member with `memberRepository.findByIdForUpdate` in place of `findById`, before they read anything else. `apply` and `invite` answer `Conflict("Member is not active")` when the status is not `MemberStatus.Active`; in `invite` after the check of the area, so that another sector still gets `403`.
   Tests: `GroundAdminServiceTest`: the status check for both methods, and the existing mocks move to the new call.
3. `GroundAdminController.kt`: the two descriptions. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
4. `domain/ground-admin.md`, Invariants: "Only an active member can apply or be invited."

## Do not
- Do not check the member's status in `approveApplication`, `acceptInvitation` or `updateStatus`. The withdrawn application and the ended role close them.
- Do not change `revoke` or the step-down. They only end the role, and since #784 a save writes only what changed.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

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
  title: A suspended member cannot be invited
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/inviteGroundAdmin
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - 'Open http://localhost:8080/swagger-ui/index.html#/Admin/suspendMember and send {"reason": "Checking the invitation"} for member 550e8400-e29b-41d4-a716-446655440010.'
    - 'Open the address above for the same member and send {"message": "Join us"}.'
    - Open http://localhost:8080/swagger-ui/index.html#/Admin/reinstateMember for the same member, to put it back.
  expect: The invitation answers 409 with "Member is not active".
  covers: [AC1]
- id: E2
  title: An active member can still be invited
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/inviteGroundAdmin
  steps:
    - Stay authorized from the first check. The same member is reinstated now.
    - 'Open the address above for that member and send {"message": "Join us"}.'
  expect: The answer is 200 with an applicationId and the status pending.
  covers: [AC1]
```
