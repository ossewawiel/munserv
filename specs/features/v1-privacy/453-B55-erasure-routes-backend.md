---
issue: 453
story: B55
title: "A member or an administrator can erase a member's data"
platform: backend
status: pending
depends_on: [451, 452, 379]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/audit, backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B55 · A member or an administrator can erase a member's data (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/audit.md` first. This handoff is complete on its own.

It uses `ErasureService` of B54 (#452), `DeletedMemberFilter` of B53 (#451), and `AdminActor`, `toAdminActor()` and `SectorScopeService.mayActIn` of #254 and #379.

## Outcome
Erasure can be asked for, by the right people only, and the audit log shows that it happened without saying whose name it was.

## Acceptance criteria
- [ ] AC1 A member who sends their password is erased with `204`, and their token gets `401` on the next call. A wrong password gets `400` with `INVALID_PASSWORD` and changes nothing.
- [ ] AC2 An administrator of the member's area who sends the member's full name erases the member with `204`. Another name gets `400` with `NAME_MISMATCH` and changes nothing.
- [ ] AC3 An administrator of another area, a support grant and a member get `403` on the administrator's route. An unknown member gets `404`; a pending or already deleted one `409`.
- [ ] AC4 The list of members no longer shows a deleted member, whatever the filter.
- [ ] AC5 Each erasure writes one audit row `MEMBER_ERASED` with the member's id, no name and no email of the member, and one log line with the id.
- [ ] AC6 `openapi.json` and `domain/` name the routes and the audit values.

## Contract
Tag `Privacy`. Errors have the form `{"error": {"code": "…", "message": "…"}}`.
- `eraseOwnData`: `POST /api/v1/members/me/erasure` with `{"password": "…"}`. `204`, `400` `INVALID_PASSWORD` or `VALIDATION_ERROR`, `401`, `403` for a token that is not a member's.
- `eraseMemberData`: `POST /api/v1/admin/members/{id}/erasure` with `{"fullName": "Thandi Nkosi"}`. `204`, `400` `NAME_MISMATCH` or `VALIDATION_ERROR`, `401`, `403` `FORBIDDEN`, `404` `NOT_FOUND`, `409` `CONFLICT` with `details.status`.

The name matches without regard to capitals and extra spaces. Audit: action `MEMBER_ERASED`, `target_type` `MEMBER`, `target_id` the member's id. Actor type `ADMIN` with the administrator's email, or `MEMBER` without an email.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/api/ErasureApiTest.kt` (new; class annotations of `RegistrationConsentTest`; a new member in each test). One test for each of AC1 to AC5. Each refusal compares the member's row with a snapshot. For AC3 use a sector admin of the other demo sector, a ward admin outside the ward, a support grant and another member. Look for the log line with Spring's `OutputCaptureExtension`.
2. `backend/src/main/resources/db/migration/V0NN__audit_member_data.sql` (the next free number): add `MEMBER_ERASED` to `audit_action_type`, drop `NOT NULL` on `audit_logs.actor_email`, and add `CONSTRAINT ck_audit_logs_actor_email CHECK (actor_type = 'MEMBER' OR actor_email IS NOT NULL)`. A new enum value cannot be used in the migration that adds it; this one does not use it.
3. `.../audit/domain/`: `AuditAction.MEMBER_ERASED`, `AuditActorType.ADMIN` and `MEMBER`, `AuditLog.actorEmail: String?`, and the entity. `AuditService.logMemberDataAction(action, memberId, actor)`, with a small sealed actor type (`Administrator(email)`, `Self`). Test: `AuditServiceTest`.
4. `.../privacy/service/MemberErasureService.kt` (new): decides who may, then calls `ErasureService` and the audit log in one transaction. `eraseSelf(memberId, password)` checks the hash as `AuthService.changePassword` does; a member without a password gets the same `INVALID_PASSWORD`. `eraseByAdmin(actor, memberId, fullName)` refuses `AdminActor.SupportGrant` first, then checks the area, the status, the name. Write the log line `Member erased: <id>` after the commit. Test: `MemberErasureServiceTest.kt`, the order of the checks.
5. `.../privacy/api/MemberErasureController.kt` (new), both routes. `ErrorCodes`: `INVALID_PASSWORD` and `NAME_MISMATCH`.
6. `.../admin/api/AdminController.kt`, `listMembers`: leave out deleted members in every branch, `status=deleted` included. M3 may have moved this query into SQL: put the condition where the query is. Test: `AdminControllerTest` or its successor.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
8. `domain/audit.md` and `domain/language.yaml`, `audit_action`: the new value.

## Do not
- Do not use `DELETE /admin/members/{id}`. It rejects a pending registration, and the portal calls it for that.
- Do not say in a `403` who the member is or in which sector.
- Do not let a support grant erase, also not after #390 opens the administrator routes to it.
- Do not add a waiting time or an undo. The choice is in `domain/personal-data.md`.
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
  title: Thandi erases her own data, and her name is gone
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/eraseOwnData
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and press Try it out.
    - 'Send {"email": "thandi.nkosi@example.com", "password": "Member456"}, copy the accessToken and paste it under Authorize.'
    - 'Open the address above and send {"password": "wrong"}, then {"password": "Member456"}, then the last one again.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select email, first_name, surname, status from members where deleted_at is not null"`'
  expect: The answers are 400, 204 and 401, and the row shows an erased address, no name and the status deleted.
  covers: [AC1]
- id: E2
  title: An administrator must type the right name
  as: sector_admin
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/eraseMemberData
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - Open http://localhost:8080/swagger-ui/index.html#/Admin/listMembers, enter sector 550e8400-e29b-41d4-a716-446655440001 and copy the id of Thandi Nkosi.
    - 'Open the address above with that id. Send {"fullName": "John Doe"}, then {"fullName": "Thandi Nkosi"}.'
    - Run listMembers again.
  expect: The answers are 400 with NAME_MISMATCH and 204, and the list has no Thandi any more.
  covers: [AC2, AC4]
- id: E3
  title: A member cannot erase somebody else
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/eraseMemberData
  probe: {method: POST, path: /api/v1/admin/members/550e8400-e29b-41d4-a716-446655440010/erasure, body: {fullName: John Doe}, expect_status: 403}
  steps:
    - Log in as John and send his own name to the address above, with his own id.
  expect: The answer is 403.
  covers: [AC3]
```
