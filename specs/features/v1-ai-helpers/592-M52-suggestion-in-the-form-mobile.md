---
issue: 592
story: M52
title: "The report form offers a type and a description from the photo"
platform: mobile
status: pending
depends_on: [591, 418]
touches: [mobile/lib/features/issues, mobile/lib/features/report_suggestion, mobile/lib/l10n, mobile/test, mobile/widgetbook, design/registry/mobile.md]
ui: true
user_facing: true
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

# M52 · The report form offers a type and a description from the photo (Mobile)

Read `domain/README.md`, `domain/ai-helper.md`, `domain/issue-type.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own.

`report_issue_page.dart` has four steps: photo, type, location, review. M25 (#418) changes what Submit does. The suggestion comes from M51 (#591).

## Outcome
A member who agrees taps twice less, and one who does not agree notices no difference.

## Acceptance criteria
- [ ] AC1 After the first photo the app asks for a suggestion while the member goes on. No step waits for it, and nothing shows that it is on its way.
- [ ] AC2 On the type step the suggested type is marked as a suggestion. It is not chosen: the member taps it, or another one.
- [ ] AC3 Where the description is written, the suggested text can be taken over with one tap, and then changed like own text. It never replaces text that is there already.
- [ ] AC4 Without a suggestion the form looks as it does today: no empty place, no message.
- [ ] AC5 An answer that comes late moves nothing under the member's finger, and changes no step that they have left.
- [ ] AC6 The report holds what the member chose, and no mark that there was a suggestion.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-ai-helpers/`, at 390x844. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the type step with a suggested type, before and after a choice, and with another type chosen; the description with an offered text, after taking it over, and with own text already there; both steps without a suggestion.

## Contract
None changes. The report goes out as before.

## Steps
Write step 1 first and see it fail.
1. `mobile/test/features/issues/presentation/pages/report_issue_page_test.dart` (from #400): one test for each criterion, with a fake repository that the test answers when it wants. Look at the `ReportIssueRequest` that goes to the queue for: taken over, changed, another type chosen, ignored.
2. `mobile/lib/features/issues/presentation/pages/report_issue_page.dart`: listen to `reportSuggestionProvider` with the first photo. Keep the suggestion beside `_selectedType` and `_description`, never in them. When the member removes or changes the first photo, the suggestion goes; what they chose stays.
3. `mobile/lib/features/report_suggestion/presentation/widgets/` (new): the mark for the type and the offer for the text, as the canvas shows them. Tests, goldens in light and dark, Widgetbook use cases and rows in `design/registry/mobile.md`.
4. An answer that arrives while its step is on the screen appears in a place that is there already, or without moving a type tile. Test: the position of a tile before and after.
5. The texts in `mobile/lib/l10n/app_en.arb`, and in the other languages when M7 has added them, each with a description. The mark has a label for a screen reader.

## Do not
- Do not choose the type for the member. A wrong type that nobody read is worse than none.
- Do not ask again for each photo. The first one counts.
- Do not show a spinner or "AI is thinking".
- Do not offer a suggestion when a refused report is corrected.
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

## Eyeball
```yaml
- id: E1
  title: The member takes over a suggestion
  as: member
  services: [db, backend, web, mobile]
  url: ReportIssuePage
  steps:
    - "`python3 scripts/fake-ai.py --background --suggest water_leak`"
    - Log in as John, tap Report and take a photo.
    - Go on, tap the suggested type, and go on to the description.
    - Take over the suggested text, add a word, and submit.
    - Log in to the portal as the sector admin and open the new issue.
  expect: Water leak was marked but not chosen, and the portal shows the text with the added word.
  covers: [AC1, AC2, AC3, AC6]
- id: E2
  title: The member ignores a suggestion
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - Report again with a photo, tap Pothole, write your own text, and submit.
  expect: The report has the type pothole and your own text, and nothing asked you to explain.
  covers: [AC2, AC6]
- id: E3
  title: A slow or dead service is not noticed
  as: member
  services: [db, backend, mobile]
  url: ReportIssuePage
  steps:
    - "`python3 scripts/fake-ai.py --background --slow 5`"
    - Take a photo and stay on the type step for ten seconds.
    - "`python3 scripts/fake-ai.py --background --down`"
    - Start a new report with a photo and go through all steps.
  expect: In the first report no tile moves when the mark appears, and in the second there is no suggestion and no message.
  covers: [AC4, AC5]
```
