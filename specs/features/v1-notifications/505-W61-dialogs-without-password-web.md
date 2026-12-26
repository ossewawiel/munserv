---
issue: 505
story: W61
title: "The portal no longer shows a temporary password"
platform: web
status: pending
depends_on: [493, 626, 632, 633]
touches: [web/src/features/admin-management, web/src/features/pod-chief, web/src/features/bootstrap, web/src/locales, design/registry/web.md]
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

# W61 · The portal no longer shows a temporary password (Web)

Read `domain/README.md` and `domain/admin-role.md` first. This handoff is complete on its own.

Three places show their success only when the answer has a password: `CreateAdminDialog.tsx`, `CreatePodAdminDialog.tsx` and `CreatePodChiefPage.tsx`. B76 (#495) removes the field after this story is on master. B74 (#493) sends the email.

## Outcome
Creating an administrator ends with a sentence and not with a secret.

## Acceptance criteria
- [ ] AC1 After creating an administrator on Pod Administrators or on Admin Management, the dialog says that the account is made and to which address the email with the password went. It shows no password and no copy button.
- [ ] AC2 After creating the first pod chief, the page says the same.
- [ ] AC3 The portal shows this after every success, whether or not the answer still has the field `temporaryPassword`, and reads that field nowhere.
- [ ] AC4 When the email could not be sent, the dialog says that nobody was created and that the administrator can try again, and keeps what was typed.
- [ ] AC5 The texts exist in English, Afrikaans and isiZulu. Storybook shows the states, and lint, typecheck, tests, build and the visual gate pass.

## Visual (ui stories only)
Match artboard: to be produced by designer, in `design/canvases/v1-notifications/`. Draw it by `design/direction.md`. The build waits for an approved canvas. States needed: success with the address, on the two dialogs and on the page for the first pod chief; the email that could not be sent.

## Contract
`POST /pod/administrators`, `POST /admins` and `POST /bootstrap/pod-chief` answer `201` with `id`, `email`, `displayName` and `role`; `temporaryPassword` is there until B76 and gone afterwards. New refusal: `502` `{"error": {"code": "EMAIL_NOT_SENT", "message": "…"}}`.

## Steps
1. `web/src/features/admin-management/types.ts`, `pod-chief/types.ts` and `bootstrap/types.ts`: remove `temporaryPassword` from the types. The compiler then finds each place that reads it.
2. `web/src/features/admin-management/components/CreateAdminDialog.tsx` and `web/src/features/pod-chief/components/CreatePodAdminDialog.tsx`: the prop `temporaryPassword` becomes `createdEmail?: string`, and the success state shows the address. Remove the copy button and its state. `AdminManagementPage.tsx` and `PodAdministratorsPage.tsx` pass the email of the answer. Tests: `PodAdministratorsPage.test.tsx` and a new `CreateAdminDialog.test.tsx`: success with and without the old field in the answer, and no password in the document either way.
3. `web/src/features/bootstrap/CreatePodChiefPage.tsx` in the same way. Test: `CreatePodChiefPage.test.tsx`.
4. The `502`: show the message in the dialog, and keep the form open with what was typed. Read the code with a guard. Tests as in step 2.
5. `web/src/test/mocks/handlers.ts`: remove `temporaryPassword` from the answers.
6. `web/src/locales/{en,af,zu}/translation.json`: remove the keys on the temporary password that nobody uses any more, and add the new texts. Stories for the states, and `design/registry/web.md`. Take the baselines from CI.

## Do not
- Do not hide the password behind a button, and do not log it.
- Do not wait for B76 to remove the code. The portal must work with both answers.
- Do not add a button that sends the email again. A person without the email uses the password reset.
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
  title: A new administrator is made without a password on the screen
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as the pod chief and create a sector admin with the email fay.test@example.com.
    - Read the dialog.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:fay.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
  expect: The dialog names fay.test@example.com and shows no password, and the email has one.
  covers: [AC1, AC3]
- id: E2
  title: The dialog says when the email could not be sent
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - "`docker stop munserv-mail`"
    - Create a sector admin with the email gus.test@example.com.
    - "`docker start munserv-mail`"
    - Send the same dialog again.
  expect: The first try says that nobody was created and keeps your text, and the second one works.
  covers: [AC4]
- id: E3
  title: The first pod chief is made in the same way
  as: super_user
  services: [db]
  url: http://localhost:3000/bootstrap/create-pod-chief
  steps:
    - "`scripts/fresh-pod.sh up`"
    - Log in as the super user that the script prints, and create a pod chief.
  expect: The page names the address that got the email and shows no password.
  covers: [AC2]
```
