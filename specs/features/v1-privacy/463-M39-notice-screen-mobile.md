---
issue: 463
story: M39
title: "The app shows the privacy notice, and asks when it is new"
platform: mobile
status: pending
depends_on: [450, 462, 649]
touches: [mobile/lib/features/privacy, mobile/lib/features/profile, mobile/lib/routing, mobile/lib/app.dart, mobile/lib/l10n, mobile/widgetbook, design/registry/mobile.md, scripts/console/smoke.yaml]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# M39 · The app shows the privacy notice, and asks when it is new (Mobile)

Read `domain/README.md`, `domain/privacy-notice.md` and `domain/consent.md` first. This handoff is complete on its own.

It uses the providers of M38 (#462).

## Outcome
A member can always find the notice, and a member who has not accepted the current one is asked each time the app opens, without being stopped.

## Acceptance criteria
- [ ] AC1 Profile has an entry that opens the notice. The member can read it in English, Afrikaans or isiZulu, whatever the language of the app.
- [ ] AC2 A member who has a notice to accept sees it when the app opens. That holds for a changed notice and for a member who registered before there was one.
- [ ] AC3 After accepting, the app does not ask again until the notice changes. "Later" closes it until the next time the app opens, and every part of the app works meanwhile.
- [ ] AC4 Without signal the app does not ask, and reporting works. A notice that changed while it was open is loaded again and says so.
- [ ] AC5 The texts around the notice stand in the `.arb` files. Widgetbook shows the states, and analyze, tests and goldens pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-privacy/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the notice from Profile in each language, loading, and without signal; the same notice when it asks to be accepted, while it sends, when it changed meanwhile, and when sending fails; the entry on Profile.

## Contract
Through M38 (#462): `privacyNotice(NoticeLanguage)`, `noticeToAccept` and `PrivacyActions.accept`. An empty line in a section's `text` separates paragraphs. No other API.

## Steps
1. `mobile/lib/features/privacy/presentation/widgets/privacy_notice_text.dart` (new): title, headings and paragraphs as plain text, with the choice of language. Headings are headings for a screen reader. Test: `privacy_notice_text_test.dart`.
2. `mobile/lib/features/privacy/presentation/pages/privacy_notice_page.dart` (new): reading, and with `toAccept` also accepting and "later". Test: `privacy_notice_page_test.dart`: loading, no signal, accept, outdated, a failure that keeps the page open.
3. `mobile/lib/routing/app_router.dart`: the route `/privacy-notice`, for a logged-in member.
4. `mobile/lib/features/privacy/presentation/notice_prompt.dart` (new): a small widget that listens to `noticeToAccept` and opens the page once for each start of the app. Mount it in `mobile/lib/app.dart` beside the widget of M22 (#415). It waits until the member is on Home, and never covers a report that is being written. Test: `notice_prompt_test.dart`: asks once, not again after "later", again after a new start, never without signal, never during a login or on the report page.
5. `mobile/lib/features/profile/presentation/pages/profile_page.dart`: the entry. Test: `profile_page_test.dart`.
6. `mobile/lib/l10n/*.arb`: the texts, in every language that ships at that time. Widgetbook use cases, goldens and `design/registry/mobile.md`. `scripts/console/smoke.yaml`: a journey that opens the notice.

## Do not
- Do not lock the app until the member accepts. `domain/consent.md` says why.
- Do not add a page to the registration: that happens in the portal (W53 (#458)).
- Do not show the notice's version number to the member as if it were a text.
- Do not add a promise or a summary of your own above the notice.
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
  title: John, who registered before there was a notice, is asked
  as: member
  services: [db, backend, mobile]
  url: PrivacyNoticePage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "delete from consents where member_id = ''550e8400-e29b-41d4-a716-446655440010''"`'
    - Open the app as John and wait on Home.
    - Choose later, and look at the issue list.
    - Close the app fully and open it again.
  expect: The notice opens both times, and after later the app works as always.
  covers: [AC2, AC3]
- id: E2
  title: After accepting, the app does not ask again
  as: member
  services: [db, backend, mobile]
  url: PrivacyNoticePage
  steps:
    - Accept the notice.
    - Close the app fully and open it again.
    - Open Profile, open the notice, and switch to isiZulu.
  expect: The app does not ask, and the notice can be read from Profile in isiZulu.
  covers: [AC1, AC3]
- id: E3
  title: Without signal the app does not ask
  as: member
  services: [db, backend, mobile]
  url: HomePage
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "delete from consents where member_id = ''550e8400-e29b-41d4-a716-446655440010''"`'
    - Turn on airplane mode, close the app fully and open it again.
  expect: Home opens without the notice, and Report an Issue works.
  covers: [AC4]
```
