---
issue: 461
story: M37
title: "A deleted account leaves nothing on the phone"
platform: mobile
status: pending
depends_on: [413, 414, 415, 416, 417]
touches: [mobile/lib/features/auth, mobile/lib/features/report_queue, mobile/lib/shared/services, mobile/android, mobile/test, domain/queued-report.md, specs/privacy]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC3, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M37 · A deleted account leaves nothing on the phone (Mobile)

Read `domain/README.md`, `domain/personal-data.md` and `domain/queued-report.md` first. This handoff is complete on its own.

M20 (#413) brings `verifySession`, `renewSession` and `checkMember`; M21 (#414) `MemberFiles` and `ReportQueueStore`; M22 (#415) the queue that sends itself; M23 (#416) the copy of the list; M24 (#417) the photo cache. B53 (#451) builds the two answers below on the server; the app does not wait for it.

## Outcome
When the server says that the account is deleted, the app forgets that member completely. Nothing of any member goes into a backup.

## Acceptance criteria
- [ ] AC1 An answer `ACCOUNT_DELETED` to a call, or `account_deleted` to a refresh, deletes that member's queued reports, their copy of the list, the photo cache, the tokens, the profile, the email, the password, the PIN and the fingerprint login. The app then shows the login page.
- [ ] AC2 A queued report of that member is not sent, not then and not after another login on the same phone.
- [ ] AC3 The data of another member on the same phone stays, apart from the photo cache, which all members share.
- [ ] AC4 Any other refusal, a missing signal and a logout delete no queued report, as today.
- [ ] AC5 Android's backup and its transfer to a new phone leave out all data of the app.

## Contract
From any route except the refresh: `401` `{"error": {"code": "ACCOUNT_DELETED", "message": "…"}}`. From `POST /auth/refresh`: `401`, flat, `{"error": "account_deleted", "message": "…"}`. `AppError.fromDio` keeps neither code of a `401`, so read them from `DioException.response`.

For M40 (#464) this story adds `AuthNotifier.forgetMember(String memberId)`.

## Steps
Write the tests of steps 2 to 4 first and see them fail.
1. `mobile/lib/shared/services/member_files.dart`: `Future<void> deleteAll(String memberId)` deletes `<root>/members/<memberId>`. Afterwards, a `writeJson` for that member from a request that was still running must not make the folder again: keep the deleted ids in the instance and drop such writes. Test: `member_files_test.dart`.
2. `mobile/lib/features/auth/data/auth_repository.dart`: a pure `bool isAccountDeleted(DioException error)` that knows both forms. `checkMember()` gets the answer `AccountDeleted`, and `refreshToken` keeps the code. Test: `auth_repository_test.dart`: both forms, a `401` without a body, a `403`, HTML instead of JSON.
3. `mobile/lib/features/auth/providers/auth_providers.dart`: `forgetMember(memberId)`: stop the queue first, then `MemberFiles.deleteAll`, `BaseCacheManager.emptyCache()` of the photo cache, `SecureStorage.clearAll()`, and set `unauthenticated`. Each part runs also when one before it fails. `verifySession` and `renewSession` call it on `AccountDeleted`; `renewSession` then answers `refused`. Check that `clearAll` covers every key of `SecureStorageKeys`, the biometric ones and `user_sector` too. Test: `auth_providers_test.dart`.
4. `mobile/lib/features/report_queue/`: `ReportSender` turns `ACCOUNT_DELETED` into `LoginNeeded`, so that `renewSession` decides, and never into `Refused`. A send that is running when the member is forgotten writes nothing afterwards. Test: `report_queue_providers_test.dart` with a real store in a temporary folder: a queue of two reports, the server deletes the account between them, the folder is gone and stays gone; a second member's queue is still there.
5. `mobile/android/app/src/main/AndroidManifest.xml`: `android:allowBackup="false"` and `android:dataExtractionRules="@xml/data_extraction_rules"`. `res/xml/data_extraction_rules.xml` (new): exclude every domain in `<cloud-backup>` and in `<device-transfer>`; from Android 12 on, `allowBackup` does not stop a transfer. Test: `mobile/test/android_backup_test.dart`: the manifest and the file say so.
6. `domain/queued-report.md`: take "(story M37)" out of both lines. `specs/privacy/processors.md`, when I23 (#465) has written it: the row on Android's backup becomes `off`.

## Do not
- Do not wipe on a plain `401` or `403`. A member whose login ran out keeps the queue.
- Do not add a dialog or a page. The login page is enough; M40 (#464) says more after an erasure in the app.
- Do not try to send the queue one last time before the wipe.
- Do not turn off the backup for the debug build only.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The app forgets a deleted account and its waiting report
  as: other_member
  services: [db, backend, mobile]
  url: ProfilePage
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in on the phone as Thandi, then turn on airplane mode.
    - Report an issue with a photo, so that it waits on the phone.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''deleted'' where email = ''thandi.nkosi@example.com''"`'
    - Turn off airplane mode and open the app again.
  expect: The app shows the login page, asks for an email and not for a PIN, and the report was not sent.
  covers: [AC1]
- id: E2
  title: The waiting report does not come back
  as: other_member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set status = ''active'' where email = ''thandi.nkosi@example.com''"`'
    - Log in as Thandi again and open My Reports.
  expect: The report from E1 is not there, and it is not waiting either.
  covers: [AC2]
- id: E3
  title: A normal logout keeps a waiting report
  as: member
  services: [db, backend, mobile]
  url: MyReportsPage
  steps:
    - Log in as John, turn on airplane mode and report an issue with a photo.
    - Log out, turn off airplane mode, and log in as John again.
  expect: The report is sent and stands in My Reports.
  covers: [AC4]
```
