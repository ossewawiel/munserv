---
issue: 658
story: FIX658
title: "A deleted administrator can be invited again, as a new administrator"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/resources/db/migration, backend/src/test/kotlin/com/munserv/admin, domain/admin-role.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# #658 · A deleted administrator can be invited again, as a new administrator (Backend)

Read `domain/README.md` and `domain/admin-role.md` first. This handoff is complete on its own. The evidence and the ways that were turned down are in `658-invite-deleted-admin-investigation.md`.

`createAdmin` checks only administrators who are not deleted, and `uq_admins_email` (V006) counts deleted ones too. So the insert fails at the commit and the caller gets `500`. The check is right and the constraint is wrong. No Kotlin file under `main` changes.

## Outcome
A pod chief can invite somebody who was deleted before. That person starts afresh, with nothing of the old account.

## Acceptance criteria
- [ ] AC1 After an administrator is deleted, `POST /pod/administrators` and `POST /admins` with the same address answer `201` and create an administrator with a new id.
- [ ] AC2 The deleted row stays as it was, in every column.
- [ ] AC3 Nothing of the old access returns. The old password gets `401`. The old login's token is still refused on `GET /admins`: `403`, or `401` once B53 (#451) is on master. The new administrator has only the role and the area of the new invitation, an empty profile, and one message, the welcome.
- [ ] AC4 While an administrator who is not deleted has the address, both routes answer `409` `email_exists`. This holds after the second invitation too.
- [ ] AC5 The database itself refuses a second row that is not deleted with the same address, and accepts any number of deleted ones.

## Contract
None. Both routes keep their requests and answers, and `openapi.json` does not change.

## Steps
Write step 1 first. Without the migration all its tests fail, because the second invitation answers `500`.
1. `backend/src/test/kotlin/com/munserv/admin/api/InviteDeletedAdminTest.kt` (new; class annotations of `AdminManagementWardScopeTest`). **Never `@Transactional`**, on the class or on a test: the constraint is checked at the commit, so such a test passes without the fix. Delete the test's messages and administrators in `@AfterEach`, by email. Act as the pod chief `550e8400-e29b-41d4-a716-446655440031`; the pod admin `…0032` gets `403`. Delete through `DELETE /pod/administrators/{id}`.
   - `` `should create a new administrator and keep the old row when the address was deleted` ``, parameterized over `/api/v1/pod/administrators` and `/api/v1/admins?sectorId=…0001`. Compare the whole old row (`SELECT *` through `queryForMap`) before and after the second invitation.
   - `` `should give none of the old access back when the address is invited again` ``: invite as `sector_chief`, set `known_as`, `contact_phone` and `address` with JDBC, and see `GET /admins` answer `200` with a token of that id. Delete, and invite as `sector_admin`. Then check all of AC3; `GET /admins` answers `403` to the new id, and `403` to the old one (`401` when `AccountStatusFilter` of #451 is on master).
   - `` `should answer 409 when an administrator who is not deleted has the address` ``: before the deletion, and again after the second invitation.
2. `backend/src/main/resources/db/migration/V0NN__admin_email_unique_among_live_admins.sql`, with the next free number after the highest on master, and the header that V038 has:
   ```sql
   -- Rollback: DROP INDEX uq_admins_email; ALTER TABLE admins ADD CONSTRAINT uq_admins_email UNIQUE (email);
   -- The rollback fails once an address has more than one row.
   ALTER TABLE admins DROP CONSTRAINT uq_admins_email;

   CREATE UNIQUE INDEX uq_admins_email ON admins (email) WHERE deleted_at IS NULL;
   ```
3. `backend/src/test/kotlin/com/munserv/admin/repository/JpaAdminRepositoryTest.kt`, with `saveAndFlush`, because `save` alone does not reach the database:
   - `` `should refuse a second admin with the same email when neither is deleted` ``: `DataIntegrityViolationException`.
   - `` `should accept the email of deleted admins` ``: two deleted rows and one that is not, and `findByEmailAndDeletedAtIsNull` returns the last.
4. `domain/admin-role.md`, Invariants, add: "An email address belongs to at most one administrator who is not deleted. A deleted administrator keeps their row. Inviting the address again creates a new administrator with a new id, who gets nothing of the old access."

## Do not
- Do not clear `deleted_at` or reuse the old row. Tokens, messages and history point to its id, and would belong to the new account.
- Do not change or delete the old row. How long its data stays is a question for the owner.
- Do not edit V006. A merged migration never changes.
- Do not add a handler for `DataIntegrityViolationException`. It would hide the next fault of this kind.
- Do not touch `members`. Its check and its constraints agree.
- Do not make the address ignore capital letters here. The login compares them too, and old rows may clash.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The same address is invited, deleted and invited again
  as: pod_chief
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Pod%20Administrators/createAdministrator
  probe:
    - {method: POST, path: /api/v1/pod/administrators, body: {email: again.probe@example.com, displayName: Again Probe, role: sector_chief, sectorId: 550e8400-e29b-41d4-a716-446655440001}, expect_status: 201, save: {firstId: id, firstPassword: temporaryPassword}}
    - {method: DELETE, path: "/api/v1/pod/administrators/{firstId}", expect_status: 204}
    - {method: POST, path: /api/v1/pod/administrators, body: {email: again.probe@example.com, displayName: Again Probe, role: sector_admin, sectorId: 550e8400-e29b-41d4-a716-446655440001}, expect_status: 201, expect_body: sector_admin, save: {secondId: id}}
    - {method: POST, path: /api/v1/pod/administrators, body: {email: again.probe@example.com, displayName: Again Probe, role: sector_admin, sectorId: 550e8400-e29b-41d4-a716-446655440001}, expect_status: 409, expect_body: email_exists}
    - {method: POST, path: /api/v1/auth/admin/login, body: {email: again.probe@example.com, password: "{firstPassword}"}, expect_status: 401}
    - {method: DELETE, path: "/api/v1/pod/administrators/{secondId}", expect_status: 204}
  steps: [Read the answers in the automatic evidence.]
  expect: The second invitation answers 201, a third one 409, and the first password is refused.
  covers: [AC1, AC3, AC4]
- id: E2
  title: The pod chief invites a deleted administrator again in the portal
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and add a sector chief with the email again.test@example.com.
    - Delete that administrator, then add a sector admin with the same email.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select id, role, deleted_at from admins where email = ''again.test@example.com'' order by created_at"`'
  expect: The list shows one sector admin, and the database shows the deleted sector chief above it.
  covers: [AC1, AC2]
```
