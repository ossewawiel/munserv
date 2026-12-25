---
issue: 494
story: B75
title: "The approval of a member no longer shows the password"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/admin/api, backend/src/main/kotlin/com/munserv/auth/service, scripts/dev-seed.py, specs/contracts/openapi.json]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC4]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# B75 · The approval of a member no longer shows the password (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own.

Today the `200` says `Member approved. Temporary password: Xy…`. The portal does not show that text. Two things read it: `scripts/dev-seed.py` in the run that approves, and `WebRegistrationScenarioTest`. B51 (#449) also edits `dev-seed.py`.

## Outcome
Only the mailbox of the new member holds the temporary password.

## Acceptance criteria
- [ ] AC1 The answer of `POST /admin/members/{id}/approve` holds no temporary password.
- [ ] AC2 The member still gets the email with the temporary password, and can log in with it.
- [ ] AC3 `python3 scripts/dev-seed.py` makes a new member and logs in as them, with the password from the email, in one run on an empty database.
- [ ] AC4 The scenario test takes the password from the email, as a member does.

## Contract
`approveMember`, `200`: the same three fields, with a fixed text.
```json
{"memberId": "…", "email": "…", "message": "Member approved. The temporary password was sent by email."}
```

## Steps
1. `backend/src/test/kotlin/com/munserv/auth/api/WebRegistrationApiContractTest.kt`: the approval test expects the text of the contract, and that the body does not hold the password that the caught email holds. See it fail.
2. `backend/src/main/kotlin/com/munserv/auth/service/RegistrationService.kt`: `RegistrationResult.Approved` loses `temporaryPassword`, so that no caller can pass it on. `admin/api/AdminController.kt`: the fixed text, and a description of `200` that says where the password goes. Test: `RegistrationServiceTest`.
3. `backend/src/test/kotlin/com/munserv/integration/scenarios/WebRegistrationScenarioTest.kt`: import `TestEmailConfig`, catch the `SimpleMailMessage` of the approval, and read the password from its text. The steps after it stay as they are.
4. `scripts/dev-seed.py`, `ensure_member`: read the password from Mailpit in both cases. After an approval in this run, take only an email that Mailpit received after the approval, and look every half second for at most 10 seconds. The laptop and the showcase share one Mailpit, so an older email for the same address may belong to the other database. Change the text at the top of the file, which says that the mail is only the second way.
5. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes `specs/contracts/openapi.json` and fails, the second passes.

## Do not
- Do not log the password to help the seed script. `domain/member.md` has the email as the only way.
- Do not change the email or the `502`. TD165 (#165) has just built that.
- Do not touch the administrator and pod chief answers. B76 (#495) does.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/dev-seed.py --help
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The answer to an approval holds no password
  as: sector_admin
  services: [db, backend, web]
  url: http://localhost:8080/swagger-ui/index.html#/Admin/approveMember
  steps:
    - Open http://localhost:3000/register and register Lerato Test with the email lerato.test@example.com.
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "select id from members where email = ''lerato.test@example.com''"`'
    - Open http://localhost:8080/swagger-ui/index.html#/Authentication/adminLogin and press Try it out.
    - 'Send {"email": "admin@ward42.example.com", "password": "admin123"}, copy the accessToken and paste it under Authorize.'
    - Open the address above and run it with the id.
    - '`curl -s "localhost:8026/api/v1/message/$(curl -s ''localhost:8026/api/v1/search?query=to:lerato.test@example.com'' | python3 -c ''import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])'')" | python3 -c ''import json,sys; print(json.load(sys.stdin)["Text"])''`'
  expect: The answer says that the password was sent by email, and only the email shows one.
  covers: [AC1, AC2]
- id: E2
  title: The seed script still makes its members
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Authentication/memberLogin
  steps:
    - '`docker exec $(docker ps -qf publish=5435) psql -U munserv munserv_dev -c "update members set email = id || email, email_hash = left(md5(random()::text) || email_hash, 64) where email = ''thandi.nkosi@example.com''"`'
    - "`python3 scripts/dev-seed.py`"
  expect: The script ends without an error and says that thandi.nkosi@example.com is registered, approved, and has a password.
  covers: [AC3]
```
