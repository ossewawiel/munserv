---
issue: 663
story: FIX663
title: "A ground admin's answer on site reaches the server and says what they saw"
platform: mobile
status: completed
depends_on: []
touches: [mobile/lib/features/verification, mobile/lib/shared/models, domain/verification.md, domain/language.yaml]
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-26"
files_changed:
  - domain/language.yaml
  - domain/verification.md
  - mobile/lib/features/verification/presentation/pages/verify_issue_page.dart
  - mobile/lib/features/verification/providers/verification_providers.dart
  - mobile/lib/features/verification/providers/verification_providers.g.dart
  - mobile/lib/shared/models/verification.dart
  - mobile/lib/shared/models/verification.freezed.dart
  - mobile/lib/shared/models/verification.g.dart
tests_added:
  - mobile/test/shared/models/verification_test.dart
  - mobile/test/features/verification/verification_fixtures.dart
  - mobile/test/features/verification/providers/verification_providers_test.dart
  - mobile/test/features/verification/presentation/pages/verify_issue_page_test.dart
---

# #663 · A ground admin's answer on site says what they saw (Mobile)

Read `domain/README.md`, `domain/verification.md`, `domain/issue-state.md` and `mobile/CLAUDE.md` first. This handoff is complete on its own. The evidence is in `663-verification-answers-investigation.md`; read it only if a step surprises you.

Today no answer leaves the phone, not even a yes: the pending check is never loaded, and its JSON does not parse. `ui` is false because the page keeps its layout and every text exists. In the dialog, one list gains a row, and the title follows the button.

## Outcome
A ground admin can say that an issue is not there or that a repair is bad, and the issue moves on.

## Acceptance criteria
- [ ] AC1 At a check of a fix, "Not Fixed" is the first choice in the dialog. It sends `not_fixed` without a reason, and the issue becomes `reopened`.
- [ ] AC2 At a check of a new issue, "Cannot find the issue" and "This is not actually an issue" send `not_found` with their reason, and the issue becomes `rejected`. Every other choice sends `cannot_verify` with its reason, and the state stays.
- [ ] AC3 The main button sends `confirmed` on the first tap, on a page that was opened from a message. It sends no reason, also after a reason was chosen and cancelled.
- [ ] AC4 Each reason goes out in its wire spelling, such as `cannot_find`.
- [ ] AC5 Without a pending check for this issue and this type, the page says "Verification request not found" and sends nothing. It never answers the check of another issue or of the other type.
- [ ] AC6 After an answer, the app shows the new state of the issue without a restart.

## Contract
Existing routes, unchanged. `GET /members/me/pending-verifications`:
```json
{"items": [{"verificationId": "…", "issueId": "…", "issueType": "pothole", "issueDescription": null, "verificationType": "fix", "latitude": -26.13, "longitude": 27.98, "requestedAt": "2026-12-26T10:21:33.684414Z", "distance": null}]}
```
`POST /issues/{issueId}/verify` takes `{verificationId, result, reason?, note?, photoId?}`. `reason` is required for `cannot_verify`.

| Choice | `existence` | `fix` |
|---|---|---|
| `VerificationResult.notFixed` | not offered | `not_fixed`, no reason |
| `cannotFind`, `notAnIssue` | `not_found` + reason | `cannot_verify` + reason |
| `busy`, `away`, `wrongLocation` | `cannot_verify` + reason | `cannot_verify` + reason |

## Steps (each test before its code)
1. `mobile/lib/shared/models/verification.dart`. Test: `mobile/test/shared/models/verification_test.dart` (new).
   - `PendingVerification`: `latitude` and `longitude` in place of `location`. Test: `` `should parse the pending check that the server sends` `` with the JSON above.
   - `toApiString()` on `VerificationReason` and `VerificationResult`, written as in `issue_state.dart`. Test each value against the wire values in `domain/language.yaml`.
   - `VerificationAnswer` (new, Freezed): `result` and an optional `reason`; the constant `VerificationAnswer.confirmed`; `displayName`, which is the name of the reason, or else of the result; and `static List<VerificationAnswer> noAnswers(VerificationType type)`, which gives the table. The order is `notFixed` for a fix, then the reasons in the order of the enum. Test the whole list for both types.
2. `mobile/lib/features/verification/providers/verification_providers.dart`, `submit`. Test: `mobile/test/features/verification/providers/verification_providers_test.dart` (new, a mock repository).
   - It takes `issueId`, `VerificationType type`, `VerificationAnswer answer`, `note` and `photo`. It asks `repository.getPendingVerifications()` each time and takes the item whose `issueId` and `verificationType` both match.
   - No match: the new state `VerificationSubmitStateNotFound`, and nothing is sent. A failed list: the error state. Otherwise it sends the wire strings of the answer.
   - On success it invalidates `issueDetailProvider(issueId)`, `issuesProvider` and `myIssuesProvider`. Delete `PendingVerificationsNotifier` and `pendingVerificationCount`: nothing reads them after this.
   - Tests: a match among checks of other issues and of the other type; no match; an empty list; a failed list; `cannot_find` spelled right; a fresh issue after success.
3. `mobile/lib/features/verification/presentation/pages/verify_issue_page.dart`. Test: `mobile/test/features/verification/presentation/pages/verify_issue_page_test.dart` (new).
   - `_submit` takes a `VerificationAnswer`. Remove `_selectedReason` from the page: the choice lives in the dialog only.
   - The dialog lists `VerificationAnswer.noAnswers(type)`. Its title is the label of the button that opened it. `VerificationSubmitStateNotFound` shows `l10n.verificationNotFound`.
   - Tests, for both types: yes on the first tap; each choice sends its pair; cancel, then yes, sends no reason; no match shows the text and sends nothing.
4. `domain/verification.md`: put the table of the contract under Values, with the texts of the choices. Extend the first invariant with "a `not_found` existence outcome moves it to `rejected`". `domain/language.yaml`: add `VerificationAnswer` to the `dart` names of `verification`.

## Do not
- Do not change a button label, add a text or move a part of the page. M67 (#650) gives the page its new words and look.
- Do not add a value to an enum, change the server, or make the photo or the note required. #255 owns the history and the legal check.
- Do not load the messages again here. `664-check-message-closes-mobile.md` does that.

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
Run `python3 scripts/dev-seed.py` before each check. It leaves one check of a new issue for Sipho.

```yaml
- id: E1
  title: A bad repair is opened again
  as: ground_admin
  services: [db, backend, web, mobile]
  url: VerifyIssuePage
  steps:
    - In the portal, as the sector admin, move an issue to Fixed and copy its id.
    - 'As the sector admin, send {"type": "fix"} for it at http://localhost:8080/swagger-ui/index.html#/Verifications/requestVerification.'
    - Log in to the app as the ground admin, open the newest message and tap Verify Now.
    - Tap Not Fixed, choose Not Fixed and tap Submit.
    - Open the issue in the app.
  expect: The app says the verification is submitted, and the issue shows Reopened.
  covers: [AC1, AC6]
- id: E2
  title: A report of something that is not there
  as: ground_admin
  services: [db, backend, mobile]
  url: VerifyIssuePage
  steps:
    - Open the message about a new issue, tap Verify Now and tap Cannot Verify.
    - Choose Cannot find the issue and tap Submit.
    - Open the issue in the app.
  expect: The issue shows Rejected.
  covers: [AC2, AC6]
- id: E3
  title: Yes works at the first tap
  as: ground_admin
  services: [db, backend, mobile]
  url: VerifyIssuePage
  steps:
    - Close the app, open it again, open the message about a new issue and tap Verify Now.
    - Tap Cannot Verify, choose a reason, tap Cancel, then tap Confirm Issue Exists.
  expect: The app says the verification is submitted, and the issue shows Confirmed.
  covers: [AC3]
```
