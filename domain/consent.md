# Consent

## Definition
The record that a member accepted one version of the privacy notice, in one language, at one time.

## Why it exists
A tick in a box proves nothing afterwards. The record says which text the member saw, so the pod can show it when the member or the regulator asks.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `Consent`, `ConsentId`, `AcceptedNotice`, `ConsentService`, `ConsentRepository` |
| Database | `consents` |
| API | `noticeVersion` and `noticeLanguage` on `POST /api/v1/auth/register/web`; `noticeToAccept` on `GET /api/v1/members/me`; `POST /api/v1/members/me/consents` |
| TypeScript | None |
| Dart | None |

## Invariants
- The registration form records the consent together with the member. Neither is stored without the other.
- A member has at most one consent for each notice version. Old ones stay: they are the history.
- The server refuses a consent for a version that is not the current one, because the person read an old text.
- A new notice version makes no consent invalid and closes no account. The app shows the new notice each time it opens, until the member accepts it. Reporting goes on meanwhile.
- A member who registered before consents existed has none. Nobody writes one for them. The app asks them as if the notice were new.
- Only the member gives a consent. An administrator and a support grant cannot.
- [Erasure](personal-data.md) deletes the consents.

## Relationships
- Belongs to a [member](member.md) and names a version of the [privacy notice](privacy-notice.md).

## Say / do not say
- Say **consent** for the record and **accept** for the act. Do not say "agreement" or "opt-in". Choosing push messages is a different thing (milestone M8).

## Decided by
`specs/features/v1-privacy/spec.md`. A lawyer still has to say which use of data rests on consent and which on another ground.
