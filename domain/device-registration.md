# Device registration

## Definition
The record that one installation of the app may get push for one member.

## Why it exists
The pod has to know which phones to send to. A [message](message.md) is kept without it; a device registration only says where the push goes.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | None yet; story B82 adds `DeviceRegistration` |
| Database | None yet; story B82 adds `device_registrations` |
| TypeScript | None |
| Dart | None yet; story M46 adds `PushRegistrar` |

## Invariants
- It holds the installation id that Firebase gives the app, the member, and the time the app last sent it. It holds no phone number, name of the phone or place.
- One installation belongs to one member at a time. When another member logs in on the same phone, the registration moves to them.
- A member has at most ten; the oldest goes first.
- The app sends it at each start while a member is logged in, and takes it back at logout.
- It goes when Firebase says that the installation no longer exists, and at the member's [erasure](personal-data.md).
- An installation id says which phone to reach. It never stands in a log.

## Relationships
- Belongs to a [member](member.md).
- Firebase Cloud Messaging is a [processor](processor.md).

## Say / do not say
- Say **device registration** and **installation id**. Do not say "device token" or "push token": Firebase has replaced those, and a token is something that lets a person in.

## Decided by
`specs/features/v1-notifications/spec.md`.
