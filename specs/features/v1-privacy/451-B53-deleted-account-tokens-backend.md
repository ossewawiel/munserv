---
issue: 451
story: B53
title: "Tokens of a deleted member or administrator stop working at once"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/security, backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt, backend/src/main/kotlin/com/munserv/shared/api, backend/src/main/kotlin/com/munserv/auth, backend/src/main/kotlin/com/munserv/admin/repository, specs/contracts/openapi.json, domain/admin-role.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4, AC6]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/security/AccountStatusFilter.kt
  - backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt
  - backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt
  - backend/src/main/kotlin/com/munserv/auth/api/AuthController.kt
  - backend/src/main/kotlin/com/munserv/auth/service/AuthService.kt
  - backend/src/main/kotlin/com/munserv/auth/service/AuthResult.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/MemberRepository.kt
  - backend/src/main/kotlin/com/munserv/auth/repository/JpaMemberRepository.kt
  - backend/src/main/kotlin/com/munserv/admin/repository/AdminRepository.kt
  - backend/src/main/kotlin/com/munserv/admin/repository/JpaAdminRepository.kt
  - backend/src/test/kotlin/com/munserv/pod/api/PodAdministratorControllerTest.kt
  - backend/src/test/kotlin/com/munserv/pod/api/PodControllerTest.kt
  - backend/src/test/kotlin/com/munserv/pod/api/PodDashboardControllerTest.kt
  - backend/src/test/kotlin/com/munserv/sectors/api/SectorSettingsControllerTest.kt
  - backend/src/test/kotlin/com/munserv/support/api/SupportAccessControllerTest.kt
  - backend/src/test/kotlin/com/munserv/wards/api/WardControllerTest.kt
  - specs/contracts/openapi.json
  - domain/admin-role.md
tests_added:
  - backend/src/test/kotlin/com/munserv/auth/api/DeletedAccountTest.kt
  - backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt
---

# B53 · Tokens of a deleted member or administrator stop working at once (Backend)

Read `domain/README.md`, `domain/member.md`, `domain/admin-role.md` and `domain/personal-data.md` first. This handoff is complete on its own.

Today an access token lives for 15 minutes and a refresh token for 7 days, and neither looks at the account. Nothing sets the member status `deleted` yet; B54 (#452) does. The tests set it in the database. An administrator can be deleted today. B79 (#498) adds suspended members to the same check. AC5 and AC6 are the fix of #671, so the PR says `Closes #451` and `Closes #671`. The evidence is in `671-deleted-admin-token-investigation.md`.

## Outcome
Every call with the token of a deleted account is refused, with a code by which the app knows that it must wipe the phone.

## Acceptance criteria
- [ ] AC1 Any call with the access token of a `deleted` member gets `401` with the code `ACCOUNT_DELETED`, and does nothing.
- [ ] AC2 `POST /auth/refresh` with the refresh token of a `deleted` member gets `401` with the flat code `account_deleted`, and no tokens.
- [ ] AC3 Tokens of active members, administrators, the super user and support grants work as before. A member's token whose member does not exist is treated as today.
- [ ] AC4 A login with the email of a `deleted` member still gets the same answer as an unknown email.
- [ ] AC5 Any call with the access token of a deleted administrator gets the same `401` `ACCOUNT_DELETED`, and does nothing. `POST /auth/refresh` with their refresh token gives no tokens.
- [ ] AC6 A login or a refresh answers by its body alone, also when the token of a deleted account is in the header.

## Contract
Every route except the refresh and the three logins: `401`
```json
{"error": {"code": "ACCOUNT_DELETED", "message": "This account has been deleted"}}
```
`POST /auth/refresh`: `401`, flat like its other errors
```json
{"error": "account_deleted", "message": "This account has been deleted"}
```
The refresh knows members only. Every administrator gets `401` `invalid_token` from it today, deleted or not, and that stays.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/DeletedAccountTest.kt` (new; class annotations of `WebRegistrationApiContractTest`; a new member in each test).
   - `` `should refuse every call when the member is deleted` ``: get tokens, set the status to `deleted` with JDBC, then call `GET /members/me`, `GET /issues` and `POST /issues`. All get `401` with `ACCOUNT_DELETED`, and no issue is stored.
   - `` `should refuse the refresh when the member is deleted` ``.
   - `` `should leave other tokens alone` ``: an active member, a suspended member, an administrator, a support grant.
   - `` `should answer a login as for an unknown email when the member is deleted` ``.
   - `` `should refuse every call when the administrator is deleted` ``: save a new sector admin, and delete them through `DELETE /pod/administrators/{id}` as the pod chief `550e8400-e29b-41d4-a716-446655440031`. `GET /admin/members`, `/admin/dashboard` and `/admin/reports/heat` with the `sectorId`, `GET /messages`, `GET /issues` and `GET /admins` answer as usual before, and `401` with `ACCOUNT_DELETED` after. The refresh gives no tokens.
   - `` `should log in and refresh when the token of a deleted account is in the header` ``: the portal sends its stored token with a login too, and #658 lets the pod invite a deleted administrator again.
2. `backend/src/main/kotlin/com/munserv/shared/security/AccountStatusFilter.kt` (new, a `OncePerRequestFilter`; follow `support/api/SupportGrantActivityFilter.kt`). It looks only at a subject that is a UUID: with the authority `ROLE_MEMBER` in `members`, with `ROLE_ADMIN` in `admins`. The super user and support grants have neither. `shouldNotFilter` is true for `/api/v1/auth/refresh`, `/login`, `/member/login` and `/admin/login`. When the account is deleted, it clears the security context, writes the body above the way `shared/config/UnauthenticatedEntryPoint.kt` does, and does not call the chain. Read only the status: `MemberRepository.findStatusById(id): MemberStatus?`, one column by primary key, and `AdminRepository.isDeleted(id): Boolean`, true only for a row with `deleted_at`.
3. `.../shared/config/SecurityConfig.kt`: inject the filter with `@Lazy`, as `supportGrantActivityFilter` is. Without it the context does not start: the admin repository needs the `PasswordEncoder` of this class. Register it with `addFilterAfter(…, JwtAuthenticationFilter::class.java)`, on the line before the one of `SupportGrantActivityFilter`. That line stays as it is: a lazy filter cannot be named as the anchor of another one. The two never act on the same token.
   - Older tests need the new queries. The five that mock `AdminRepository` (three in `pod/api`, `SectorSettingsControllerTest`, `WardControllerTest`) stub `isDeleted` with `false`. `SupportAccessControllerTest`, a `@WebMvcTest`, gets a `@MockkBean` for each of the two repositories.
4. `.../auth/service/AuthService.kt`, `refreshToken`: a deleted member returns the new `AuthResult.AccountDeleted`. Add it to each exhaustive `when` in `AuthController.kt`. Test: `AuthServiceTest`.
5. `ErrorCodes`: `ACCOUNT_DELETED`. The description of `401` on `refreshToken` names `account_deleted`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
6. `domain/admin-role.md`, Invariants, add: "A deleted administrator cannot log in, and tokens from before stop working at once."
7. When `InviteDeletedAdminTest` (#658) is on master, its old token now gets `401` and no longer `403`. Change that line.

## Do not
- Do not refuse suspended members here. B79 (#498) does that in this filter.
- Do not refuse an administrator token without a row. AC3 treats a member the same, and no route removes a row of `admins`.
- Do not keep a list of blocked tokens, and do not cache the status. The next call after an erasure must fail.
- Do not say in the login's answer that an account was deleted. It would tell a stranger that the person was a member.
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
  title: A token stops working when the member is deleted
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/getCurrentMember
  steps:
    - "`python3 scripts/dev-seed.py`"
    - 'At http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin send {"email": "thandi.nkosi@example.com", "password": "Member456"}, copy the accessToken and paste it under Authorize.'
    - Open the address above and run it.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''deleted'' where email = ''thandi.nkosi@example.com''"`'
    - Run it again.
  expect: The first answer is Thandi's profile, the second is 401 with the code ACCOUNT_DELETED.
  covers: [AC1]
- id: E2
  title: A refresh is refused, and the account can be put back
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/refreshToken
  steps:
    - Open the address above and send the refreshToken from the login in E1.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''active'' where email = ''thandi.nkosi@example.com''"`'
    - Send the same refreshToken again.
  expect: The first answer is 401 with account_deleted, and the second gives new tokens.
  covers: [AC2]
- id: E3
  title: A deleted administrator is out of the portal at once
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and add a sector admin with the email gone.test@example.com. Copy the password.
    - In a private window, log in as that person, finish the first steps and open Members.
    - Delete that administrator in the first window.
    - Reload Members in the private window.
  expect: The private window shows the login page and no members.
  covers: [AC5]
```
