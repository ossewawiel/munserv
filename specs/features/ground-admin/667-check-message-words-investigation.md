# Investigation: a message about a check shows the raw type

Issue: #667 · Investigated 2026-12-26 on `20e929a` · Platform: backend · Fix handoff: `667-check-message-words-backend.md`

## Problem
A ground admin is asked to look at a leak. The message reads "Verify Issue: water_leak" and "A new water_leak has been reported and needs verification."

## Steps taken
1. Read `domain/issue-type.md`, `domain/message.md` and `language.yaml`.
2. Followed the text from `VerificationService` through `MessageFactory` to `GET /messages` and the app.
3. Ran a scratch test on Testcontainers: both kinds of check, for `water_leak` and `other`, before and after a trial of the fix. The scratch files are not in this branch.

## Root cause
Paths are under `backend/src/main/kotlin/com/munserv/`.
- `verification/service/VerificationService.kt:376` and `:384` pass `issue.type.toApiString()`, the wire value.
- `messages/service/MessageFactory.kt` takes `issueType: String` and puts it in title and text (`verifyNewIssue`, `verifyFix`). Any text fits, so nothing refuses the wrong one.
- `MessageFactoryTest` passes "Pothole", "Water Leak" and "Broken Streetlight", which no caller sends. So the tests pass.

The clients are not at fault. The app shows title and text as the server sends them.

## Evidence
| Check | Type | Today | With the fix |
|---|---|---|---|
| New issue | `water_leak` | `Verify Issue: water_leak` | `Verify Issue: water leak` |
| New issue | `other` | "A new other has been reported" | "A new issue has been reported" |
| Fix | `water_leak` | "A water_leak has been marked as fixed" | "The water leak has been marked as fixed" |
| Fix | `other` | "A other has been marked as fixed" | "The issue has been marked as fixed" |

With the enum as parameter, the three cases of `MessageFactoryTest` no longer compile. That is the point: the mistake cannot come back. No other test broke in the full suite because of this change.

## Where the words come from
- **Not from `domain/language.yaml`.** It lists the wire values only.
- **Now: `IssueType.displayName`**, which sits beside the wire value. It has the same words as the portal and the app. The messages use it in small letters, as the approved artboards of M65 (#648) and the texts of B71 (#490) do.
- **Later: S33.** Exit M7-3 asks for messages in the recipient's language. No handoff exists yet. The factory will then need the type and not a word, so that it can look the word up in the recipient's language. The fix gives it exactly that. The portal has Afrikaans and isiZulu words for the types already, in `web/src/locales/`. They wait for a reviewer, as all translations do.

## Affected components
Backend: `MessageFactory`, two arguments in `VerificationService`, tests. Web, mobile and the database: no change.

## Order
Nothing blocks it. It edits two lines of `VerificationService`, which #255, #256, #258, #270, #664 and the stories of v1-checks also change, so `touches` keeps them apart. B71 (#490) writes two more messages with a type, and now waits for this one so that there is one function for the word.

## Found beside it, not solved here
1. **The domain file has other words.** `domain/issue-type.md` says "Pothole or road damage", "Broken street light" and "Anything else". All three platforms say "Pothole", "Street Light" and "Other". No check compares them.
2. **The note of the administrator is lost.** `POST /issues/{id}/request-verification` takes a `message`. `sendVerificationMessages` gets it as `customMessage` and never uses it. Read in the code, not run. No issue yet.

## For the owner
Which words are right for a type: those of the domain file, or those on the screens? Default: those on the screens, and the domain file follows. This fix does not wait for the answer.

## Risk
Low. Messages that exist keep their old text.
