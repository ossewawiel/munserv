---
issue: 270
story: FIX270
title: "Revoking a ground admin expires the verifications assigned to them"
platform: backend
status: completed
depends_on: [256]
touches: [backend/src/main/kotlin/com/munserv/groundadmin, backend/src/main/kotlin/com/munserv/verification, domain/ground-admin.md, domain/verification.md]
ui: false
user_facing: true
eyeball_exempt: [AC2, AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt
  - backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/api/RevokeReleasesVerificationsTest.kt
  - backend/src/test/kotlin/com/munserv/groundadmin/service/GroundAdminServiceTest.kt
  - backend/src/test/kotlin/com/munserv/verification/service/VerificationServiceTest.kt
  - domain/ground-admin.md
  - domain/verification.md
tests_added:
  - "RevokeReleasesVerificationsTest: should expire the member's assigned verifications and accept a new request when the role is revoked"
  - "RevokeReleasesVerificationsTest: should leave other verifications pending when a ground admin is revoked"
  - "RevokeReleasesVerificationsTest: should leave the verification pending when the revoke is refused"
  - "VerificationServiceTest: should expire every pending verification when the assignee loses the role"
  - "VerificationServiceTest: should save nothing when the member has no pending verification"
---

# #270 · Revoking a ground admin frees their verifications (Backend)

Read `domain/README.md`, `domain/ground-admin.md` and `domain/verification.md` first. This handoff is complete on its own. The evidence is in `254-issue-actors-and-records-investigation.md`; read it only if a step surprises you.

`depends_on` 256 is a file overlap in `VerificationService`. Both stories also edit `domain/verification.md`.

## Outcome
After an admin revokes a ground admin, the issues that waited on that person can be verified by someone else; today they stay blocked with `409`.

## Acceptance criteria
- [ ] AC1 `POST /members/{memberId}/ground-admin/revoke` sets every `pending` verification assigned to that member to `expired`. A new `request-verification` for the same issue then answers `200`, not `409`.
- [ ] AC2 Unassigned verifications, verifications assigned to another ground admin, and completed ones keep their status.
- [ ] AC3 A refused revoke leaves the verifications `pending`: a member token (`403`), or a member who is not a ground admin (`409`). The role change and the expiry commit together or not at all.

## Contract
None. No route or DTO changes; `expired` is an existing verification status.

## Steps
Write step 1 first. Run it and see the first case fail with `409` on the second request.
1. `backend/src/test/kotlin/com/munserv/groundadmin/api/RevokeReleasesVerificationsTest.kt` (new; `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, `@Import(TestContainersConfig::class)`, not `@Transactional`). Copy the member, issue and token helpers and the clean-up from `GroundAdminEndpointsAccessTest`. Admin is `…0020`, and each issue is fresh in sector `…0001`.
   - `` `should expire the member's assigned verifications and accept a new request when the role is revoked` ``: two issues assigned to the target; revoke; both rows `expired`; a new request on each answers `200`.
   - `` `should leave other verifications pending when a ground admin is revoked` ``: one unassigned, one assigned to a second active ground admin, one that the target completed.
   - `` `should leave the verification pending when the revoke is refused` ``: a member token, `403`; compare the member row and the verification rows with a snapshot.
2. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`: add `@Transactional fun expireAssignedTo(memberId: MemberId)`. It reads `verificationRepository.findByAssignedToAndStatus(memberId, VerificationStatus.PENDING)`, which exists and has no caller, maps `expire()`, and calls `saveAll`. Test: `VerificationServiceTest` `` `should expire every pending verification when the assignee loses the role` `` and `` `should save nothing when the member has no pending verification` ``.
3. `backend/src/main/kotlin/com/munserv/groundadmin/service/GroundAdminService.kt`, `revoke`: call `verificationService.expireAssignedTo(memberId)` directly after the demoted member is saved. The method is already `@Transactional`. If #267 is on master, both `revoke` and step-down approval go through a private `endRole`: put the call there instead, so both paths expire, and assert it for the approval too. Test: `GroundAdminServiceTest.Revoke`: the success case verifies the call, and the conflict case verifies `exactly = 0`.
4. `domain/ground-admin.md`, Invariants: add "Revocation expires the pending verifications assigned to that person, so the issue can be sent to someone else." `domain/verification.md`: extend the line on `expired` from #258 to "`expired` is set when a sector chief overrides the issue's state, or when the assigned ground admin's role is revoked."

## Do not
- Do not clear `assigned_to` and leave the row `pending`. The issue asks for the request to stop blocking, and a pending row still answers `409`.
- Do not create a new verification or message another ground admin on revoke. Whether to do that is an open question for the owner.
- Do not touch `updateStatus`: `on_hold` is a pause, and the person can answer again.
- Do not build step-down approval here; #267 owns it.
- Do not add a migration. No production pod exists, so there are no stranded rows to repair.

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
  title: Revoking a ground admin frees the issue for a new request
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Ground%20Admins/revokeGroundAdmin
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - Open listGroundAdmins, enter sector 550e8400-e29b-41d4-a716-446655440001 and copy the memberId of Sipho Dlamini.
    - Open listIssues with state reported, and copy the id of the newest issue.
    - 'Open requestVerification for that issue and send {"type": "existence", "assignTo": "<memberId>"}. If it answers 409, the seed already asked for this issue: take the next reported issue.'
    - 'Open revokeGroundAdmin for that memberId and send {"reason": "Moved away"}.'
    - 'Open requestVerification for the same issue again and send {"type": "existence"}.'
  expect: Both requests for the issue answer 200, and the second one does not answer 409.
  covers: [AC1]
- id: E2
  title: The first request shows as expired
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications
  steps:
    - Stay authorized from the first check, and enter the same issue id.
    - Press Execute.
    - "`python3 scripts/dev-seed.py`"
  expect: The list holds one expired verification and one pending one. The last command makes Sipho a ground admin again.
  covers: [AC1]
```
