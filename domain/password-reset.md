# Password reset

## Definition
A link sent by email that lets a member or an administrator who forgot their password choose a new one, once.

## Why it exists
A person who cannot log in cannot be reached in the app. The email address is the one thing the pod knows they can read.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None yet; story B78 adds `PasswordResetService` |
| Database | None yet; story B78 adds `password_reset_tokens` |
| TypeScript | None |
| Dart | None |

## How it goes
1. A person gives an email address, in the app or in the portal.
2. The answer is always the same, whether the address is known or not.
3. An `active` member, or an administrator, with that address gets an email with a link. When both exist, each account gets its own email.
4. The link opens a page of the portal, on any phone or computer, where the person types a new password.

## Invariants
- A link works for 60 minutes and once. Using one ends all other links of that account.
- The pod stores only a hash of the token in the link.
- An account gets at most three emails in an hour. The answer stays the same after that.
- A member who waits for approval, is suspended or is deleted gets no email. Neither does the super user.
- An administrator whose [onboarding](admin-role.md) is still `pending` moves on to `password_changed`. A member no longer has to change a temporary password.
- A reset does not end sessions that are already open.

## Relationships
- Belongs to a [member](member.md) or to an administrator ([admin role](admin-role.md)).

## Say / do not say
- Say **password reset**. A **temporary password** is something else: the pod makes it up for a new account.

## Decided by
`specs/features/v1-notifications/spec.md`.
