# Privacy notice

## Definition
The text that tells a person what a pod does with their personal data, in every language that MunServ ships.

## Why it exists
POPIA says that a person must know who holds their data, why, and what rights they have, before they give it. The app and the portal must show the same text, so there is one source: the backend.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `PrivacyNotice`, `NoticeVersion` and `NoticeLanguage`; served by `GET /api/v1/privacy-notice` |
| Database | None: the text is a set of files, one for each language |
| TypeScript | None yet; story W52 adds `PrivacyNotice` |
| Dart | None yet; story M38 adds `PrivacyNotice` |

## Values
Language: `en`, `af`, `zu`.

## Invariants
- The **notice version** is one short text for all languages together. A change that a member must accept again gets a new version. A corrected typing error does not.
- A pod can bring its own files, because each pod has its own responsible party.
- The text that ships with MunServ is a placeholder and says so. Only a lawyer's text replaces it.
- The notice promises no storage in South Africa. Nobody may add that sentence before the host is chosen and the lawyer has read it.
- Everybody can read the notice without logging in.

## Relationships
- A member accepts a version of it with a [consent](consent.md).
- Names the [processors](processor.md).

## Say / do not say
- Say **privacy notice**. Do not say "privacy policy", "terms" or "terms and conditions": the member agrees to no contract here.

## Decided by
`specs/requirements/v1.md`, M6; `specs/features/v1-privacy/spec.md`.
