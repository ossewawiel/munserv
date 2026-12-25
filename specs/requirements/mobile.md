# Mobile Requirements

## MVP Stories

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| M1 | Login with email/password | Enter email + password → if first login: change password → setup PIN → access app | 🟢 Done | [#3](https://github.com/ossewawiel/munserv/issues/3) |
| M2 | Login with PIN/biometric | Enter PIN or use fingerprint → access app | 🟢 Done | - |
| M3 | View issues on map | See map centered on my sector with issue markers | 🟢 Done | - |
| M4 | View issue list | See list of issues, filter by type/state | 🟢 Done | - |
| M5 | Report new issue | Take photo → select type → confirm location → submit | 🟢 Done | - |
| M6 | View issue details | See photo(s), type, state, location, timestamps | 🟢 Done | - |
| M7 | View my reports | See list of issues I reported with current status | 🟢 Done | - |

## Quick Login Stories (demo and dev builds only)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| M8 | As a tester on a demo or dev build of the app, I can pick a member account from a dropdown on the email login page, so that I am logged in as that member without typing | `DEMO_ACCOUNTS` from `--dart-define-from-file` shows a Quick login dropdown above the form on `EmailLoginPage` ǀ Options under Member and Ground admin, each "<Role> · <name>" ǀ Picking fills email and password and submits; first-login steps follow ǀ A failed quick login shows the normal error banner ǀ No define: no dropdown ǀ ARB strings; Widgetbook use-case and goldens; format, analyze, tests, debug APK pass ǀ Matches the approved canvas | 🟢 Done | [#209](https://github.com/ossewawiel/munserv/issues/209) |
| M9 | As a tester, I can check the app's quick login against the approved canvas and in Widgetbook from the M8 Eyeball block, so that every M8 acceptance criterion has a manual check | M8 Eyeball has a phone check against canvas frames Main and QuickLoginOpen ǀ M8 Eyeball has a Widgetbook QuickLoginDropdown > Default check that toggles Enabled ǀ M8 checks cover all seven M8 criteria ǀ Only the M8 Eyeball block changes; it parses | 🔴 Pending | [#221](https://github.com/ossewawiel/munserv/issues/221) |

## Security and Photo Integrity Stories (v1 milestone M1)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| M10 | As an administrator, I get reports with photos taken on the spot, because the app's report page no longer offers the phone's gallery | Without a photo, the report page offers Take Photo and no gallery choice ǀ With one to four photos, a tap on the add tile opens the camera at once, without a menu ǀ The limit of five photos, removing a photo, and the messages for a photo that is too large or of the wrong format work as before | 🔴 Pending | [#400](https://github.com/ossewawiel/munserv/issues/400) |

## Photos That Survive Stories (v1 milestone M2)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| M20 | As a member, I can open the app without signal and still be logged in, so that I can report a problem where there is no signal | With a stored session, the app opens on Home as that member without waiting for the server, with the stored profile and sector. This also holds without signal ǀ No signal, a timeout and a server error (5xx) never clear the session ǀ When the server answers, the app stores the new profile and sector, and the pages show them ǀ When the access token has expired, the app renews it once and the member stays logged in. When the server refuses the renewal, or answers `403` or `404` for the member, the app clears the session and shows the login | 🔴 Pending | [#413](https://github.com/ossewawiel/munserv/issues/413) |
| M21 | As a member, I can trust the phone to keep my report and its photos, so that closing the app or an empty battery loses nothing | A saved report holds its type, location, sector, description, time and one to five photos, each with the time it was submitted, and a new store on the same folder reads it back equal ǀ The photos are copies. Deleting the camera's file does not lose a photo ǀ The report and each photo get a UUID when they are saved. Saving again with a new status keeps the ids ǀ Each member has their own folder. A load for one member never returns another member's report ǀ A save that stopped halfway leaves no report. The next load removes what it left, and every whole report still loads ǀ A removed report leaves no file behind | 🔴 Pending | [#414](https://github.com/ossewawiel/munserv/issues/414) |
| M22 | As a member, I can put my phone away after a report, so that the app sends it by itself when the signal comes back | A waiting report is sent as one issue, then photo by photo, with the ids it got when it was saved. It leaves the queue only after the server confirmed the issue and every photo ǀ After a stop at any point (a lost answer, a closed app), the next try goes on with the first part that is not confirmed ǀ After no signal, a timeout, `408`, `429` or a 5xx, the report stays waiting. The next tries come after 2, 5, 15, 30, 60 and 120 seconds, then every 300 seconds ǀ A returning connection, the app coming to the front and a new report each start a try at once and start the waits again from 2 seconds ǀ After a `401` the app renews the session once and tries again. When the server refuses the renewal, the queue waits for the member's next login and loses nothing ǀ After `400`, `403`, `404`, `409`, `413` or `422`, the report is refused with the server's code and message, and with the photo's id when it was a photo. It is not tried again by itself, and the next report still goes ǀ One try runs at a time, oldest report first. When a report is confirmed, the issue lists load again | 🔴 Pending | [#415](https://github.com/ossewawiel/munserv/issues/415) |
| M23 | As a member, I can open the list of my own issues without signal, so that I can still see what I reported | After the server sent the member's own issue list, the phone keeps it with the time of that moment ǀ With a copy, My Reports shows it at once and replaces it when the server answers. Without signal the copy stays, and no error page shows ǀ Without a copy and without signal, My Reports shows today's error page with Retry ǀ The provider gives the page the list and the time of the last sync. A failed load does not change that time ǀ Logging out deletes the copy. Another member on the same phone never sees it | 🔴 Pending | [#416](https://github.com/ossewawiel/munserv/issues/416) |
| M24 | As a member, I can see the photos of issues I looked at before without signal, so that my list does not fill with blank squares | A thumbnail that was shown once in an issue card or in the photo row shows again without signal, also after a restart of the app ǀ The full photo in the gallery behaves the same ǀ A photo that was never loaded shows what it shows today without signal, namely the issue type icon in a card and the broken picture icon in the photo row and the gallery ǀ No golden picture changes | 🔴 Pending | [#417](https://github.com/ossewawiel/munserv/issues/417) |
| M25 | As a member, I can report a problem without signal and see that the report is waiting, so that I know it is not lost | Submit saves the report on the phone and closes the form at once, with or without signal. The message says that the report is saved, and that the app sends it when there is signal ǀ My Reports shows every waiting report above the issues, with its type, the time it was made and how many photos are still to send ǀ When the server has confirmed a report, it leaves the waiting part and shows once in the list as an issue, without a pull to refresh ǀ My Reports shows the time of the last sync above the list, with and without signal ǀ When the report cannot be saved on the phone, the form stays open with everything in it, and says so ǀ Report on My Reports, on the issue list and on the map opens the report form | 🔴 Pending | [#418](https://github.com/ossewawiel/munserv/issues/418) |
| M26 | As a member, I can see why the server refused my report and correct it, so that my trip to the pothole was not for nothing | My Reports shows a refused report above the waiting ones, with the server's reason in words ǀ The member can open a refused report, change its type, location, photos and description, and send it again. It is then waiting, and goes with the member's sector of that moment ǀ When the server already made the issue and refused one photo, the page names that photo. The member can only replace or remove it, and the rest cannot be changed ǀ The member can delete a refused report after a question that asks to confirm ǀ Leaving the page without sending keeps the report refused and unchanged | 🔴 Pending | [#419](https://github.com/ossewawiel/munserv/issues/419) |

## Fast First Visit Stories (v1 milestone M3)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| M27 | As a member, I see the issues around the place that I look at on the map, so that I can check whether a problem is already reported | The map opens at the middle of the member's sector's issues, as today ǀ After a move or a zoom, the map shows the sector's issues inside the part that is on the screen, not only the 20 of the list page ǀ A type or a state that is chosen on the list also holds on the map ǀ The markers, the position of the map and the chosen issue stay while new issues load, and when loading fails ǀ Format, analysis, tests and the debug build pass | 🔴 Pending | [#479](https://github.com/ossewawiel/munserv/issues/479) |
| M28 | As a member on a slow or missing connection, I see the app in its own typeface from the first start, so that texts do not change under my eyes | The first start without signal shows every text in the typeface of `design/direction.md` ǀ The app asks no Google server for a font, and the package `google_fonts` is gone ǀ The font files together are 1 MB or less, and the licence of the typeface shows on the licence page ǀ Format, analysis, tests, goldens and the debug build pass | 🔴 Pending | [#480](https://github.com/ossewawiel/munserv/issues/480) |

**Note:** M1 changed from phone+OTP to email+password. Registration now happens on web (W8).

## Status Legend
- 🟢 Done
- 🟡 In Progress
- 🔴 Pending

## Stack
Flutter 3.x + Riverpod + Freezed + Material Design 3
