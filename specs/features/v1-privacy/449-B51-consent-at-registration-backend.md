---
issue: 449
story: B51
title: "Registration stores which privacy notice the person accepted"
platform: backend
status: completed
depends_on: [448]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/kotlin/com/munserv/auth, backend/src/main/resources/db/migration, specs/contracts/openapi.json, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/admin/api/AdminController.kt
  - backend/src/main/kotlin/com/munserv/auth/api/AuthController.kt
  - backend/src/main/kotlin/com/munserv/auth/api/AuthRequest.kt
  - backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt
  - backend/src/main/kotlin/com/munserv/privacy/domain/Consent.kt
  - backend/src/main/kotlin/com/munserv/privacy/repository/ConsentEntity.kt
  - backend/src/main/kotlin/com/munserv/privacy/repository/ConsentRepository.kt
  - backend/src/main/kotlin/com/munserv/privacy/repository/JpaConsentRepository.kt
  - backend/src/main/kotlin/com/munserv/privacy/service/ConsentService.kt
  - backend/src/main/resources/db/migration/V047__create_consents.sql
  - domain/consent.md
  - domain/language.yaml
  - specs/contracts/openapi.json
tests_added:
  - backend/src/test/kotlin/com/munserv/privacy/api/RegistrationConsentTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/repository/ConsentRepositoryTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/service/ConsentServiceTest.kt
  - backend/src/test/kotlin/com/munserv/auth/service/RegistrationServiceTest.kt
---

# B51 · Registration stores which privacy notice the person accepted (Backend)

Read `domain/README.md`, `domain/consent.md` and `domain/privacy-notice.md` first. This handoff is complete on its own.

It uses `PrivacyNoticeService`, `NoticeVersion` and `NoticeLanguage` of B50 (#448). `RegistrationService` and `AuthController` are also changed by #379, B18 (#397) and B45 (#431): start from the newest master.

## Outcome
A new member's row and the consent to the notice that they saw are stored together.

## Acceptance criteria
- [ ] AC1 `POST /auth/register/web` with `noticeVersion` and `noticeLanguage` stores one consent with the member's id, that version, that language and the time.
- [ ] AC2 A version that is not the current one gets `409` with the code `notice_outdated`, and stores no member and no consent.
- [ ] AC3 The member and the consent are stored together or not at all. Rejecting the registration deletes both.
- [ ] AC4 A request with only one of the two fields, or with an unknown language, gets `400`. A request without both still answers `201` and stores no consent, because today's portal sends neither.
- [ ] AC5 `openapi.json` and `domain/` name the fields, the table and the classes.

## Contract
`WebRegisterRequest` today: `email`, `firstName`, `surname`, `phone`, `address`, `latitude`, `longitude`, `sectorId`. New, optional for now (B59 (#459) makes them required):
```json
{"noticeVersion": "placeholder-1", "noticeLanguage": "zu"}
```
`201` is unchanged: `{"message": "…", "memberId": "…"}`. This route has flat errors. New:
```json
{"error": "notice_outdated", "message": "The privacy notice has changed. Please read it again."}
```
Table `consents`: `id UUID` primary key, `member_id UUID NOT NULL REFERENCES members(id) ON DELETE CASCADE`, `notice_version VARCHAR(40) NOT NULL`, `notice_language VARCHAR(2) NOT NULL CHECK (notice_language IN ('en','af','zu'))`, `accepted_at TIMESTAMPTZ NOT NULL`, unique on `(member_id, notice_version)`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/api/RegistrationConsentTest.kt` (new; class annotations of `WebRegistrationApiContractTest`, and a new email in each test). Read rows with JDBC.
   - `` `should store the consent with the member when the current version is sent` ``.
   - `` `should store neither member nor consent when the version is outdated` ``. Send an email that is already registered too: the answer is still `notice_outdated`.
   - `` `should refuse the request when only one notice field is sent` ``, for each field, and an unknown language.
   - `` `should register without a consent when no notice field is sent` ``.
   - `` `should delete the consent when the registration is rejected` ``.
2. `backend/src/main/resources/db/migration/V0NN__create_consents.sql`: the next free number after the highest on master. Table comment: why it exists. The rollback goes in a comment.
3. `backend/src/main/kotlin/com/munserv/privacy/domain/Consent.kt` (new): `ConsentId` (follow `shared/types/MemberId`) and `Consent`. `.../privacy/repository/`: `ConsentRepository`, entity and JPA class, after `photos/repository`. Methods: `save` and `findByMemberId`. Test: `ConsentRepositoryTest.kt`.
4. `.../privacy/service/ConsentService.kt` (new): `fun check(version: NoticeVersion): Boolean` (is it the current one) and `fun record(memberId, version, language): Consent`, with the injected `Clock`. Test: `ConsentServiceTest.kt`.
5. `.../auth/service/RegistrationService.kt`: `WebRegistrationCommand` gets `notice: AcceptedNotice?` (version and language in one type, so that one without the other cannot exist). `registerMember` checks the version before everything else, returns the new `RegistrationResult.NoticeOutdated`, and records the consent after the member. Make sure that the method is `@Transactional`. Add the new result to each exhaustive `when`. Test: `RegistrationServiceTest`: the outdated version saves nothing, and no notice records nothing.
6. `.../auth/api/AuthRequest.kt` and `AuthController.kt`: the two fields, the `400` for a half pair, the `409`. Say in the field's description that it becomes required.
7. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
8. `domain/consent.md`: the Kotlin and database rows. `domain/language.yaml`, `consent`: the classes and `db: { tables: [consents] }`.

## Do not
- Do not make the fields required. The portal would stop registering people until W53 (#458) is merged.
- Do not write consents for members who exist, in the migration or in code. Nobody asked them.
- Do not touch `POST /auth/complete-registration`. No client calls it.
- Do not store an IP address or a browser name with the consent.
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
  title: A registration stores the accepted version
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/registerWeb
  steps:
    - Open the address above and press Try it out.
    - 'Send {"email": "consent.check@example.com", "firstName": "Consent", "surname": "Check", "phone": "+27820001122", "address": "1 Test Street", "latitude": -26.13, "longitude": 27.98, "sectorId": "550e8400-e29b-41d4-a716-446655440001", "noticeVersion": "placeholder-1", "noticeLanguage": "zu"}'
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select notice_version, notice_language, accepted_at from consents order by accepted_at desc limit 1"`'
  expect: The answer is 201, and the row shows placeholder-1, zu and the time of a moment ago.
  covers: [AC1]
- id: E2
  title: An old version is refused, and today's form still works
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/registerWeb
  probe:
    - {method: POST, path: /api/v1/auth/register/web, body: {email: old.notice@example.com, firstName: Old, surname: Notice, phone: "+27820001123", address: 1 Test Street, latitude: -26.13, longitude: 27.98, sectorId: 550e8400-e29b-41d4-a716-446655440001, noticeVersion: "0", noticeLanguage: en}, expect_status: 409, expect_body: notice_outdated}
    - {method: POST, path: /api/v1/auth/register/web, body: {email: old.notice@example.com, firstName: Old, surname: Notice, phone: "+27820001123", address: 1 Test Street, latitude: -26.13, longitude: 27.98, sectorId: 550e8400-e29b-41d4-a716-446655440001, noticeLanguage: en}, expect_status: 400}
  steps:
    - Send the body of E1 with another email and the version 0.
    - Send it again without the version, but with the language.
  expect: The first answer is 409 with notice_outdated, the second is 400.
  covers: [AC2, AC4]
```
