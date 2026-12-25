# Member

## Definition
A community resident, registered on the web portal and approved by a sector administrator, who reports and views issues through the mobile app.

## Why it exists
High-trust communities. A member is vouched for by an administrator before they can report, which keeps spam and bad actors out without needing SMS verification.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.auth.domain.Member`, `MemberStatus` (sealed), `MemberId` |
| Database | `members`, enum `member_status` |
| TypeScript | `Member`, `MemberStatus`, `MemberProfile`, `MemberListItem` |
| Dart | `Member`, `MemberStatus` |

## States and transitions
`member_status`: `pending_approval` → `active` ↔ `suspended`; `active` or `suspended` → `deleted` (terminal).

| From | To | Who |
|---|---|---|
| pending_approval | active | Sector admin approves (welcome email with temporary password) |
| pending_approval | (gone) | Sector admin rejects. The row is deleted, so there is no status to show. The person gets an email (story B77) |
| active | suspended | An administrator of their area, for policy violation, with a reason. The member gets an email with the reason (story B80) |
| suspended | active | An administrator of their area reinstates. The member gets an email (story B80) |
| active or suspended | deleted | The member, or an administrator of their area. This is [erasure](personal-data.md): the row stays without personal data (stories B54 and B55) |

Known drift: web and mobile still carry the old `pending` value and lack `deleted` (#61).

## Invariants
- Email is the username; phone and address are contact and residency data, visible to admins only.
- First login after approval forces a password change, then PIN setup; biometric login is optional after that.
- A member belongs to exactly one sector and can only report inside it.
- Other members never see who reported an issue.
- The pod keeps the **member status history**: for each status, from when to when somebody of a sector had it (stories B112 and B113). It starts on the day that the pod gets the table; nothing is made up for the time before. The [area reports](area-report.md) count from it.
- A `deleted` member cannot log in, and tokens from before stop working. Lists and counts of members leave them out.
- A `suspended` member cannot log in, and every call and token refresh is refused (story B79). A ground admin who is suspended loses that role, and does not get it back when reinstated (story B84).
- When the email to a member or administrator cannot be sent, the change it reports is not made, and the administrator is told.
- A member who forgot their password can [reset](password-reset.md) it by email.
- A member can turn push off for themselves (`push_enabled`, story B81). It is on by default. [Messages](message.md) still arrive in the app.
- A member can get an [export](personal-data.md) of their data.

## Relationships
- Belongs to a [sector](sector.md).
- Reports [issues](issue.md).
- May become a [ground admin](ground-admin.md).
- Accepts the [privacy notice](privacy-notice.md) with a [consent](consent.md).
- Has [device registrations](device-registration.md) for push.

## Say / do not say
- Say **member**. Do not say "user", "citizen" or "resident" in product text.

## Decided by
Domain model v0.3 §2.5 to §2.7 and §10.1 (email + password, web registration, admin approval). V039 moved legacy `pending` rows to `pending_approval` and removed the value.
