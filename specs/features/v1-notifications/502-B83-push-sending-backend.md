---
issue: 502
story: B83
title: "The server sends messages for members by push"
platform: backend
status: pending
depends_on: [489, 500, 501]
touches: [backend/src/main/kotlin/com/munserv/push, backend/src/main/kotlin/com/munserv/messages/service, backend/build.gradle.kts, backend/src/main/resources/application.yml]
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

# B83 · The server sends messages for members by push (Backend)

Read `domain/README.md`, `domain/message.md` (Push) and `domain/device-registration.md` first. This handoff is complete on its own.

Every message goes through `MessageService.createMessage` or `createMessagesForRecipients`, so one place is enough. No test calls Google. The real key exists only on the laptop; I26 (#514) says where.

## Outcome
A message for a member leaves for their phone a moment after it is stored.

## Acceptance criteria
- [ ] AC1 Each stored message of the types `issue_state_changed`, `verify_new_issue`, `verify_fix`, `ground_admin_invitation`, `ground_admin_approved`, `ground_admin_declined` and `ground_admin_revocation` goes to every registered phone of its recipient.
- [ ] AC2 What is sent holds the issue's id and state for the first type, the issue's id alone for the two verify types, and neither for the others. It holds no title, text, type, name or member id.
- [ ] AC3 Nothing goes out for an administrator, for the other types, for a member who turned push off, or for one who is not `active`.
- [ ] AC4 Push goes out only after the message is stored, and beside the request. When Google is slow, refuses or cannot be reached, the request answers as before and the message stays.
- [ ] AC5 An installation that Firebase no longer knows is deleted. A `429` or a `5xx` is tried again, at most three times.
- [ ] AC6 Without a key file the server starts, says once in the log that push is off, and calls nobody. With a broken key file it does the same and logs an error.
- [ ] AC7 No log line holds an installation id, a key or an access token.

## Contract
Outgoing, per installation: `POST https://fcm.googleapis.com/v1/projects/<project_id of the key file>/messages:send`, `Authorization: Bearer <OAuth token, scope https://www.googleapis.com/auth/firebase.messaging>`:
```json
{"message": {"fid": "<installation id>", "data": {"issueId": "…", "state": "in_progress"}, "android": {"priority": "HIGH", "ttl": "86400s"}}}
```
All values in `data` are text. An empty `data` is `{}`. The field is `fid`; `token` is the old way. Answers that matter: `404` with `UNREGISTERED`; `429` and `5xx`, with `Retry-After`.

Settings: `munserv.push.service-account-file: ${FCM_SERVICE_ACCOUNT_FILE:}` and `munserv.push.endpoint: https://fcm.googleapis.com`.

## Steps
Write steps 1 and 2 first and see them fail.
1. `backend/src/test/kotlin/com/munserv/push/service/PushPayloadTest.kt` (new): a table over all `MessageType` entries, so that a new type without a decision fails; `issue_state_changed` without a state in its metadata sends the id alone.
2. `backend/src/test/kotlin/com/munserv/push/PushSendingTest.kt` (new, `@SpringBootTest`, not `@Transactional`): a small HTTP server of the JDK (`com.sun.net.httpserver`) plays Google. The test makes an RSA key and a key file in a temporary folder at run time, with `token_uri` on that server, and sets both settings through `@DynamicPropertySource`. Cases: AC1 to AC5 and AC7, two phones, a rolled back transaction (nothing is sent), a server that answers after 5 seconds (the request does not wait), `429` with `Retry-After: 1`. Compare the whole body of a request.
3. `backend/build.gradle.kts`: `com.google.auth:google-auth-library-oauth2-http:1.61.0`.
4. `.../push/service/PushPayload.kt` (new, pure): from a message to its data, or null for a type that is not pushed. The one `when` over `MessageType` has no `else`.
5. `.../messages/service/MessageService.kt`: publish `MessageStored(messageId, type, recipientId, recipientType, relatedEntityId, metadata)` after each save. `MessageServiceTest`: both functions publish.
6. `.../push/service/PushListener.kt` (new): `@Async`, `@TransactionalEventListener(phase = AFTER_COMMIT)`; put `@EnableAsync` on the application class when B78 has not. It reads the installations with `findInstallationsFor`, which must now look at `push_enabled` too, and sends one by one. It catches and logs everything, with the message's id.
7. `.../push/service/FcmClient.kt` (new): `RestClient` with timeouts of 5 seconds, `GoogleCredentials.fromStream(…).createScoped(…)`, and the sealed answers `Sent`, `Gone`, `TryLater(after)` and `Refused(status, errorCode)`. Wait at most 30 seconds between two tries. Only `Gone` deletes a registration. `INVALID_ARGUMENT` means that our request is wrong: log it as an error and delete nothing.
8. `.../push/service/PushConfig.kt` (new): no setting or no file gives a sender that does nothing, and one line `Push is off: no service account file`. A good file gives one line `Push is on`. `application.yml`: both settings; `application-test.yml`: an empty file name. Test: `PushConfigTest`: no name, a missing file, a file that is no key.

## Do not
- Do not add a title or a text to what is sent, and no `notification` part. The phone writes the text, in its own language.
- Do not use the Firebase Admin SDK. It brings gRPC and Netty for one HTTP call, and the library in step 3 is enough.
- Do not put a key, a project id or a sample key file in git. The test makes its own.
- Do not store whether a push arrived. The message is the record.
- Do not send from the callers of `MessageService`.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
