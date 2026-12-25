---
issue: 508
story: M45
title: "A suspended member is logged out and keeps waiting reports"
platform: mobile
status: pending
depends_on: [413, 415]
touches: [mobile/lib/features/auth, mobile/lib/features/report_queue, mobile/lib/shared/providers/dio_provider.dart]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M45 · A suspended member is logged out and keeps waiting reports (Mobile)

Read `domain/README.md`, `domain/member.md` and `domain/queued-report.md` first. This handoff is complete on its own.

M20 (#413) already ends the session when `GET /members/me` answers `403` at the start. M22 (#415) treats a `403` to a report as a final refusal, which would be wrong here. M37 (#461) handles a deleted account in the same places and wipes the phone; this story must not. B79 (#498) builds the two answers on the server; the app does not wait for it.

## Outcome
A suspension ends the session at the next call and costs the member nothing else.

## Acceptance criteria
- [ ] AC1 When any call answers `ACCOUNT_SUSPENDED`, or a refresh `account_suspended`, the app ends the session and shows the login.
- [ ] AC2 Nothing of the member is deleted: queued reports, their photos, the copy of the list, the email, the PIN and the fingerprint login stay.
- [ ] AC3 A queued report that meets the suspension keeps waiting and is not refused. It goes out after the member is reinstated and logs in again.
- [ ] AC4 Every other `403` does what it does today.
- [ ] AC5 A login while suspended says that the account is suspended, in place of "Access denied".

## Contract
From any route except the refresh: `403` `{"error": {"code": "ACCOUNT_SUSPENDED", "message": "…"}}`. From `POST /auth/refresh` and `POST /auth/member/login`: `403`, flat, `{"error": "account_suspended", "message": "Your account has been suspended"}`. `AppError.fromDio` keeps neither code of a `403`, so read them from `DioException.response`.

## Steps
Write the tests of steps 1 to 4 first and see them fail.
1. `mobile/lib/shared/utils/account_answers.dart` (new): a pure `bool isAccountSuspended(DioException error)` that knows both forms. When M37 is on master, put it beside its `isAccountDeleted`. Test: both forms, a `403` with another code, a `403` without a body, HTML in place of JSON.
2. `mobile/lib/shared/providers/dio_provider.dart`: on such an answer, `onError` reports it through a small `accountSuspendedProvider`, a broadcast stream that both sides read, and passes the error on. `dioProvider` must not read `authProvider`: that one depends on it. Test: `mobile/test/shared/providers/dio_provider_test.dart`.
3. `mobile/lib/features/auth/providers/auth_providers.dart`: `AuthNotifier` listens and ends the session once, with `clearSession` and `unauthenticated`, also when three calls fail together. `renewSession` answers `refused` for `account_suspended`. Test: `auth_providers_test.dart`: after the answer the email, the PIN and the biometric keys are still in storage.
4. `mobile/lib/features/report_queue/data/report_sender.dart`: `ACCOUNT_SUSPENDED` is `LoginNeeded` and never `Refused`. Test: `report_queue_providers_test.dart` with a real store in a temporary folder: a report meets the suspension, the member logs in again after the reinstatement, and the report goes out once.
5. `mobile/lib/shared/utils/app_error.dart`, `fromDio`: a `403` with `account_suspended` keeps the server's message; every other `403` stays "Access denied". Test: `mobile/test/shared/utils/app_error_test.dart`.

## Do not
- Do not call `forgetMember` of M37. A suspension can end.
- Do not end the session on every `403`. A report for another sector gets one too.
- Do not add a page or a dialog. The email explains the suspension, and the login shows the message where it shows every error.
- Do not ask the server again and again whether the suspension is over.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The app logs a suspended member out
  as: other_member
  services: [db, backend, mobile]
  url: EmailLoginPage
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in on the phone as Thandi, turn on airplane mode, and report an issue with a photo.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''suspended'' where email = ''thandi.nkosi@example.com''"`'
    - Turn off airplane mode and open Issues.
    - Log in again with the PIN.
  expect: The app shows its login, and the second login says that the account is suspended.
  covers: [AC1, AC2, AC5]
- id: E2
  title: The waiting report survives
  as: other_member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''active'' where email = ''thandi.nkosi@example.com''"`'
    - Log in with the PIN and open My Reports.
  expect: The report from E1 is sent and stands in the list once.
  covers: [AC2, AC3]
```
