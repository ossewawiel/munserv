---
issue: 675
story: B130
title: "An administrator reads each check, and whom they can ask next"
platform: backend
status: pending
depends_on: [672]
touches: [backend/src/main/kotlin/com/munserv/verification, specs/contracts/openapi.json, domain/verification.md, domain/language.yaml]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# B130 · An administrator reads each check, and whom they can ask next (Backend)

Read `domain/README.md`, `domain/verification.md` and `domain/admin-role.md` first. This handoff is complete on its own.

The page of an issue in the portal (W117, #676) needs three things that the server does not give: the name of the person who was asked, the sector's mode, and who can be asked. A `sector_admin` gets `403` from the sector settings, and an administrator of a ward or the pod has no sector of their own. So the answer about the issue brings them. Today that answer also gives every signed-in member the name and the note of the ground admin. B127 (#672) brings `candidatesFor(issue)`.

## Outcome
One answer tells the portal everything about the checks of an issue, and tells a neighbour no names.

## Acceptance criteria
- [ ] AC1 An administrator whose area holds the issue, and a support grant, get each verification with the names of the person asked and of the person who answered, the result, reason, note, photo id and times. Pending ones come first, then the newest answer or request first.
- [ ] AC2 For an issue in `reported` or `fixed` the same answer holds `nextRequest`: the type that fits the state, the sector's mode for that type, and the people who can be asked, by name. The list is empty when nobody can. In every other state `nextRequest` is absent.
- [ ] AC3 Every other caller gets type, result, status and times only, and no `nextRequest`. A ground admin also gets the rest of the entries they answered or are assigned to.
- [ ] AC4 An unknown issue answers `404`, and a call without a login still `401`.
- [ ] AC5 `openapi.json` holds the new fields and the `404`.

## Contract
`GET /api/v1/issues/{issueId}/verifications` (`listIssueVerifications`). A field without a value is absent, as everywhere:
```json
{"items": [{"id": "…", "issueId": "…", "verificationType": "existence", "status": "completed", "result": "confirmed",
            "assignedTo": "…", "assignedToName": "Sipho Dlamini", "verifiedBy": "…", "verifiedByName": "Sipho Dlamini",
            "note": "About 40 cm wide", "photoId": "…", "requestedAt": "…", "respondedAt": "…"}],
 "nextRequest": {"type": "existence", "mode": "admin_assigns", "people": [{"memberId": "…", "name": "Sipho Dlamini"}]}}
```
New: `assignedToName` (`string | null`), `nextRequest` (`NextRequestResponse | null`) and `NextRequestResponse.people` (`AskablePersonResponse[]`). `404`: `{"error": {"code": "NOT_FOUND", "message": "Issue not found"}}`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/verification/api/VerificationHistoryAccessTest.kt` (new; class annotations and clean-up of `VerificationRulesTest` from B127, not `@Transactional`). One issue with a pending, a completed and an expired verification, with rare names and a rare note.
   - The full form for a sector admin, a sector chief, a ward admin of its ward, a pod admin and a support grant.
   - The short form for the reporter, a neighbour, a ground admin who answered nothing, and an administrator of another sector: search the whole body for the names, the ids and the note.
   - A ground admin who answered: their own entry in full, the others short.
   - `nextRequest` in all seven states, with modes that differ between new issues and fixes; two ground admins of whom one is the reporter; none at all; while one is pending.
   - `404`, and `401` without a token.
2. `backend/src/main/kotlin/com/munserv/verification/service/VerificationViewer.kt` (new): `sealed interface VerificationViewer` with `Admin(actor: AdminActor)` and `Member(id: MemberId)`. `VerificationController.kt`: make it from the authentication, as `toPhotoActor` in `PhotoController.kt` does.
3. `backend/src/main/kotlin/com/munserv/verification/service/VerificationService.kt`, `getVerificationHistory(issueId, viewer): VerificationResult`: `NotFound` for an unknown issue; the full form when `sectorScopeService.mayActIn(actor, issue.sectorId)`; the order of AC1. Load all names with one query: add `findAllByIds(ids: Set<MemberId>)` to `MemberRepository` when it has no such function. A deleted member has no name; when B54 (#452) has made a rule for that, use it for both names. Test: `VerificationServiceTest`.
4. The same file: `nextRequestFor(issue)`, from the state, `sectorSettingsService.getSettings` and `candidatesFor`. `validateStateForVerification` and this function use one function from state to type, so that the page never offers what the server refuses. Annotate `getVerificationHistory` with `@Transactional`, because `getSettings` may write the default settings of a sector.
5. `backend/src/main/kotlin/com/munserv/verification/api/VerificationDto.kt`: the new classes with `@field:Schema`, and one `short()` form of `IssueVerificationResponse`. Say in the description of the operation who sees what. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
6. `domain/verification.md`: take the "(story B130)" mark off the rule about who reads what. `domain/language.yaml`, `verification`: add `VerificationViewer`.

## Do not
- Do not open the sector settings to a `sector_admin`, and do not send them along. The mode is all that the page needs.
- Do not send the reporter's name, a phone number, or a response rate. Nothing works out that rate today, and it reads 100 for everybody.
- Do not put a link to the photo in this answer. `GET /issues/{issueId}/photos` has it, by the same id.
- Do not refuse a member who asks. The app has a call for this route.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The administrator reads who can be asked
  as: sector_admin
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications
  probe:
    - {method: GET, path: "/api/v1/issues?sectorId=550e8400-e29b-41d4-a716-446655440001&state=reported&limit=1", expect_status: 200, save: {issue: items.0.id}}
    - {method: GET, path: "/api/v1/issues/{issue}/verifications", expect_status: 200, expect_body: ['"nextRequest"', '"type":"existence"', '"mode"', '"people"']}
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Read the last answer in the automatic evidence.
  expect: The answer names the kind of check, the way of asking, and the people who can be asked.
  covers: [AC1, AC2]
- id: E2
  title: A neighbour reads no names
  as: other_member
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Verifications/listIssueVerifications
  steps:
    - 'At http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin log in as Sipho with {"email": "sipho.dlamini@example.com", "password": "Ground456"}, and paste the token under Authorize.'
    - Copy both ids of the first entry at http://localhost:8080/swagger-ui/index.html#/Verifications/listMyPendingVerifications.
    - 'At http://localhost:8080/swagger-ui/index.html#/Verifications/submitVerification send {"verificationId": "<id>", "result": "confirmed", "note": "Seen at noon"} for that issue.'
    - 'Log in the same way with {"email": "thandi.nkosi@example.com", "password": "Member456"}, and open the address above for that issue.'
  expect: The entry says confirmed with its times, and shows neither Sipho's name nor the note.
  covers: [AC3]
```
