---
issue: 396
story: B17
title: "The log holds no one-time codes and no query values outside local"
platform: backend
status: completed
depends_on: [395]
touches: [backend/src/main/resources/application.yml, backend/src/main/kotlin/com/munserv/auth/service]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/resources/application.yml
  - backend/src/main/kotlin/com/munserv/auth/service/OtpService.kt
  - backend/src/test/kotlin/com/munserv/shared/config/LoggingProfileConfigTest.kt
  - backend/src/test/kotlin/com/munserv/auth/service/OtpServiceTest.kt
tests_added:
  - "LoggingProfileConfigTest: should log at INFO or higher when no profile is active"
  - "LoggingProfileConfigTest: should keep the debug levels and log codes when the local profile is active"
  - "OtpServiceTest: should not log the code when code logging is off"
  - "OtpServiceTest: should log the code when code logging is on"
---

# B17 · The log holds no one-time codes and no query values outside local (Backend)

Read `domain/README.md` and `domain/member.md` first. This handoff is complete on its own.

`depends_on` 395 is a file overlap in `application.yml`. Today the base settings log every query with its values, such as phone numbers and password hashes, and `OtpService` logs every one-time code on every backend.

## Outcome
Someone who can read a pod's log cannot log in as a member and reads no personal data from its queries.

## Acceptance criteria
- [ ] AC1 In the base settings every logger is at `INFO` or higher, and no logger writes the bind parameters of a query.
- [ ] AC2 The local profile keeps today's `DEBUG` and `TRACE` levels.
- [ ] AC3 A one-time code reaches the log only in the local profile. Elsewhere the log says that a code was made for the masked phone number, without the code.
- [ ] AC4 In the local profile the line stays `OTP for <masked phone>: <code>`, because the factory console reads it.

## Contract
None. No route or DTO changes.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/shared/config/LoggingProfileConfigTest.kt` (new). Load the documents of `application.yml` the way `CorsProfileConfigTest` does.
   - `` `should log at INFO or higher when no profile is active` ``: read every `logging.level.*` key of the base document, so that a level someone adds later is checked too. Also assert that `munserv.otp.log-codes` is absent or false there.
   - `` `should keep the debug levels and log codes when the local profile is active` ``: the four levels of step 3, and `munserv.otp.log-codes` true.
2. `backend/src/test/kotlin/com/munserv/auth/service/OtpServiceTest.kt`: add a Logback `ListAppender` on the `OtpService` logger.
   - `` `should not log the code when code logging is off` ``: no message holds the six digits or the whole phone number, and one message holds the masked number.
   - `` `should log the code when code logging is on` ``: the message is exactly `OTP for <masked phone>: <code>`.
3. `backend/src/main/resources/application.yml`: move the four levels of the `logging` block (`com.munserv`, `org.hibernate.SQL`, `org.hibernate.orm.jdbc.bind`, `DispatcherServlet`) to the `local` document. The base document gets `root: INFO` only. Add `munserv.otp.log-codes: true` to the `local` document.
4. `backend/src/main/kotlin/com/munserv/auth/service/OtpService.kt`: add a last constructor parameter `@Value("\${munserv.otp.log-codes:false}") private val logCodes: Boolean = false`. Log the code only when it is true, and otherwise `One-time code made for <masked phone>`. Correct the two comments that say codes always go to the console.

## Do not
- Do not open or edit `application-local.yml`. The project settings deny it.
- Do not decide by profile name in Kotlin. One setting that is off by default is easier to test.
- Do not change the local line. `scripts/console/services.py` finds the code in it with a pattern.
- Do not add SMS sending, and do not remove the one-time code routes.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
