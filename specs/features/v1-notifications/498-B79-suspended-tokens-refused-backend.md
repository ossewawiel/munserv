---
issue: 498
story: B79
title: "Tokens of a suspended member stop working at once"
platform: backend
status: completed
depends_on: [451]
touches: [backend/src/main/kotlin/com/munserv/shared/security, backend/src/main/kotlin/com/munserv/shared/api, backend/src/main/kotlin/com/munserv/auth, specs/contracts/openapi.json, domain/member.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/shared/security/AccountStatusFilter.kt
  - backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt
  - backend/src/main/kotlin/com/munserv/auth/service/AuthService.kt
  - backend/src/main/kotlin/com/munserv/auth/api/AuthController.kt
  - backend/src/test/kotlin/com/munserv/auth/api/DeletedAccountTest.kt
  - backend/src/test/kotlin/com/munserv/auth/service/AuthServiceTest.kt
  - backend/src/test/kotlin/com/munserv/auth/api/SuspendedAccountTest.kt
  - specs/contracts/openapi.json
  - specs/contracts/api.md
  - domain/member.md
tests_added:
  - "SuspendedAccountTest: should refuse every call when the member is suspended"
  - "SuspendedAccountTest: should refuse the refresh when the member is suspended"
  - "SuspendedAccountTest: should accept the same tokens when the member is active again"
  - "SuspendedAccountTest: should leave an administrator token alone when its subject is a suspended member"
  - "AuthServiceTest: refreshToken should return AccountSuspended for suspended member"
---

# B79 · Tokens of a suspended member stop working at once (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own.

B53 (#451) refuses the tokens of a deleted member or administrator in `AccountStatusFilter`, and the refresh of a deleted member in `AuthService.refreshToken`. This story widens those two places. No route suspends a member yet; B80 (#499) adds it, and the tests set the status in the database.

## Outcome
A suspended member's next call is refused, whatever tokens the phone still has.

## Acceptance criteria
- [ ] AC1 Any call with the access token of a `suspended` member gets `403` with the code `ACCOUNT_SUSPENDED`, and does nothing.
- [ ] AC2 `POST /auth/refresh` with the refresh token of a `suspended` member gets `403` with the flat code `account_suspended`, and no tokens.
- [ ] AC3 Everything else stays: a deleted member or administrator still gets `401` `ACCOUNT_DELETED`. Only members can be suspended, so all other administrators, the super user and support grants go on as before.
- [ ] AC4 When the member is `active` again, the same tokens work again.

## Contract
Every route except the refresh: `403` `{"error": {"code": "ACCOUNT_SUSPENDED", "message": "This account is suspended"}}`.
`POST /auth/refresh`: `403`, flat like the login: `{"error": "account_suspended", "message": "Your account has been suspended"}`.

`403` and not `401`: a new login does not help. M20 (#413) already ends the session on a `403`, and M45 (#508) reads the code.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/SuspendedAccountTest.kt` (new; class annotations and helpers of `DeletedAccountTest`): `GET /members/me`, `GET /issues` and `POST /issues` get `403`, and no issue is stored; the refresh gets `403`; the same access token works after the status is `active` again; an administrator token with the UUID of a suspended member as subject still works.
2. `backend/src/main/kotlin/com/munserv/shared/security/AccountStatusFilter.kt`: for a member, one `when` over the status: `Deleted` as today, `Suspended` the new body, all others go on. Still one read of one column. The branch for administrators and `SecurityConfig.kt` stay as they are.
3. `backend/src/main/kotlin/com/munserv/auth/service/AuthService.kt`, `refreshToken`: a suspended member returns `AuthResult.AccountSuspended`, which exists. Map it to the flat `403` in `AuthController.refreshToken`. Test: `AuthServiceTest`.
4. `DeletedAccountTest`, `` `should leave other tokens alone` ``: a suspended member no longer belongs in the list. Take it out.
5. `ErrorCodes`: `ACCOUNT_SUSPENDED`. `refreshToken`: `ApiResponse` for `403`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.
6. `domain/member.md`: in the line on a suspended member, take out "(story B79)".

## Do not
- Do not add a second filter or a second read of the status. One check knows both.
- Do not cache the status, and do not keep a list of blocked tokens.
- Do not refuse a `pending_approval` member here. Such a person has no password and so no token.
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
  title: A token stops working while the member is suspended
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Members/getCurrentMember
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and press Try it out.
    - 'Send {"email": "thandi.nkosi@example.com", "password": "Member456"}, copy the accessToken and paste it under Authorize.'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''suspended'' where email = ''thandi.nkosi@example.com''"`'
    - Open the address above and run it.
  expect: The answer is 403 with the code ACCOUNT_SUSPENDED.
  covers: [AC1]
- id: E2
  title: The refresh is refused, and both work again afterwards
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/refreshToken
  steps:
    - Open the address above and send the refreshToken from the login in E1.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''active'' where email = ''thandi.nkosi@example.com''"`'
    - Send the same refreshToken again, then run E1's last step again.
  expect: The first answer is 403 with account_suspended, then come new tokens and Thandi's profile.
  covers: [AC2, AC4]
```
