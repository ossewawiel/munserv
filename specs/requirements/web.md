# Web Requirements

## MVP Stories

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W1 | Login with email/password | Enter credentials → access dashboard | 🟢 Done | - |
| W2 | View dashboard | See summary stats: open issues, by type, by state | 🟢 Done | - |
| W3 | View issues list | See paginated list, filter by type/state, sort by heat | 🟢 Done | - |
| W4 | View issue details | See all info, photo(s), reporter (admin only), history | 🟢 Done | - |
| W5 | Change issue state | Select new state → add optional note → save | 🟢 Done | - |
| W6 | View heat report | See issues ranked by heat score | 🟢 Done | - |
| W7 | View members list | See sector members with status filter (all/pending/active/suspended) | 🟢 Done | - |
| W8 | Register as member | (Public) Fill form with name, email, phone, address, location → submit → pending status | 🟢 Done | [#4](https://github.com/ossewawiel/munserv/issues/4) |
| W9 | Approve/reject member | Review pending registration → approve (sends email) or reject (deletes) | 🟢 Done | [#5](https://github.com/ossewawiel/munserv/issues/5) |

## Pod Chief MVP Stories

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W10 | As a Pod Chief, I can see a role-specific navigation menu | Menu shows: Dashboard, Pod Administrators (conditional), Reports, Messages, Pod Settings ǀ Ward/Sector Dashboards submenu appears after setup | 🟢 Done | [#21](https://github.com/ossewawiel/munserv/issues/21) |
| W11 | As a Pod Chief, I can see setup task banners when pod is incomplete | Banners describe remaining setup tasks ǀ Each banner links to relevant settings ǀ Banners disappear when task completed | 🟢 Done | [#22](https://github.com/ossewawiel/munserv/issues/22) |
| W12 | As a Pod Chief, I can see dashboard widgets when pod setup is complete | Shows Pod Chief indicators ǀ Summary stats for entire pod ǀ Key metrics visible | 🟢 Done | [#23](https://github.com/ossewawiel/munserv/issues/23) |
| W13 | As a Pod Chief, I can view ward/sector-specific dashboards | Submenu lists configured wards/sectors ǀ Dashboard shows same widgets filtered by ward/sector ǀ Label adapts to "Ward" or "Sector" based on pod config | 🟢 Done | [#24](https://github.com/ossewawiel/munserv/issues/24) |
| W14 | As a Pod Chief, I can view a table list of pod administrators | Shows name, contact, ward/sector assignment ǀ Actions column present ǀ Add button available ǀ Table prepared for search/sort/filter (disabled for MVP) | 🟢 Done | [#25](https://github.com/ossewawiel/munserv/issues/25) |
| W15 | As a Pod Chief, I can add a new pod administrator | Form: email, name, surname, ward/sector selection ǀ Sends welcome email with temp password ǀ New admin appears in list as pending | 🟢 Done | [#26](https://github.com/ossewawiel/munserv/issues/26) |
| W16 | As a Pod Administrator, I can complete onboarding after first login | Change temp password ǀ Fill required profile info ǀ Receive welcome message with initial tasks ǀ Redirected to dashboard | 🟢 Done | [#27](https://github.com/ossewawiel/munserv/issues/27) |
| W17 | As a Pod Chief, I can view system messages | Messages list displayed ǀ Mark as read ǀ Shows unread count in menu | 🟢 Done | [#28](https://github.com/ossewawiel/munserv/issues/28) |
| W18 | As a Pod Chief, I can configure the pod name and logo | Set pod name ǀ Name appears in header as "Munserv Pod [name]" ǀ Upload logo ǀ Munserv icon shows in orange on background | 🟢 Done | [#29](https://github.com/ossewawiel/munserv/issues/29) |
| W18b | As a Pod Chief, I can upload a pod logo from Pod Settings | File picker in Pod Settings ǀ Upload saves the returned `logoUrl` to the pod settings ǀ Logo appears in the identity card and header without reload ǀ Invalid type or oversize file rejected inline ǀ Control disabled while uploading | 🔴 Pending | [#97](https://github.com/ossewawiel/munserv/issues/97) |
| W19 | As a Pod Chief, I can see placeholder for boundary configuration | Pod boundaries section visible but disabled ǀ Ward/sector boundaries section visible but disabled ǀ "Coming soon" indicator | 🟢 Done | [#30](https://github.com/ossewawiel/munserv/issues/30) |
| W20 | As a Pod Chief, I can see the Reports menu structure | Pod reports submenu entry ǀ Ward/sector submenu entries ǀ Clicking goes to placeholder page with tabbed structure | 🟢 Done | [#31](https://github.com/ossewawiel/munserv/issues/31) |
| W21 | As a developer, I can use a generic data table component | Supports column definitions ǀ Sort by columns (prepared) ǀ Search input (prepared) ǀ Filter slide-out panel (prepared) ǀ Actions column ǀ Add button slot | 🟢 Done | [#32](https://github.com/ossewawiel/munserv/issues/32) |
| W21b | As a Pod Chief, I can sort, search and filter the Pod Administrators table for real | Header click sorts server-side and shows the direction ǀ Search filters by email or name, debounced 300ms ǀ Filter panel offers role (multi) and ward, badges the active count and clears ǀ Sort, search and filters live in the URL and survive a reload ǀ Empty result says no match ǀ Lint, typecheck and tests pass | 🔴 Pending | [#149](https://github.com/ossewawiel/munserv/issues/149) |

## Pod Chief Bootstrap Stories

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W22 | As a super user, I can log in to a fresh pod | Login form accepts super user credentials ǀ Validates against env config ǀ Returns JWT with `role: super_user` ǀ Rate limited | 🟢 Done | [#37](https://github.com/ossewawiel/munserv/issues/37) |
| W23 | As a super user, I can create a Pod Chief | Form: email, display name ǀ Triggers welcome email with temp password ǀ Shows temp password in success dialog ǀ Pod Chief created with PENDING status | 🟢 Done | [#38](https://github.com/ossewawiel/munserv/issues/38) |
| W24 | As a super user, I cannot log in after Pod Chief is onboarded | Login denied with clear error ǀ Error message explains pod already bootstrapped ǀ Shows option to request temporary access | 🟢 Done | [#39](https://github.com/ossewawiel/munserv/issues/39) |
| W25 | As a Pod Chief, I receive email with temp password | Welcome email sent ǀ Contains login instructions ǀ Contains temp password ǀ Contains download/access link | 🟢 Done | [#40](https://github.com/ossewawiel/munserv/issues/40) |
| W26 | As a Pod Chief, I must change password on first login | Redirect to change password page ǀ Cannot skip or access dashboard ǀ Password validated against requirements ǀ Status changes to PASSWORD_CHANGED | 🟢 Done | [#41](https://github.com/ossewawiel/munserv/issues/41) |
| W27 | As a Pod Chief, I can complete optional profile info | Display name editable ǀ Known-as, contact, address fields optional ǀ Can skip to dashboard ǀ Status changes to ACTIVE when complete | 🟢 Done | [#42](https://github.com/ossewawiel/munserv/issues/42) |
| W28 | As a Pod Chief, I can grant super user temporary access | Located in Pod Settings > Support Access section ǀ Grant button opens dialog ǀ Select role (from manageable roles) ǀ Set purpose/reason ǀ Access auto-revokes after logout OR 1 hour inactivity ǀ Audit logged | 🟢 Done | [#43](https://github.com/ossewawiel/munserv/issues/43) |
| W29 | As a super user, I can use temporary access for debugging | Login with temp grant ǀ Role-limited access ǀ Session shows expiry timer ǀ Auto-logout on expiry ǀ All actions audit logged | 🟢 Done | [#44](https://github.com/ossewawiel/munserv/issues/44) |
| W30 | As a Pod Chief, I can view/revoke active super user sessions | Located in Pod Settings > Support Access section ǀ See active sessions with role, granted time, last activity ǀ Manual revoke button ǀ Session history log | 🟢 Done | [#45](https://github.com/ossewawiel/munserv/issues/45) |

## Quick Login Stories (demo and dev builds only)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W31 | As a tester on a demo or dev build of the portal, I can pick an administrator account from a dropdown on the login page, so that I am logged in as that role without typing | `VITE_DEMO_ACCOUNTS` set at build time shows a Quick login dropdown above the form ǀ Options grouped under Pod chief, Pod admin, Ward chief, Ward admin, Sector chief, Sector admin, each "<Role> · <name>" or "<Role>" ǀ Picking fills email and password and submits, same redirect as a typed login ǀ A failed quick login shows the normal error ǀ Unset, empty or invalid: no dropdown and no account data in the bundle ǀ i18n in en, af, zu; Storybook stories; lint, typecheck, tests, visual gate pass ǀ Matches the approved canvas | 🟢 Done | [#208](https://github.com/ossewawiel/munserv/issues/208) |
| W32 | As a reviewer, I can trust the quick login visual baselines and the W31 Eyeball block, so that the visual gate and the manual check judge what the canvas specifies | PR reports whether Source Sans 3 is loaded as a web font and whether loading it before the Open click changes CI's render ǀ Every QuickLoginSelect and WithQuickLogin baseline is CI's own render ǀ Open play holds only code that affects the render ǀ PR reports maxDiffPixelRatio, threshold, defaults and why c3707d0 passed; config unchanged ǀ W31 Eyeball adds af/zu, Storybook and /login-vs-canvas checks, font included ǀ Gates pass; design reviewer approves the baselines | 🟢 Done | [#222](https://github.com/ossewawiel/munserv/issues/222) |
| W33 | As the project, `pnpm build` fails when `VITE_DEMO_ACCOUNTS` is set but invalid, so that a malformed quick-login input never ships inside a bundle | Build fails, naming the variable and reason, when the value is not a JSON array of `{group,name,email,password}` strings ǀ Build fails on a group outside `demo_account_group` ǀ Unset or blank builds; empty and valid arrays build ǀ Message never holds the value, an email or a password ǀ Vitest covers the check and its group list against `language.yaml` ǀ lint, typecheck, tests, build pass | 🟢 Done | [#223](https://github.com/ossewawiel/munserv/issues/223) |

## Security and Photo Integrity Stories (v1 milestone M1)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W34 | As an administrator, I can read on the login page that I must wait after too many wrong tries, so that I do not think my password is wrong | When the server answers `429`, the login page says that there were too many tries and in how many minutes to try again ǀ When the `429` carries no time, the message says to try again later. Every other refusal keeps today's message ǀ The message exists in English, Afrikaans and isiZulu ǀ Storybook shows the state, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#401](https://github.com/ossewawiel/munserv/issues/401) |
| W35 | As an administrator, I can see on the issue page whether each photo's time and place fit the report, so that I can judge a report before I confirm it | The issue page shows, for each photo, the place result and the time result of the photo check ǀ A result that differs says by how much: the distance, or how long before the upload the photo was taken ǀ An unknown result reads as missing information, not as a warning ǀ When the photo check does not load, the photos still show ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#402](https://github.com/ossewawiel/munserv/issues/402) |

## Privacy Pack (POPIA) Stories (v1 milestone M6)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W52 | As a developer of the portal, I have typed hooks for the notice, the export and the erasure, so that the screens hold no request code | A hook reads the notice in a given language, and gives it again without a request when the language was read before. ǀ The registration can carry `noticeVersion` and `noticeLanguage`. The refusal `notice_outdated` becomes a typed problem, and the notice is then read again. ǀ A hook downloads a member's export as a file with the server's file name, and another erases a member with the typed name. After an erasure the member lists and the count load again. ǀ Each error code of the contract becomes a typed problem, also when the answer to a download is an error. An unknown error becomes one general problem. ǀ The mock server answers all routes, and lint, typecheck, tests and build pass. | 🔴 Pending | [#457](https://github.com/ossewawiel/munserv/issues/457) |
| W53 | As a person who wants to register, I can read the privacy notice and accept it in the form, so that I know what I agree to | `/privacy` shows the notice without a login, in the language of the portal, and the reader can switch between English, Afrikaans and isiZulu there. ǀ The login page and the registration form link to the notice. Opening it from the form keeps what the person typed. ǀ The form cannot be sent before the person accepts the notice, and says so at the field. The box is empty at the start. ǀ The request carries the version and the language of the text that was on the screen. ǀ When the server says that the notice changed, the form loads the new one, empties the box, says why, and keeps the other fields. When the notice cannot be loaded, the form cannot be sent and offers to try again. ǀ The texts around the notice exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass. | 🔴 Pending | [#458](https://github.com/ossewawiel/munserv/issues/458) |
| W54 | As an administrator, I can give a member their data or erase it when they ask me, so that a member without the app has the same rights | For an `active` or `suspended` member, a ground admin included, the page offers export and erase. For a waiting registration it offers neither. ǀ Export downloads the ZIP file. While it runs, the action shows it and cannot be started twice. ǀ Erase opens a dialog that says what goes and what stays, and that it cannot be undone. The button works only when the typed name is the member's name. ǀ After an erasure the member is gone from the list, and a message says that it is done without repeating the name. ǀ When the server refuses, the page says why in plain words, and the dialog stays open. ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass. | 🔴 Pending | [#460](https://github.com/ossewawiel/munserv/issues/460) |

## Status Legend
- 🟢 Done
- 🟡 In Progress
- 🔴 Pending

## Stack
React 19 + TypeScript 5.9 + Vite 7 + MUI v7 + React Query
