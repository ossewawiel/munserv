---
issue: 630
story: W110
title: "The members page shows who waits first"
platform: web
status: pending
depends_on: [624]
touches: [web/src/features/members, web/src/locales]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC6]
design_canvas: "https://claude.ai/artifact/AMTdfv7X7dgrrHX6SSVDDi"
design_artboards: [WebMembers, WebMembersDark, WebMembersActionsLater, WebMembersActionsLaterDark, WebMembersNoneWaiting, WebMembersNoneWaitingDark, WebMembersApprove, WebMembersApproveDark, WebMembersReject, WebMembersRejectDark, WebMembersPhone, WebMembersPhoneDark, WebMembersPhoneActionsLater, WebMembersPhoneActionsLaterDark, WebMembersPhoneNoneWaiting, WebMembersPhoneNoneWaitingDark, WebMembersPhoneApprove, WebMembersPhoneApproveDark, WebMembersPhoneReject, WebMembersPhoneRejectDark, WebMembersTablet, WebMembersTabletDark]
design_approved: true
created_by: feature-planner
created_at: "2026-12-26"
files_changed: []
tests_added: []
---

# W110 · The members page shows who waits first (Web)

Read `web/CLAUDE.md`, `design/direction.md` and `design/registry/web.md` first. This handoff is complete on its own.

The page has more actions than any other list. After this story, W54 (#460) and W63 (#507) add export, erasure, suspending and reinstating to it, so leave room for a longer row of actions.

## Outcome
The members page follows the look, with room for the actions that come.

## Acceptance criteria
- [ ] AC1 Each row has the name in bold with the email as second line (when the server sends one, see Visual), the status as mark, whether the member is a ground admin, the number of reports, and the actions.
- [ ] AC2 The actions of a row keep their order, each has a name that a screen reader says, and the one that approves is easy to tell from the one that refuses without colour.
- [ ] AC3 On a narrow screen each member is a row of a list, and every action can be reached.
- [ ] AC4 The dialogs to approve, refuse, invite and manage ask one question each. A refusal and a removal say what is lost.
- [ ] AC5 Everything a person can do and read here today is still there, in the same words unless a criterion above says otherwise. Two things change: an empty tab shows only its own sentence, without "No Members" above it, and the head says who waits.
- [ ] AC6 The folder holds no colour, border, shadow or size of letters of its own, only pictures of this page change, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match the artboards below in `design/canvases/v1-look/`. Each has a light one and a dark one, with `Dark` at the end of its name. Their order is in `WebPagesCanvas.json`, on the page W110.

| Artboard | Shows |
|---|---|
| `WebMembers`, `WebMembersTablet`, `WebMembersPhone` | One member of each kind, with the actions of today, at 1440, 820 and 390 |
| `WebMembersActionsLater`, `WebMembersPhoneActionsLater` | The same with the actions of W54 and W63. Do not build these four here |
| `WebMembersNoneWaiting`, `WebMembersPhoneNoneWaiting` | "Pending Approval" when nobody waits |
| `WebMembersApprove`, `WebMembersPhoneApprove` | The question to approve |
| `WebMembersReject`, `WebMembersPhoneReject` | The question to refuse, and what is lost |

What the direction leaves open, and what the artboards settle:
- **Who waits:** one sentence under the title of the page, the `subtitle` of `Breadcrumbs`, at every width: "1 member waits for approval. 1 member asks to become a Ground Admin." It uses the two counts of the tabs, with a plural form. A part with a count of 0 is left out, and with two zeros there is no sentence. So nothing is hidden by the closed choice "Show".
- **Ground admin:** a second mark below the status, the icon `Badge` with "Ground Admin". In the table a mark may break over two lines.
- **Actions:** approve is `Check`, refuse is `Close`, in that order. The others keep their icons. W54 and W63 add theirs after the action of today: Suspend (`Pause`) or Reinstate (`PlayArrow`), Export (`Download`), Erase (`DeleteForever`). Four take 216. A member who waits gets none of these. The phone number stays on one line now, and may break when four actions come.
- **List form:** name is `title`, status with ground admin is `mark`, the other facts are `second`. Actions that do not fit beside the mark take a line of their own, at the right.
- **Empty:** the sentence of the open tab is the title, and nothing stands below it. For "All Members" the title is "No Members".
- **Dialogs:** "Approve this member's registration?" and "Reject this member's registration?". Then the member, and the note or the warning of today. The buttons are "Cancel" and "Approve" or "Reject".
- **Open:** the server sends no email for a member. The artboards leave it out. Keep the second line under the name, here and in the dialogs, and draw it only when there is an email.

The design reviewer looks first at `pages-routes--members`, and compares them with the artboards.

## Contract
None. This story changes how things look. It asks the server for nothing new.

## Steps
1. `web/src/features/members/MembersPage.tsx` holds the columns on the screen, and `components/MemberNameCell.tsx` the name: name and second line, the marks, the empty sentence as title, the `mobile` fields. Own sizes of letters go. Test: `MembersPage.test.tsx`. No page uses `components/MembersTable.tsx` and `components/MemberActionButtons.tsx`: delete both, with `MembersTable.test.tsx`.
2. `web/src/features/members/components/MemberActionsCell.tsx`: as the artboard, with `ActionIconButton` at 48. Test: `MemberActionsCell.test.tsx` stays green: same actions for the same member.
3. `web/src/features/members/components/MemberApprovalDialog.tsx`: the question as title. Test: `MemberApprovalDialog.test.tsx`.
4. `MembersPage.tsx` again: the sentence about who waits, with a test for 0, 1 and 2; tabs, search and filters come from the card. The dialogs of ground admins live in `web/src/features/ground-admins` and belong to W111 (#631).
5. `web/src/locales/{en,af,zu}/translation.json`, `members.*`: the sentence about who waits, the questions, and what a refusal means.
6. Take the new baselines from CI, as `web/CLAUDE.md` says. Only `pages-routes--members` and the stories of this folder may differ. When another picture differs, a shared part changed: take that out.

## Do not
- Do not build export, erasure or suspending. W54 (#460) and W63 (#507) do that.
- Do not add or take away an action, a column or a field.
- Do not change a file under `web/src/components` or `web/src/theme`. A shared part that does not fit is a finding for the summary: other pages are being built at the same time.
- Do not touch `specs/requirements/exits.yaml` or a test it names.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
pnpm test:visual
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Who waits
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Log in as the sector admin and open Members.
    - Press the button to approve on a member who waits.
    - Cancel.
  expect: The head says how many wait, each member shows name, status and actions, and the dialog asks one question.
  covers: [AC1, AC2, AC4, AC5]
- id: E2
  title: The members on a phone
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Make the window as narrow as a phone.
    - Find the actions of a ground admin.
  expect: Each member is a row of a list, and all actions can be reached.
  covers: [AC3]
```
