# Security and photo integrity (v1-security)

Plan step: S27. Milestone M1 of `specs/requirements/v1.md`. GitHub: [v1-security](https://github.com/ossewawiel/munserv/milestone/4).

## Goal
A pod is safe to hold a real person's data. Nobody guesses a way in, no log or download gives a person away, and an administrator can tell whether a photo fits its report.

## Actors
- **Member**: reports with a photo that gives nothing away.
- **Administrator**: sees whether a photo's time and place fit the report.
- **The person who runs a pod**: sets the secret, and gets a log that is safe to read.
- **The prover**: writes the tests that prove the three exits, after the code has merged.

## What the code does today (read on master `398c1e4`, 2026-12-25)
| Finding | Where |
|---|---|
| `JWT_SECRET` has no effect. The settings fill `jwt.secret`, and the code reads `munserv.jwt.secret`. Every backend signs with a default that is public in this repository. | `application.yml`, `JwtService.kt` |
| No auth route has a limit. W22 (#37) says "Rate limited" and is closed. | no code anywhere |
| The base settings log every query with its values, and every one-time code. | `application.yml`, `OtpService.kt` |
| An upload is decoded for its thumbnail, but the sent bytes are stored and served, EXIF included. The content type the client sends decides the extension. | `LocalPhotoStorageService.kt` |
| Spring Security sends `nosniff` by default, and nothing turns it off. `Content-Disposition` is missing, and no test holds either. | `SecurityConfig.kt`, `StorageConfig.kt` |
| All 77 operations need a login, except 11 that `SecurityConfig` opens by name. | `SecurityConfig.kt` |

`application-local.yml` was not read: the project settings deny it. #104, #143 and #169 are closed and stay out.

## Decisions
| Question | Choice | Why |
|---|---|---|
| WebP or JPEG | JPEG, quality 0.85, longest edge 2048 px | Java writes it without a native library, and every phone reads it. The app sends at most 1920 px. |
| Pod logo | PNG, not JPEG | A logo with a see-through background would get a white box in the header. |
| Orientation | Turn the photo before the EXIF goes | Without it, photos taken upright would lie on their side. |
| EXIF library | `com.drewnoakes:metadata-extractor` | Reads JPEG, PNG and WebP, and writes nothing. |
| Files already stored | Leave them | No pod holds real photos. |
| `Content-Disposition` | `attachment` | A download never opens as a page. The portal and the app show photos as pictures, which the header does not change. |
| Photo facts | `taken_at` and `taken_location` on `issue_photos` | One photo, one set of facts. |
| Photo check | Place within 250 m; time from 24 hours before the upload to 10 minutes after it | A phone's GPS can be tens of metres off, and the member may move the pin. The clock of a phone can run fast. |
| Compared with | The issue's location, and the moment of the upload | A ground admin's photo can come days after the report, so the report's own time would be wrong for it. |
| Worked out when | On each read, not stored | The limits can change without touching a row. |
| Who sees it | Administrators and support grants, on `GET /issues/{id}/photos`. Never the coordinates. | An old photo can show where a member lives. |
| A time without a zone | South African time, as a setting | EXIF often leaves the zone out. |
| Limits | 5 wrong tries per account and route in 15 minutes; 60 requests a minute per address and route | Phone networks put many members behind one address, so the address limit is wide and the account limit does the work. |
| Where the count lives | In the backend's memory | One backend per pod (ADR 008). A restart clears it. |
| Secret outside local | No default, at least 32 bytes | The start fails, and names the variable. |
| Codes in the log | A setting that is off, and on in the local profile | The factory console reads the line there. |
| Public routes | A list in the matrix test itself, with a reason per line | A reviewer sees each addition. A route that is open and not listed fails. |

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B16 The backend refuses to start without its own token secret | #395 | backend | M1-2 |
| B17 The log holds no one-time codes and no query values outside local | #396 | backend | scope only |
| B18 The auth routes answer 429 past a limit | #397 | backend | M1-2 |
| B19 The server writes every photo again and drops what the file hides | #398 | backend | M1-1 |
| B20 The photo check compares a photo's time and place with the report | #399 | backend | scope only |
| M10 The report page takes photos with the camera only | #400 | mobile | scope only |
| W34 The login page says when to try again after too many tries | #401 | web, screen | follows B18 |
| W35 The issue page shows an administrator the photo check | #402 | web, screen | scope only |
| PROOF-M1-1, PROOF-M1-2, PROOF-M1-3 | #403, #404, #405 | backend tests | M1-1, M1-2, M1-3 |

"Scope only" means that the plan asks for it and no exit names it, so no proof waits for it.

## Domain
`domain/photo.md` holds the new words: photo facts, and photo check with `matches`, `differs` and `unknown`. B20 adds the code names.

## Design
W34 and W35 have no canvas yet. Both follow `design/direction.md` and wait for an approved canvas. M10 only takes a choice away, so it needs none.

## Known limits
- **The offline queue (M2).** A photo that waits more than a day in the queue would read as `differs`. The M2 plan must send the time of the report, and compare with that.
- **What phones write.** Nobody has checked on a real phone which EXIF values survive the app's own resizing. When the place is lost there, the place result is always `unknown`. The Eyeball of B20 shows it.
- **Behind a proxy.** Every caller has the proxy's address until the pod sets `SERVER_FORWARD_HEADERS_STRATEGY=native`. Milestone M5 sets it with the host.
- **The local profile keeps a public secret.** The showcase stack runs on that profile. It holds invented data only.
- **Export and erasure (M6)** must include `taken_at` and `taken_location`.

## Out of scope
The gallery button on the verify page, a login for photo addresses, the AI photo check itself, and SMS.
