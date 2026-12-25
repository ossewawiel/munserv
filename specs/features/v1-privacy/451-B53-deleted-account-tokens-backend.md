---
issue: 451
story: B53
title: "Tokens of a deleted member stop working at once"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/shared/security, backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt, backend/src/main/kotlin/com/munserv/auth, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B53 · Tokens of a deleted member stop working at once (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/personal-data.md` first. This handoff is complete on its own.

Today a token lives for 24 hours and a refresh token for 90 days, and neither looks at the member's status. Nothing sets the status `deleted` yet; B54 (#452) does. The tests set it in the database. Milestone M8 adds suspended members to the same check.

## Outcome
Every call with a deleted member's token is refused, with a code by which the app knows that it must wipe the phone.

## Acceptance criteria
- [ ] AC1 Any call with the access token of a `deleted` member gets `401` with the code `ACCOUNT_DELETED`, and does nothing.
- [ ] AC2 `POST /auth/refresh` with the refresh token of a `deleted` member gets `401` with the flat code `account_deleted`, and no tokens.
- [ ] AC3 Tokens of active members, administrators, the super user and support grants work as before. A member's token whose member does not exist is treated as today.
- [ ] AC4 A login with the email of a `deleted` member still gets the same answer as an unknown email.

## Contract
Every route except the refresh: `401`
```json
{"error": {"code": "ACCOUNT_DELETED", "message": "This account has been deleted"}}
```
`POST /auth/refresh`: `401`, flat like its other errors
```json
{"error": "account_deleted", "message": "This account has been deleted"}
```

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/api/DeletedAccountTest.kt` (new; class annotations of `WebRegistrationApiContractTest`; a new member in each test).
   - `` `should refuse every call when the member is deleted` ``: get tokens, set the status to `deleted` with JDBC, then call `GET /members/me`, `GET /issues` and `POST /issues`. All get `401` with `ACCOUNT_DELETED`, and no issue is stored.
   - `` `should refuse the refresh when the member is deleted` ``.
   - `` `should leave other tokens alone` ``: an active member, a suspended member, an administrator, a support grant.
   - `` `should answer a login as for an unknown email when the member is deleted` ``.
2. `backend/src/main/kotlin/com/munserv/shared/security/DeletedMemberFilter.kt` (new, a `OncePerRequestFilter`; follow `support/api/SupportGrantActivityFilter.kt`). It looks only at an authentication with the authority `ROLE_MEMBER` whose subject is a UUID. When the status is `deleted`, it clears the security context, writes the body above the way `shared/config/UnauthenticatedEntryPoint.kt` does, and does not call the chain. Read only the status: `MemberRepository.findStatusById(id): MemberStatus?`, one column by primary key.
3. `.../shared/config/SecurityConfig.kt`: add the filter after `JwtAuthenticationFilter`. Place it before `SupportGrantActivityFilter`; the two never act on the same token.
4. `.../auth/service/AuthService.kt`, `refreshToken`: a deleted member returns the new `AuthResult.AccountDeleted`. Add it to each exhaustive `when` in `AuthController.kt`. Test: `AuthServiceTest`.
5. `ErrorCodes`: `ACCOUNT_DELETED`. The description of `401` on `refreshToken` names `account_deleted`. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.

## Do not
- Do not refuse suspended members here. Milestone M8 does that together with the emails that explain it.
- Do not keep a list of blocked tokens. The status is the one truth.
- Do not cache the status. The next call after an erasure must fail.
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
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and press Try it out.
    - 'Send {"email": "thandi.nkosi@example.com", "password": "Member456"}, copy the accessToken and paste it under Authorize.'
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
```
