---
issue: 462
story: M38
title: "The app can read the notice, accept it, and export or erase"
platform: mobile
status: pending
depends_on: [461]
touches: [mobile/lib/features/privacy, mobile/lib/features/auth, mobile/lib/shared/providers, mobile/test/features/privacy, domain]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M38 · The app can read the notice, accept it, and export or erase (Mobile)

Read `domain/README.md`, `domain/privacy-notice.md`, `domain/consent.md` and `domain/personal-data.md` first. This handoff is complete on its own.

No page uses this yet; M39 (#463) and M40 (#464) do. B50 (#448), B52 (#450), B55 (#453) and B57 (#455) build the routes; when they are on master, check the types against `specs/contracts/openapi.json`.

## Outcome
A page can read and accept the notice, get the export as a file and erase the account through one repository, with typed answers.

## Acceptance criteria
- [ ] AC1 The app reads the notice in a given language, and knows from the profile whether the member still has to accept one.
- [ ] AC2 Accepting sends the version and the language of the text that was read, and the profile then asks for nothing. An outdated version gives a typed answer.
- [ ] AC3 The export arrives as a file in the temporary folder, with the server's file name. A failed download leaves no file, and an older export is deleted first.
- [ ] AC4 An erasure with the right password forgets the member on the phone (M37 (#461)). A wrong password gives a typed answer, and changes nothing.
- [ ] AC5 No signal gives a typed answer for each call. Analyze and all tests pass.

## Contract
- `GET /privacy-notice?language=en`: `{"version": "placeholder-1", "language": "en", "title": "…", "sections": [{"heading": "…", "text": "…"}]}`.
- `GET /members/me` gets `"noticeToAccept": "placeholder-1"`, absent when there is nothing to accept.
- `POST /members/me/consents` with `{"noticeVersion": "placeholder-1", "language": "en"}`: `204`, or `409` `NOTICE_OUTDATED`.
- `GET /members/me/export`: `application/zip` with `Content-Disposition: attachment; filename="munserv-export-2026-12-25.zip"`, or `503` `EXPORT_UNAVAILABLE`.
- `POST /members/me/erasure` with `{"password": "…"}`: `204`, or `400` `INVALID_PASSWORD`.

Errors have the form `{"error": {"code": "…", "message": "…"}}`. `AppError.fromDio` keeps the code only for a `409`; read the others from `DioException.response`.

## Steps
Write each test before its code.
1. `mobile/lib/features/privacy/domain/privacy_notice.dart` (new, Freezed, `fromJson`): `PrivacyNotice`, `NoticeSection`, and the enum `NoticeLanguage` (`en`, `af`, `zu`) with `forLocale(Locale)`, English for any other. Test: `privacy_notice_test.dart`.
2. `mobile/lib/features/privacy/domain/privacy_results.dart` (new): sealed `AcceptNoticeResult` (`Accepted`, `NoticeOutdated`, `AcceptFailed`), `ExportResult` (`ExportReady(File)`, `ExportUnavailable`, `ExportFailed`) and `EraseResult` (`Erased`, `WrongPassword`, `EraseFailed`). The failed ones carry the `AppError`.
3. `mobile/lib/features/privacy/data/privacy_api.dart` (new): the four calls. The export uses `Dio.download` to a `.part` file and renames it, with a receive timeout of five minutes. Take only the last part of the server's file name, and only when it matches `[A-Za-z0-9.-]+\.zip`. Test: `privacy_api_test.dart` with a fake `HttpClientAdapter`: paths, bodies, a file name with a folder in it, a download that breaks off.
4. `mobile/lib/features/privacy/data/privacy_repository.dart` (new): maps the answers to the results of step 2. Test: `privacy_repository_test.dart`, one case for each code and no signal.
5. `mobile/lib/features/auth/domain/member_profile_response.dart` and the profile model: `String? noticeToAccept`. A stored profile from an older app version still loads. Test: `member_profile_response_test.dart`.
6. `mobile/lib/features/privacy/providers/privacy_providers.dart` (new): `privacyNotice(NoticeLanguage)`; `noticeToAccept`, from the member in `authProvider`; and a `PrivacyActions` notifier with `accept(PrivacyNotice)`, `export()` and `erase(password)`. `accept` reads the member again through `verifySession()`. `erase` calls `AuthNotifier.forgetMember` after a `204`, and only then. Test: `privacy_providers_test.dart`.
7. `mobile/lib/shared/providers/dio_provider.dart`: it prints the body of every request and answer. Print no body for a path under `/members/me` or `/auth`, where the password and the profile stand. Test: `mobile/test/shared/providers/dio_provider_test.dart`, on a small pure function that decides it.
8. `domain/privacy-notice.md`, the Dart row, and `domain/language.yaml`: `PrivacyNotice`.

## Do not
- Do not add a page, a dialog or a text for a person. M39 (#463) and M40 (#464) do, after the canvas.
- Do not ship a copy of the notice in the app. An old text would be accepted.
- Do not keep a consent on the phone to send it later. The member reads the notice again when there is signal.
- Do not store the password that the member types for the erasure, and do not fill it in from the stored one.
- Do not log a name, a password or the content of a file.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test && flutter analyze --fatal-infos && flutter test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
