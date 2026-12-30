# Photo

## Definition
Evidence attached to an issue: a stored image with a thumbnail, captured through the app.

## Why it exists
A report without a photo is an opinion. Photos carry the location and time of the problem and give administrators something to act on.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.photos.domain.IssuePhoto`, `PhotoId`, `PhotoValidationService`, `PhotoFacts`, `PhotoCheck`, `PhotoCheckResult` |
| Database | `issue_photos` (`file_name`, `thumbnail_file_name`, `sort_order`, `taken_at`, `taken_location`, `submitted_at`) |
| API | `check` on a photo (`place`, `time`, `distanceMeters`, `minutesBeforeUpload`) |
| TypeScript | photo URLs on `Issue` |
| Dart | photo URLs on `Issue`; gallery and camera pages |

## Photo facts and the photo check
This section covers the time and place. [photo-check](photo-check.md) has the whole check.

The camera writes the time and place of a picture into the file, out of sight (EXIF). MunServ reads both once, on upload, and then drops everything the file hides.

- **Photo facts** are that time and place, kept beside the photo. Either can be missing: many phones leave out the place.
- **The photo check** first compares the photo facts with the report that the photo came with. That gives a place result and a time result:

| Result | Place | Time |
|---|---|---|
| `matches` | Taken within 250 m of the issue | Taken at most 24 hours before the member submitted it in the app, or up to 10 minutes after it (a clock that runs fast) |
| `differs` | Taken further away | Taken outside that time |
| `unknown` | The file held no place | The file held no time |

The app sends the moment of submitting with the photo, because a [queued report](queued-report.md) can wait days for signal. Without it, or when it is later than the server's clock, the time of the upload counts.

The photo check is a hint and never proof, because a sender can change what a file hides. It refuses no upload and changes no issue state.

## Invariants
- One to five photos per report. The main issue of a [merge](issue.md) shows its own photos first and then those of its merged reports, so it can show more.
- A photo is deleted when its [retention period](personal-data.md) ends (story B58). Erasure of the reporter keeps the photo and clears the photo facts.
- Uploaded through the app's camera flow; gallery uploads are not allowed for now.
- Maximum 5 MB per file; JPEG, PNG or WebP.
- At most 60,000,000 pixels for JPEG and PNG, and 4,000,000 for WebP, whose reader needs far more memory.
- The first bytes of the file say what it is. The name and type that the sender gives play no part.
- The server decodes each photo and writes it again as a JPEG, upright, longest edge at most 2048 px, under a name it makes itself. The sender's file is never stored, and no stored file holds EXIF.
- Each photo has a JPEG thumbnail, longest edge 320 px, written next to it on upload.
- The app gives each photo its id. The same id sent again is the same photo, stored once.
- The time and place results, with the distance and the minutes, are for administrators. A ground admin who verifies the issue sees only the result and the reasons of the [photo check](photo-check.md). No other member sees anything of it, not even the reporter. The API never gives the place a photo was taken.
- The database holds file names. A link is the pod's public address (`PUBLIC_BASE_URL`) plus `/uploads/` and the file name.
- Photos are kept in a private S3 bucket. The backend serves them under /uploads; the bucket itself is not public.

## Relationships
- Belongs to an [issue](issue.md). Has at most one [photo check](photo-check.md).

## Say / do not say
- Say **photo**. Do not say "image", "attachment" or "upload".
- Say **photo check**. Do not say "verification": that is a ground admin on site.

## Decided by
Domain model v0.3 §7; Tech stack selection §7. Photo facts, the photo check and the rewrite: `specs/features/v1-security/spec.md`.
