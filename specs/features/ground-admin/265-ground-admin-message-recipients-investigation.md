# Investigation: application and step-down messages go to members, not admins

Issue: #265 · Investigated 2026-12-25 on `e50224f` · Platform: backend · Fix handoff: `265-ground-admin-message-recipients-backend.md`

## Problem
A member applies to become a ground admin. Every active member of the sector with a password gets the message, and the applicant gets one too. No admin gets it. The neighbours read the applicant's name, and the application waits for someone who was never told. A step-down request takes the same path.

## Steps taken
1. Read `domain/ground-admin.md`, `domain/message.md`, `domain/admin-role.md`, the message table and M8 in `specs/requirements/v1.md`, and the #253 record.
2. Followed `POST /members/me/ground-admin/apply` and `…/stepdown` through `GroundAdminController`, `GroundAdminService`, `JpaMemberRepository` and `MessageService`, and the read path through `MessageController`.
3. Took the schema from the migrations (V006, V020, V025, V030) and the entities. The `postgres` MCP was not available.
4. Ran a scratch copy of the backend on Testcontainers, first unchanged and then with the fix.

## Root cause
`JpaMemberRepository.kt:58-67` names its query `findAdminsBySectorId`, but the SQL reads `members` where `status = 'active'` and `password_hash IS NOT NULL`. `GroundAdminService.kt:196` and `:535` send to that list and write `recipientType = "member"` at `:204` and `:543`.

`password_hash IS NOT NULL` describes any member who logs in by email, not an admin. Admins live in the `admins` table and are not in the list at all.

Both halves are wrong, and each hides the other. `MessageController.kt:59-63` reads an inbox by token id and by `admin` or `member`. An admin id with type `member` would reach nobody.

### The same fault in `ground_admin_invitation_declined`
`GroundAdminService.kt:167-168` addresses the inviting admin by admin id with `recipientType = "member"`. The row lands in no inbox. `acceptInvitation` at `:122` writes `admin` and works. Row m12 of `v1.md` sends this type to the inviting admin, and M8 treats #265 as the proof that every kept type reaches the right recipient. The handoff includes this one-word fix.

### Why no test caught it
`GroundAdminServiceTest` mocks `findAdminsBySectorId` to return a `Member` called `admin`, then checks only that some message was created. No test reads the recipient.

## Evidence
| Case in sector `…0001` | Before | With the fix |
|---|---|---|
| Application | `member` rows for `…0010`, a neighbour and the applicant | `admin` rows for `…0020`, `…0021` and a third live admin |
| Step-down request | The same three members | The same three admins |
| Deleted admin, admin of sector `…0002` | No row | No row |
| `GET /messages` as `…0020` | Empty | Holds the message |
| `GET /messages` as the neighbour | Holds the message | Empty |
| Declined invitation | `member:…0020` | `admin:…0020` |

## Affected components
- Backend: `groundadmin/service/GroundAdminService.kt`, `auth/repository/MemberRepository.kt`, `auth/repository/JpaMemberRepository.kt`, `GroundAdminServiceTest`.
- Web, mobile, database: no change. The portal inbox already reads these types. V020 already allows `admin`.

## Fix approach
Use `AdminRepository.findBySectorId`, which exists and skips deleted rows. Write `recipientType = "admin"`. Delete `findAdminsBySectorId`, because it has no other caller and its name caused the fault. No email is involved: `GroundAdminService` has no `EmailService`.

## Reading taken, to confirm
`findBySectorId` returns `sector_admin` and `sector_chief`. Both get the message. `admin-role.md` gives the chief final authority in the sector, and the approve endpoint admits both. Ward and pod roles get nothing.

## Open
1. **Approving an application from the inbox does nothing.** `MessageService.kt:182` handles only invitations. On the scratch copy, `approve` answered `200`, the message became `actioned`, and the application stayed `pending`. The member then cannot apply again (`GroundAdminService.kt:67-70`). `ApproveDialog` has no caller, so the portal has no other way. This fix is what first puts that button in front of an admin. It has no open issue. The domain already says what must happen (`message.md`, first invariant), so it needs an issue and not a decision. See #267 for the place to add it.
2. **A sector with no live admin.** Nobody gets the message, and the member still sees success. Who should get it, the ward or the pod, is a product decision.
3. **Old rows.** Messages already sent stay in members' inboxes, with the applicant's name. The handoff has no clean-up migration, because only invented data exists. Decide this before a pod holds real people.

## Risk
Low. The only behaviour change is who receives three message types. #267 edits the same service and must follow this fix.
