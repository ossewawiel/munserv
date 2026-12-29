# Investigation: the app shows times in UTC

Issue: #719 · Investigated 2026-12-28 on `b4b52b6` · Platform: mobile · Fix handoff: `719-times-in-phone-zone-mobile.md`

## Problem
A phone in South Africa shows every clock time two hours early. A report made between midnight and 02:00 shows the day before.

## Steps taken
1. Read every use of `DateTime` in `mobile/lib`, the generated `fromJson` code, and the tests and goldens that hold a date.
2. Read the time types of the backend, the time columns in the migrations, `openapi.json`, and every date in `web/src`.
3. Read the pending mobile handoffs that touch the same files.
4. Ran a trial in a throwaway container from the local image `munserv-flutter:3.47.2`: new tests on today's code, then the fix, then the whole suite. The trial files are not in this branch.

Not run: the app on a phone, the backend, the portal, and the Eyeball steps of the handoff.

## Root cause
The server sends an instant in UTC, and `DateTime.parse` keeps it as a UTC `DateTime`. Each widget then prints its own `day`, `month`, `hour` and `minute`, and no code in `mobile/lib` calls `toLocal()`.

## Every place that shows a time
Paths are under `mobile/lib/features/`.

| Place | Shows | Today |
|---|---|---|
| `issues/presentation/widgets/issue_timeline.dart:96` | Date and time of each state on the page of an issue | **Wrong** |
| `issues/presentation/pages/issue_detail_page.dart:369` | The same, for an issue without a history (`_FallbackTimeline`) | **Wrong** |
| `messages/presentation/pages/message_detail_page.dart:272`, `:274` | Date and time of an open message | **Wrong** |
| `issues/presentation/widgets/issue_card.dart:350` | Date from the seventh day on: Home, Issues, My Reports | **Wrong day** for 00:00 to 02:00 |
| `messages/presentation/widgets/message_list_tile.dart:106` | Date from the seventh day on | **Wrong day** for 00:00 to 02:00 |
| `ground_admin/presentation/widgets/ground_admin_status_card.dart:127` | "Member Since" | Wrong, but no page uses the card. M66 (#649) deletes it |
| `issues/presentation/widgets/issue_card.dart:335` | "Just now", "30m ago", "5h ago", "Yesterday", "3d ago" | Right |
| `messages/presentation/widgets/message_list_tile.dart:95` | "Just now", "30m ago", "5h ago", "3d ago" | Right |

- The ages are right because `difference` compares two instants. The zone plays no part.
- The app has no month filter, no heat or status report, and no list that groups by day. The heat report is in the portal.
- `expiresAt`, `readAt`, `actionedAt`, `requestedAt`, `respondedAt`, and the `createdAt` of a member and of a new report are parsed or kept, and never shown.

## How a time reaches the app
- **Models:** every Freezed model uses the generated `DateTime.parse(json[…] as String)`. There is no converter. `issue_api.dart:111` does the same by hand. The two `createdAt` of a member profile stay text.
- **Zone:** every time of the backend is an `Instant`. No `LocalDateTime`, `LocalDate` or `OffsetDateTime` stands in `backend/src/main`. The issue routes send `Instant.toString()`, which always ends in `Z`. Messages, verifications and ground admins send the `Instant` itself, and Jackson 3 writes ISO text with a `Z` by default. No setting in the backend changes that. The run for #663 recorded `2026-12-26T10:21:33.684414Z` from such a route.
- **So `toLocal()` works on every one of them.** No backend change is needed.
- **Contract:** `openapi.json` marks the times of messages, verifications, ground admins and sector settings as `date-time`. The times of issues, members, admins, photos and support grants are plain `string`, because their DTOs hold text. The values are right. The contract does not promise a zone there.

## Calendar dates
There are none today. No table has a `DATE` column, and `openapi.json` has no `format: date`. The planned ones are months: the monthly report (#492) and the area report (#555) count in the pod's time zone. The server writes those words or keys, and the app must show them as they come.

## The portal
It is right. Every date goes through `new Date(text)` and then `toLocaleString` or `toLocaleDateString`, which use the zone of the browser. The visual tests of the portal already run in `Africa/Johannesburg` (`web/playwright.visual.config.ts:28`).

## Fix approach
One file, `mobile/lib/shared/utils/formatters.dart`, with `formatDate`, `formatTime` and `formatDateTime`. It has the name and the function names of the portal's file. Five widgets use it, and every format stays.

Not chosen: `toLocal()` in the models. It needs a converter on every time field. A local `DateTime` also writes no zone in `toJson`, and M23 (#416) will store such JSON on the phone.

### The test
Dart takes the zone from the machine once, and a test cannot change it. In CI, which runs in UTC, `toLocal()` changes nothing, so a test with a plain UTC date passes with and without the fix. The handoff uses a small `ServerTime` that implements `DateTime` and answers `toLocal()` with a clock two hours ahead. It fails on today's code in every zone.

| Run | Today | With the fix |
|---|---|---|
| `ServerTime`, machine in UTC: the five wrong places | 5 fail | 5 pass |
| `ServerTime`, machine in UTC: "30m ago" | passes | passes |
| Real JSON value, machine in `Africa/Johannesburg` | fails | passes |
| Whole suite with the six trial tests, in UTC | not run | 473 pass, 1 skipped |
| The same in `Africa/Johannesburg` | not run | 473 pass, 1 skipped |

A second CI run with `TZ` set would also work. It changes `ci.yml`, which waits for the owner, and it adds nothing that `ServerTime` does not show.

### Goldens
None changes, and the trial shows it in both zones. Only `issue_card_list_*` shows a date, and `Fixtures.referenceDate` is a local `DateTime`, which `toLocal()` leaves alone. M54 (#637) and M55 (#638) add pictures of whole pages. Their dates have to be local too, so step 5 of the handoff says it in the file that both extend.

## Order
- **#719 waits for nothing and goes first.** It is small, and the others then get the right clock without knowing about it.
- M54 (#637) edits `issue_card.dart` and is the start of the look. It now names #719 in `depends_on`. M55 to M67 follow it, so they need no entry of their own.
- M24 (#417) edits `issue_card.dart`, and FIX664M edits `message_detail_page.dart` and its test. Both now name #719.
- #663 edits only the check page and `shared/models`. #668 edits only providers. M20 to M23 and M27 edit other files of the same folders, and `touches` keeps them apart. M25 (#418) follows the look, and M26 follows M25.
- M58 (#641) moves the history to `issue_way.dart`, and the artboards of M62 (#645) show "23 December 2026, 07:42". That format belongs in `formatters.dart`. M58 may edit `shared`; M62 and M65 may not.

## Found beside it, not solved here
1. **"Yesterday" can mean the day before yesterday.** An issue card counts 24 hours, not days: something from Monday 23:00 still says "Yesterday" on Wednesday at 22:00. It is the same in every zone. No issue yet.
2. **`AuthTokens.fromMemberLoginResponse` stores a time without a zone** (`auth/domain/auth_types.dart:27`). `BackendLoginResponse.toAuthTokens` writes UTC. Nothing reads the field today. No issue yet.

## Risk
Low. Five texts change their numbers, and no request, model or format changes.
