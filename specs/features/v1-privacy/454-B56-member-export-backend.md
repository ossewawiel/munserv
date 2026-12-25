---
issue: 454
story: B56
title: "The backend can put everything about a member in one file"
platform: backend
status: pending
depends_on: [449, 255, 399, 409, 412]
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/test/kotlin/com/munserv/privacy, domain]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B56 · The backend can put everything about a member in one file (Backend)

Read `domain/README.md`, `domain/personal-data.md` and `domain/photo.md` first. This handoff is complete on its own.

No route calls this yet; B57 (#455) adds them. B20 (#399) brings `taken_at` and `taken_location`, B27 (#409) `PhotoStorageService.read`, B30 (#412) `submitted_at`, #255 the actor of a state change.

## Outcome
One call builds a ZIP file with all data of one member, their photos included.

## Acceptance criteria
- [ ] AC1 The ZIP holds `data.json` and, under `photos/`, each photo of the member's issues and of the verifications they did, read from the photo store.
- [ ] AC2 `data.json` holds the profile, the consents, the issues with their state history, the photos with their facts, the verifications, the ground admin applications and the messages to the member, as the contract shows.
- [ ] AC3 It holds no name, email, phone or address of another member or an administrator in a field of its own, and no password or PIN hash.
- [ ] AC4 A photo that the store does not have is listed without a file. When the store cannot be reached, there is no ZIP and no temporary file.
- [ ] AC5 A pending or deleted member has no export.
- [ ] AC6 The test of B54 (#452) on references to `members` fails too when a reference has no rule for the export.

## Contract
No API change. `MemberExportService.export(memberId: MemberId): ExportResult`, sealed: `Ready(file: Path)`, `NotFound`, `NotExportable(status)`, `PhotoStoreUnavailable`. The caller deletes the file.

`data.json`, UTF-8, `camelCase`, times in UTC. A key without a value is `null`, so the member sees that the pod has nothing there:
```json
{"exportedAt": "…",
 "profile": {"id": "…", "firstName": "…", "surname": "…", "email": "…", "phone": "…", "address": "…",
   "registrationLocation": {"latitude": 0, "longitude": 0}, "sector": "Northcliff", "status": "active",
   "registeredAt": "…", "updatedAt": "…",
   "groundAdmin": {"status": "active", "since": "…", "responseRate": 0.9}},
 "consents": [{"noticeVersion": "…", "language": "en", "acceptedAt": "…"}],
 "issues": [{"id": "…", "type": "pothole", "state": "fixed", "description": "…", "address": "…",
   "location": {"latitude": 0, "longitude": 0}, "heat": 10, "reportCount": 1, "createdAt": "…", "updatedAt": "…",
   "stateHistory": [{"state": "confirmed", "changedAt": "…", "note": "…", "changedByMe": false}],
   "photos": [{"id": "…", "file": "photos/<photo id>.jpg", "takenAt": "…",
     "takenLocation": {"latitude": 0, "longitude": 0}, "submittedAt": "…", "uploadedAt": "…"}]}],
 "verifications": [{"issueId": "…", "type": "existence", "status": "completed", "outcome": "confirmed",
   "reason": null, "note": "…", "requestedAt": "…", "answeredAt": "…", "photo": {…}}],
 "groundAdminApplications": [{"type": "application", "status": "approved", "declineReason": null, "createdAt": "…", "processedAt": "…"}],
 "messages": [{"type": "…", "status": "read", "title": "…", "body": "…", "createdAt": "…", "readAt": "…"}]}
```

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/privacy/service/MemberExportServiceTest.kt` (new, with the real database and the photo store of `TestContainersConfig`). Make a member with a row in each table, a photo with facts and a `submittedAt`, a verification on another member's issue, and a note by an administrator. One test for each of AC1 to AC5.
   - For AC1, compare the bytes in the ZIP with those that `PhotoStorageService.read` gives.
   - For AC3, search the raw JSON for the other member's and the administrator's name, email, phone and address, and for both hashes.
   - For AC4, take one object out of the bucket, and use a MockK `PhotoStorageService` that answers `StorageError`.
2. `backend/src/main/kotlin/com/munserv/privacy/domain/MemberExport.kt` (new): immutable data classes for the JSON above. Wire values come from the enums that exist.
3. `.../privacy/service/MemberExportReader.kt` (new, `@Transactional(readOnly = true)`): collects the data through the repositories of the features. Add a query to a repository where one by member id is missing. Verifications are those with the member in `verified_by` or `assigned_to`; messages are those with the member as recipient.
4. `.../privacy/service/MemberExportService.kt` (new): reads the data first, then writes the ZIP with `ZipOutputStream` to `Files.createTempFile`, one photo at a time, so that no transaction stays open and memory holds one photo. On a failure it deletes the file.
5. `backend/src/test/kotlin/com/munserv/privacy/PersonalDataRulesTest.kt`: check the export rule of each entry.
6. `domain/personal-data.md` and `domain/language.yaml`: `MemberExportService`.

## Do not
- Do not put thumbnails in the ZIP. They hold nothing that the photo does not.
- Do not leave the photo facts out because the API hides them. The member has a right to them, and they are about the member.
- Do not give the id or name of the person who changed a state. `changedByMe` is enough.
- Do not log the content or the path of the file.
- Do not add a library for ZIP or PDF.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
