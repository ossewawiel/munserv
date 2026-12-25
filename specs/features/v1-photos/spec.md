# Photos that survive (v1-photos)

Plan step: S28. Milestone M2 of `specs/requirements/v1.md`. GitHub: [v1-photos](https://github.com/ossewawiel/munserv/milestone/5).

## Goal
A member reports where there is no signal, and nothing they captured is lost. Photos outlive the machine that runs the backend, and their links work on every device.

## Actors
- **Member**: reports without signal, sees what waits, and corrects what the server refused.
- **Administrator**: opens photos from any computer, and can still trust the photo check.
- **The person who runs a pod**: names a bucket and a public address in the settings.
- **The prover**: writes the tests that prove exits M2-2 to M2-5, after the code has merged. A person checks M2-1 on a real phone.

## What the code does today (read on master `398c1e4`, 2026-12-25)
| Finding | Where |
|---|---|
| Photos go to the backend's own disk. The setting `r2` logs a warning and does the same. | `StorageConfig.kt` |
| Every photo link starts with a fixed `http://localhost:<port>`, and the database stores the whole link. | `StorageConfig.kt`, `issue_photos` |
| Thumbnails are real files since PR #371. Issue #105 is still open. | `PhotoThumbnailer.kt` |
| A report sent twice makes two issues, and a photo sent twice makes two photos. | `IssueService.kt`, `IssuePhotoService.kt` |
| The app drops a photo that fails to upload, without a word to the member. | `issue_api.dart`, `reportIssue` |
| The app logs the member out when it starts without signal. | `auth_providers.dart`, `_checkExistingSession` |
| Nothing renews the access token, so the queue would stop when it expires. | `auth_providers.dart`, `refreshToken` |
| The Report buttons on My Reports, the issue list and the map open the page of an issue called "report". | `/issues/report` matches `/issues/:id` |

`application-local.yml` was not read: the project settings deny it. If it sets `storage.*`, B27 (#409) leaves those keys without effect.

## Decisions
| # | Question | Choice | Why |
|---|---|---|---|
| 1 | Photo store in development | VersityGW `v1.9.0` in place of MinIO | MinIO's images are gone from Docker Hub and Quay, and its repository is archived. VersityGW is Apache 2.0 and speaks the same S3 interface. The backend sees only S3 settings, so the choice can change. |
| 2 | Local disk store | Deleted | Two ways to store means that production runs the less tested one. |
| 3 | Who serves photos | The backend, under `/uploads`, from a private bucket | Links stay the same when the host changes, and the headers of B19 (#398) stay in force. |
| 4 | What the database keeps | File names. The link is built on each read from `PUBLIC_BASE_URL` | A pod that moves needs no data change. |
| 5 | Pod logo | `pods.logo_url` stays a full address | It may point at another site. After a move, the pod chief uploads the logo again. |
| 6 | Same photo sent twice | The app sends a `photoId`. The same id on the same issue answers `200` with the first photo | The app needs a success, or it would try for ever. |
| 7 | Same report sent twice | The app sends the `id` of the report. The same rule | A photo that arrives once on two issues is still a duplicate. |
| 8 | File name of a photo | Made by the server, never the `photoId` | `/uploads` is open to anyone with the link, so the phone must not choose the name. |
| 9 | When the queue sends | While the app is open: on a new report, on return of the connection and on return to the app. Waits of 2, 5, 15, 30, 60 and 120 seconds, then 300 | Android and iOS limit work in the background, and no exit asks for it. |
| 10 | What counts as refused | `400`, `403`, `404`, `409`, `413` and `422`. The rest is tried again. `401` renews the session first | A refusal needs the member; a bad line does not. |
| 11 | Queue and list on the phone | Plain files in one folder per member | A few reports and one list need no database package. |
| 12 | Logout | Keeps the queue and deletes the copy of the list | The queue holds work that exists nowhere else. The copy does not. |
| 13 | Time in the photo check | The app sends `submittedAt` with each photo, and the check of B20 (#399) counts from it | A report can wait longer than the 24 hours that the check allows. |
| 14 | What is copied for reading without signal | The member's own issue list, newest 20, and photos that were shown once | The exit names the member's own list only. |
| 15 | Maps without signal | Stay blank, as today. No story | `v1.md`, Offline. The report form still takes the GPS position. |

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| I15 The development stack runs a photo store | #407 | infra | M2-5 |
| B26 Photo links start with a configured public address | #408 | backend | M2-5 |
| B27 The backend keeps photos in an S3 bucket | #409 | backend | M2-5 |
| B28 A photo that is sent twice is stored once | #410 | backend | M2-2 |
| B29 A report that is sent twice makes one issue | #411 | backend | M2-2 |
| B30 The photo check counts from the moment the member sent the report | #412 | backend | scope only |
| M20 The app opens without signal | #413 | mobile | M2-3 |
| M21 The phone keeps a report and its photos until they are sent | #414 | mobile | M2-2 |
| M22 The queue sends itself when the signal comes back | #415 | mobile | M2-2 |
| M23 My Reports opens from a copy on the phone | #416 | mobile | M2-3 |
| M24 Photos that were shown once show again without signal | #417 | mobile | scope only |
| M25 A report without signal waits on the phone and shows in My Reports | #418 | mobile, screen | M2-3 |
| M26 A member sees why a report was refused and corrects it | #419 | mobile, screen | M2-4 |
| PROOF-M2-2, PROOF-M2-5 | #420, #423 | backend tests; M2-2 also in the app | M2-2, M2-5 |
| PROOF-M2-3, PROOF-M2-4 | #421, #422 | mobile tests | M2-3, M2-4 |

"Scope only" means that no exit names the story, so no proof waits for it. M2-1 (a report with three photos in airplane mode arrives later) needs M22 (#415) and M25 (#418), and a person with a phone.

## Contract
`openapi.json` changes through the backend stories only: `photoId` (B28 (#410)) and `submittedAt` (B30 (#412)) on `uploadPhoto`, and `id` (B29 (#411)) on `createIssue`. Both operations gain `200` and `409`. B26 (#408) and B27 (#409) change no shape.

## Domain
New: `domain/queued-report.md`, with `queued_report_status` (`waiting`, `refused`). `domain/issue.md` defines the last sync. The v1-security branch edits `domain/photo.md`, so the building stories here add their facts to it.

## Design
M25 (#418) and M26 (#419) change what a member sees. Both wait for the owner's pick of a look (`design/direction.md`) and an approved canvas. The other mobile stories change no pixel.

## Known limits
- The queue sends only while the app is open. A member who closes the app at once sends the report the next time they open it.
- Removing the app, or clearing its data, removes the queue.
- `submittedAt` is the phone's own clock. The photo check is a hint and not proof.
- `domain/` names `sewage_leak`, but the app still offers `road_damage`, which the server refuses with `400` (#61). Until that is fixed, such a report ends as refused.

## Out of scope
The production bucket and its backups (milestone M5), a login for photo addresses, sending in the background, issue details or the sector list without signal, and map tiles on the phone.
