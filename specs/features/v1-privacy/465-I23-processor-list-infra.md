---
issue: 465
story: I23
title: "One list names every processor"
platform: infra
status: completed
depends_on: []
touches: [specs/privacy, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - specs/privacy/processors.md
  - infrastructure/CLAUDE.md
  - domain/processor.md
tests_added: []
---

# I23 · One list names every processor (Infra)

Read `domain/README.md` and `domain/processor.md` first. This handoff is complete on its own.

This is a document, not code. The main session writes it; there is no infra implementer.

## Outcome
A lawyer can read one page and knows where data leaves a pod, and a developer knows where to add a row.

## Acceptance criteria
- [ ] AC1 `specs/privacy/processors.md` has one table with a row for the host, the mail provider, Google Play's tester lists, FCM, OpenStreetMap tiles, Nominatim, Google Fonts and Anthropic.
- [ ] AC2 It has a row for each further processor that the code or the plan uses: the photo store, the backup storage, location services on the phone and in the browser, Google's Android backup, Cloudflare, the alert and uptime service, and GitHub.
- [ ] AC3 Each row has a status and an s72 ground. Each ground is `open`.
- [ ] AC4 Every outside host that the portal and the app call stands in the table, word for word.
- [ ] AC5 Each point that needs a lawyer is marked `LAWYER`, and the page makes no claim about what the law allows.

## Contract
The columns, in this order and with these names, because the proof of exit M6-2 reads them:

| Processor | What it gets | When | Hosts the code calls | Status | s72 ground |
|---|---|---|---|---|---|

Status is `in use`, `planned` or `off`, as `domain/processor.md` says. "Hosts the code calls" holds bare host names in backticks, or `none`. Names, as the exit writes them: `Host`, `Mail provider`, `Google Play tester lists`, `FCM`, `OSM tiles`, `Nominatim`, `Google Fonts`, `Anthropic`.

## Steps
1. Check each fact below in the code before you write it. What was found on master `ec753e9`:
   - **Host**: everything. Not chosen (milestone M5); today the project owner's laptop. `planned`.
   - **Mail provider**: name, email address and temporary password of a new member or administrator. Production path not chosen; `EmailService`. `planned`.
   - **Google Play tester lists**: the email addresses of testers. Comes with the closed track (M5). `planned`.
   - **FCM**: a token of the phone, and the text of each push. Comes with M8. `planned`.
   - **OSM tiles**: the IP address, and which part of the map somebody looks at. `tile.openstreetmap.org`; the portal writes it as `{s}.tile.openstreetmap.org`. `in use`.
   - **Nominatim**: the place that a person picks as home while registering, and the IP address. `nominatim.openstreetmap.org`, `LocationPickerDialog.tsx`. `in use`.
   - **Google Fonts**: the phone's IP address. The package `google_fonts` loads the fonts when the app runs (`fonts.gstatic.com`, called by the package and not by a line of ours). The portal loads none. `in use`.
   - **Anthropic**: what the helper of M11 will send. `planned`; the row says that M11 must fill in which data.
   - **Photo store** and **Backup storage**: photos, and all of the database. The same company as the host, or another one. `planned`.
   - **Location services**: the app asks Android for the place through Google Play services (`geolocator`); the portal asks the browser (`navigator.geolocation`), which may ask its maker. `in use`.
   - **Android backup**: until M37 (#461) is merged, Google's backup can hold the files of the app. `in use`, then `off`.
   - **Cloudflare**: all traffic of the demo goes through its tunnel (M5). R2 for photos stands in the code until #409, and no setting turns it on. Two rows, `planned` and `off`.
   - **Alert and uptime service**: whatever stands in an error report. Not chosen (M5). `planned`.
   - **GitHub**: nothing, if the rule holds that no member's data goes into an issue, a log of CI or a screenshot. Write the rule in the row. `in use`.
2. Search again for hosts: `https://` and `http://` in `web/src` and `mobile/lib` without tests, stories and generated files, and the packages in `mobile/pubspec.yaml`, `web/package.json` and `backend/build.gradle.kts` that call a service by themselves. Add what you find. `www.openstreetmap.org` is only a link that a person may click; say so under the table.
3. `specs/privacy/processors.md` (new): one paragraph on what the page is for, the table, a list "For the lawyer" with each point marked `LAWYER`, and "Adding a processor": the row goes in the same PR as the code. Points for the lawyer: the ground for each row; whether a contract under s21 is needed for each; whether an IP address or a home location sent to OSM and Nominatim needs more than the notice; what M11 may send.
4. `infrastructure/CLAUDE.md`: one line that points to the page; keep the card within 80 lines.

## Do not
- Do not fill in a ground, a country or a contract that you do not know. `open` is the right word.
- Do not leave a row out because it is only planned.
- Do not put a real name, address or account number in the page.
- Do not change code to get rid of a processor. That is a decision for later; the list comes first.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/lint-handoffs.py --cards
grep -c "| open |" specs/privacy/processors.md
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
