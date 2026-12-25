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

## Wards, Sectors and Boundaries Stories (v1 milestone M4)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| W45 | As a web developer, I have typed hooks for the boundary routes, so that the screens hold no request code | Hooks read the boundaries and save the pod boundary, a ward and a sector, with types that match the contract ǀ After a save, the lists of wards, sectors, boundaries and the setup status are read again ǀ Each error code of the contract becomes a typed error with the names it carries. An unknown error becomes one general error ǀ The mock server answers all routes, and lint, typecheck, tests and build pass | 🔴 Pending | [#434](https://github.com/ossewawiel/munserv/issues/434) |
| W46 | As a web developer, I have tested functions for drawing a boundary, so that the map component only draws and passes on clicks | Functions add a corner, move one, insert one between two others, remove one and undo the last change. None of them changes its input ǀ A corner that lands within 12 pixels of a neighbour's corner takes exactly that corner's place ǀ The same checks as on the server say whether a drawing can be saved: at least 3 corners, at most 500, no crossing lines, at least 1 hectare ǀ Lint, typecheck, tests and build pass | 🔴 Pending | [#435](https://github.com/ossewawiel/munserv/issues/435) |
| W47 | As a pod admin, I can draw and change an outline on the map, so that I need no file and no other program | A click on the map adds a corner, a corner can be dragged, and a handle between two corners adds one ǀ The last change can be undone, a chosen corner removed, and the drawing cleared ǀ The outlines of the pod, wards and other sectors show under the drawing, and a new corner snaps to theirs ǀ The map says why a drawing cannot be saved yet ǀ Every action can be done with the keyboard, and the corners can be typed as coordinates ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#436](https://github.com/ossewawiel/munserv/issues/436) |
| W48 | As a pod admin, I can create, rename and draw wards and sectors on one page, so that members can register in the right place | Pod admins and pod chiefs reach the page `Wards and sectors` from the menu and from the setup banner. Other roles do not see it ǀ The page shows every active ward and sector, in a list and on the map, and marks a sector without a boundary ǀ A pod admin creates a sector with a name, a boundary and an optional ward, and it shows in the list and on the map ǀ A pod admin creates a ward with or without a boundary, and renames or redraws a ward or a sector ǀ When the server refuses, the page says why, names the ward or sector in the way, and keeps the drawing ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#437](https://github.com/ossewawiel/munserv/issues/437) |
| W49 | As a pod chief, I can draw the outline of my pod in Pod Settings, so that the first setup step on the map can be finished | Pod Settings shows the pod's outline on the map in place of the `Coming soon` cards, or says that none is drawn ǀ The pod chief draws or changes the outline and saves it, and the setup banner drops that step ǀ When the server refuses, the page says why, names the wards or sectors that fall outside, and keeps the drawing ǀ The page no longer says that reports from outside the outline are refused. It links to `Wards and sectors` ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#438](https://github.com/ossewawiel/munserv/issues/438) |
| W50 | As a pod admin, I can archive a ward or a sector and bring it back, so that old places leave the lists without losing their history | Before archiving, a dialog says what stops and what goes on in the sector, and asks to confirm ǀ An archived ward or sector leaves the list, the map and the menu, and shows under a filter for archived ones ǀ A ward with active sectors cannot be archived, and the page says which rule holds ǀ An archived ward or sector can be brought back. When its place is taken, the page names what is in the way ǀ The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass | 🔴 Pending | [#439](https://github.com/ossewawiel/munserv/issues/439) |

## Status Legend
- 🟢 Done
- 🟡 In Progress
- 🔴 Pending

## Stack
React 19 + TypeScript 5.9 + Vite 7 + MUI v7 + React Query
