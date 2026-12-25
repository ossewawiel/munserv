---
issue: 459
story: B59
title: "Nobody can register without accepting the privacy notice"
platform: backend
status: pending
depends_on: [449, 458]
touches: [backend/src/main/kotlin/com/munserv/auth, scripts/dev-seed.py, web/e2e, specs/contracts/openapi.json, domain/consent.md]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B59 · Nobody can register without accepting the privacy notice (Backend)

Read `domain/README.md` and `domain/consent.md` first. This handoff is complete on its own.

B51 (#449) made the two fields optional, because the portal did not send them. W53 (#458) sends them. Merge this only after W53 (#458) is on master.

## Outcome
The server refuses a registration without a consent, whoever sends it.

## Acceptance criteria
- [ ] AC1 `POST /auth/register/web` without `noticeVersion` or without `noticeLanguage` gets `400`, and stores nothing.
- [ ] AC2 With both, everything works as before. The demo accounts of `scripts/dev-seed.py` still get made, with a consent.
- [ ] AC3 `openapi.json` lists both fields as required. The old route `POST /auth/complete-registration`, which stores no consent, is gone.

## Contract
`WebRegisterRequest`: `noticeVersion` and `noticeLanguage` join `required`. The `400` has the form that the route gives today for a missing `email`. The operation `completeRegistration` leaves the contract: no client in the app, the portal or the scripts calls it, and it would be a way around the consent.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/api/RegistrationConsentTest.kt`: turn `` `should register without a consent when no notice field is sent` `` into `` `should refuse the request when no notice field is sent` ``.
2. `backend/src/main/kotlin/com/munserv/auth/api/AuthRequest.kt`: `@NotBlank` on both fields, as on `email`, and take "becomes required" out of the description. `AuthController.kt` and `WebRegistrationCommand`: `notice` is not null any more.
3. Only when the owner has agreed in a comment on #459, because deleting a feature is the owner's choice; without it, end with `BLOCKED: the owner has not agreed to remove complete-registration`. Remove `completeRegistration`: the route, its request type, `CompleteRegistrationCommand`, the service method, its line in `SecurityConfig.kt` and its tests. First search `mobile/lib`, `web/src`, `scripts` and `infrastructure/mock-api` for `complete-registration`; the mock API has it, and loses it too. When a real client calls it, stop and end with `BLOCKED: complete-registration has a caller`.
4. Give the fields to every other test that registers through the route: search `backend/src/test` for `register/web`. Use the version from `PrivacyNoticeService`, not a fixed text.
5. `scripts/dev-seed.py`, `ensure_member`: read `GET /privacy-notice?language=en` first, and send its version and `en`.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
7. `domain/consent.md`: "Neither is stored without the other" is now true for every registration; check the text.

## Do not
- Do not accept an empty text as a version.
- Do not remove `register`, `verifyOtp` or `checkPhone` here, though no screen uses them. That is a different clean-up; open an issue with `type:tech-debt` if none exists.
- Do not touch members who exist. The app asks them (M39 (#463)).
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd ../web && pnpm typecheck && pnpm test:run
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: A registration without the notice is refused
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/registerWeb
  probe: {method: POST, path: /api/v1/auth/register/web, body: {email: no.notice@example.com, firstName: No, surname: Notice, phone: "+27820001124", address: 1 Test Street, latitude: -26.13, longitude: 27.98, sectorId: 550e8400-e29b-41d4-a716-446655440001}, expect_status: 400}
  steps:
    - Open the address above and send a registration without the two notice fields.
  expect: The answer is 400.
  covers: [AC1]
- id: E2
  title: The portal and the demo accounts still work
  as: none
  services: [db, backend, web]
  url: http://localhost:3000/register
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Open the address above, fill in the form with a new email, accept the notice and send it.
  expect: The command ends without an error, and the page says that the registration was sent.
  covers: [AC2]
```
