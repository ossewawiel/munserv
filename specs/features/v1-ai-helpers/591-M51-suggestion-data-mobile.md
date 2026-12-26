---
issue: 591
story: M51
title: "The app can ask for a suggestion without ever waiting for it"
platform: mobile
status: pending
depends_on: [583, 400]
touches: [mobile/pubspec.yaml, mobile/lib/features/report_suggestion, mobile/test, domain/language.yaml]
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

# M51 · The app can ask for a suggestion without ever waiting for it (Mobile)

Read `domain/README.md`, `domain/ai-helper.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

No page uses this yet; M52 (#592) does. The photos of a report are up to 1,920 px wide. The server needs 1,000 px at most, and a member pays for the data.

## Outcome
One provider gives a suggestion or nothing for a photo, and has no error to show.

## Acceptance criteria
- [ ] AC1 For a photo the app sends a copy of at most 1,000 px on the long side, and gets a type and a description in the language of the app, or nothing.
- [ ] AC2 Nothing is the answer for every failure: no signal, `204`, any error, or no answer within 8 seconds. The app tries once.
- [ ] AC3 The app asks `GET /ai-helpers` first, at most once an hour, and sends no photo when suggestions are off or there is no signal.
- [ ] AC4 When the member changes or removes the photo, an answer for the old one is thrown away and its request stopped.
- [ ] AC5 The copy is never written to the phone, and no log line holds the text.

## Contract
From B123 (#583): `GET /ai-helpers` answers `{"reportSuggestion": true}`. `POST /issues/suggestion`, multipart with `file` and `language` (`en`, `af`, `zu`), answers `200` `{"type": "pothole", "description": "…"}` or `204`. `type` is one of the seven of `domain/issue-type.md`.

## Steps
Write each test before its code.
1. `mobile/pubspec.yaml`: the package `image`, for the smaller copy. `mobile/lib/features/report_suggestion/data/small_copy.dart` (new): decode, `bakeOrientation`, scale, JPEG at quality 80, in `compute`. Test: a wide, a tall and a small picture, one with an orientation, and bytes that are no image (null).
2. `mobile/lib/features/report_suggestion/domain/report_suggestion.dart` (new, Freezed): `type` as `IssueType`, `description`. An unknown type gives no suggestion.
3. `mobile/lib/features/report_suggestion/data/suggestion_api.dart` and `suggestion_repository.dart` (new): `Future<ReportSuggestion?>`, with a `CancelToken` and time limits of their own on the request. Test with a fake Dio adapter: `200`, `204`, `400`, `401`, `500`, a slow answer, no signal, an answer that is not JSON. A `401` here must not log the member out: look at what the interceptor in `mobile/lib/shared/providers/dio_provider.dart` does.
4. `mobile/lib/features/report_suggestion/providers/suggestion_providers.dart` (new): `reportSuggestionProvider(photoPath)`, auto-dispose, which cancels when nobody listens. Test: change the photo while the first request runs.
5. `domain/language.yaml`, `ai-helper`: the names under `dart`.

## Do not
- Do not put a suggestion or a photo into the queue of reports. Without signal nothing shows.
- Do not show a message for a failure.
- Do not change the photo that goes with the report.
- Do not change a page here.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd mobile && dart run build_runner build --delete-conflicting-outputs
dart format --set-exit-if-changed lib test widgetbook && flutter analyze --fatal-infos && flutter test
flutter build apk --debug
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
