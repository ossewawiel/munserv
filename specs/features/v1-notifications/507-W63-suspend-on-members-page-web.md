---
issue: 507
story: W63
title: "Administrators suspend and reinstate a member on the members page"
platform: web
status: pending
depends_on: [499, 503, 504, 630]
touches: [web/src/features/members, web/src/locales, design/registry/web.md]
ui: true
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W63 · Administrators suspend and reinstate a member on the members page (Web)

Read `domain/README.md`, `domain/member.md` and `domain/ground-admin.md` first. This handoff is complete on its own.

It uses `useSuspendMember`, `useReinstateMember` and `toSuspensionProblem` of W60 (#504). The filter for suspended members and their badge are there already.

## Outcome
A sector administrator stops a member or lets them back in a few clicks.

## Acceptance criteria
- [ ] AC1 For an `active` member the page offers to suspend, and for a `suspended` one to reinstate. A waiting registration has neither.
- [ ] AC2 Suspending asks for a reason and says that the member gets it by email, can no longer log in, and, for a ground admin, loses that role. The button works only with a reason.
- [ ] AC3 Reinstating asks once more, and says that a former ground admin does not get the role back.
- [ ] AC4 After either, the row shows the new status. When the server refuses, the dialog says why in plain words and stays open with the reason; an email that could not be sent is one of them.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-notifications/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: the actions for an active member, a ground admin and a suspended member; the suspend dialog, empty, with a reason, for a ground admin, while it works, and with each refusal; the reinstate dialog. W54 (#460) adds two more actions to the same column, so one artboard should hold all of them.

## Contract
Through W60 (#504). The reason has 1 to 500 characters. A `409` means that somebody else was faster: say so, and load the list again.

## Steps
1. `web/src/features/members/components/SuspendMemberDialog.tsx` (new), on `ConfirmDialog`, with the reason in a text field and the count of characters. `ReinstateMemberDialog.tsx` (new) in the same way. Tests for both: empty, only spaces, 501 characters, a ground admin, while it works, each problem.
2. `web/src/features/members/components/MemberActionsCell.tsx`: the action by status, next to the ones that are there. Test: `MemberActionsCell.test.tsx`, one case for each status and for a ground admin.
3. `web/src/features/members/MembersPage.tsx`: the state of the two dialogs, the way it handles the approval dialog. Test: `MembersPage.test.tsx`: after a success the row has the new status; a refusal keeps the dialog and the reason.
4. `web/src/locales/{en,af,zu}/translation.json` under `members.suspend.*` and `members.reinstate.*`, stories for both dialogs and the cell, `design/registry/web.md`, and a journey in `scripts/console/smoke.yaml` that suspends and reinstates the same member. Take the baselines from CI.

## Do not
- Do not add a list of ready reasons. The reason is for this one person.
- Do not call it "block", "ban" or "deactivate". The domain says suspend and reinstate.
- Do not offer the actions to a super user on a support grant. The server refuses them.
- Do not show the reason in the list afterwards. The pod does not keep it.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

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
  title: The sector admin suspends Thandi and lets her back
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`python3 scripts/dev-seed.py`"
    - Log in as the sector admin, open Members and suspend Thandi Nkosi with the reason Checking the dialog.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:thandi.nkosi@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
    - Reinstate Thandi.
  expect: Her status changes to suspended and back to active, and the email has the reason.
  covers: [AC1, AC2, AC4]
- id: E2
  title: A ground admin's role is mentioned
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - Start to suspend the active ground admin, read the dialog and cancel.
    - Do it again and confirm, then start to reinstate the same person.
  expect: The first dialog says that the ground admin role ends, and the second that it does not come back.
  covers: [AC2, AC3]
- id: E3
  title: A refusal keeps your text
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:3000/members
  steps:
    - "`docker stop munserv-mail`"
    - Suspend John Doe with the reason Mail is down.
    - "`docker start munserv-mail`"
  expect: The dialog says that the email could not be sent, keeps the reason, and John stays active.
  covers: [AC4]
```
