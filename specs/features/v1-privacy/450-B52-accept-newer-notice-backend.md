---
issue: 450
story: B52
title: "A member can accept a newer privacy notice"
platform: backend
status: completed
depends_on: [449]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/members, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/privacy/api/AcceptNoticeRequest.kt
  - backend/src/main/kotlin/com/munserv/privacy/api/ConsentController.kt
  - backend/src/main/kotlin/com/munserv/privacy/repository/ConsentRepository.kt
  - backend/src/main/kotlin/com/munserv/privacy/repository/JpaConsentRepository.kt
  - backend/src/main/kotlin/com/munserv/privacy/service/ConsentService.kt
  - backend/src/main/kotlin/com/munserv/members/api/MemberController.kt
  - backend/src/main/kotlin/com/munserv/members/api/MemberResponse.kt
  - backend/src/main/kotlin/com/munserv/shared/api/ErrorResponse.kt
  - domain/consent.md
  - specs/contracts/openapi.json
  - specs/contracts/types.md
tests_added:
  - backend/src/test/kotlin/com/munserv/privacy/api/AcceptNoticeTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/repository/ConsentRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/service/ConsentServiceTest.kt
---

# B52 · A member can accept a newer privacy notice (Backend)

Read `domain/README.md`, `domain/consent.md` and `domain/member.md` first. This handoff is complete on its own.

It uses `ConsentService` and `ConsentRepository` of B51 (#449).

## Outcome
The app can learn that a member has not accepted the current notice, and can send the consent.

## Acceptance criteria
- [ ] AC1 `GET /members/me` carries `noticeToAccept` with the current version while the member has no consent for it. The key is absent after the member accepts.
- [ ] AC2 `POST /members/me/consents` with the current version stores a consent and answers `204`. The same call again answers `204` and stores nothing.
- [ ] AC3 Another version gets `409` with the code `NOTICE_OUTDATED`. An unknown language gets `400`.
- [ ] AC4 An administrator or a support grant cannot accept for a member: the route answers `403`, and no route takes a member id.
- [ ] AC5 No other route asks for the consent: a member without one can still report an issue. `openapi.json` and `types.md` name the field and the route.

## Contract
`MemberProfileResponse` gets one field, last, left out when null:
```json
"noticeToAccept": "placeholder-1"
```
New operation `acceptPrivacyNotice`, tag `Privacy`: `POST /api/v1/members/me/consents`
```json
{"noticeVersion": "placeholder-1", "language": "en"}
```
`204` without a body. Errors have the form `{"error": {"code": "NOTICE_OUTDATED", "message": "The privacy notice has changed. Please read it again."}}`; `400` has `VALIDATION_ERROR`, `401` `UNAUTHENTICATED`, `403` `FORBIDDEN`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/api/AcceptNoticeTest.kt` (new; class annotations of `WebRegistrationApiContractTest`; a new member in each test, with a token from `JwtService`).
   - `` `should name the version to accept until the member accepts it` ``.
   - `` `should store one consent when the member accepts twice` ``, also when both calls run at the same time.
   - `` `should refuse a version that is not the current one` ``.
   - `` `should refuse an administrator and a support grant` ``.
   - `` `should accept a report from a member without a consent` ``.
2. `backend/src/main/kotlin/com/munserv/privacy/repository/`: `ConsentRepository.saveIfAbsent(consent): Boolean`, one native `INSERT … ON CONFLICT (member_id, notice_version) DO NOTHING`, and `existsFor(memberId, version)`. Test: `ConsentRepositoryTest`.
3. `.../privacy/service/ConsentService.kt`: `fun accept(memberId, version, language): AcceptResult` (sealed: `Accepted`, `Outdated`) and `fun versionToAccept(memberId): NoticeVersion?`. Test: `ConsentServiceTest`.
4. `.../privacy/api/ConsentController.kt` (new). Only a token with the authority `ROLE_MEMBER` passes. Read the id from the token as `MemberController` does.
5. `.../members/api/MemberController.kt` and its response type: fill `noticeToAccept`. `ErrorCodes` gets `NOTICE_OUTDATED`.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes. `specs/contracts/types.md`: the field in the Member table.

## Do not
- Do not block a login or a report for a missing consent. That choice is in `domain/consent.md`; a lawyer may change it later.
- Do not delete or change the consent for an older version. It is the history.
- Do not send a message or an email about a new version.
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
  title: The profile asks for the current notice until John accepts it
  as: member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/acceptPrivacyNotice
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "delete from consents where member_id = ''550e8400-e29b-41d4-a716-446655440010''"`'
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin and press Try it out.
    - 'Send {"email": "john.doe@example.com", "password": "member123"}, copy the accessToken and paste it under Authorize.'
    - Open http://localhost:8080/swagger-ui/index.html#/Members/getCurrentMember and run it.
    - 'Open the address above and send {"noticeVersion": "placeholder-1", "language": "en"} twice.'
    - Run getCurrentMember again.
  expect: The first profile has noticeToAccept, both sends answer 204, and the last profile has no noticeToAccept.
  covers: [AC1, AC2]
- id: E2
  title: An old version is refused
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/acceptPrivacyNotice
  probe: {method: POST, path: /api/v1/members/me/consents, body: {noticeVersion: "0", language: en}, expect_status: 409, expect_body: NOTICE_OUTDATED}
  steps:
    - Send the same body with the version 0.
  expect: The answer is 409 with the code NOTICE_OUTDATED.
  covers: [AC3]
```
