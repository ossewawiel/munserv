# Message

## Definition
A system-generated notification to a member or administrator that may require an action, such as accepting an invitation or verifying an issue.

## Why it exists
The system has to ask people to do things and record whether they did. Messages are that record, independent of how they are delivered.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `MessageType`, `MessageStatus` (in `com.munserv.shared.enums`), `MessageService`, `MessageFactory` |
| Database | `messages`, enums `message_type`, `message_status` |
| TypeScript | `Message`, `MessageType`, `MessageStatus`, `MESSAGE_ACTION_TYPES` |
| Dart | `MessageType`, `MessageStatus`, messages pages |

## Values
Status: `unread` → `read` → `actioned` or `dismissed`.

Types: `ground_admin_invitation`, `ground_admin_application`, `ground_admin_approved`, `ground_admin_declined`, `ground_admin_invitation_declined`, `ground_admin_invitation_accepted`, `ground_admin_revocation`, `ground_admin_stepdown_request`, `verify_new_issue`, `verify_fix`, `member_registration`, `monthly_report`, `admin_welcome`.

Milestone M8 adds two (story B70): `issue_state_changed` and `issue_reported`.

## Who gets what
| Type | Recipient | Channel |
|---|---|---|
| `issue_state_changed` | The member who reported the issue, and the members of its [merged reports](issue.md) (story B95), one message each | Push |
| `verify_new_issue`, `verify_fix` | The ground admin who is asked | Push |
| `ground_admin_invitation`, `ground_admin_approved`, `ground_admin_declined`, `ground_admin_revocation` | The member it is about | Push |
| `issue_reported`, `member_registration` | Every admin of the sector (`sector_admin` and `sector_chief`) | Portal inbox |
| `ground_admin_application`, `ground_admin_stepdown_request` | The same admins | Portal inbox |
| `ground_admin_invitation_accepted`, `ground_admin_invitation_declined` | The admin who invited | Portal inbox |
| `admin_welcome` | The new administrator | Portal inbox |
| `monthly_report` | Each chief, for their own level | Portal inbox |

No type sends an email. Email is only for account events, which are no messages: approval, a new administrator, rejection, [password reset](password-reset.md), suspension and reinstatement.

## Push
Push is a way to deliver a message that is already stored. It is not a second kind of message, and the pod works without it (stories B81 to B83, M46 and M47).
- What leaves the pod holds at most the issue's id and its new state. The phone writes the text itself, in the language of the app.

| Types | `issueId` | `state` |
|---|---|---|
| `issue_state_changed` | yes | yes |
| `verify_new_issue`, `verify_fix` | yes | no |
| `ground_admin_*` | no | no |

- It goes out after the message is stored, to each [device registration](device-registration.md) of the member. A failed push changes nothing in the pod.
- A member who turned push off, or who is suspended, gets none. The message is in the app all the same.

## Invariants
- Actionable types carry an action payload; acting on a message performs the domain operation (for example accepting a ground admin invitation) and marks it `actioned`.
- A message is addressed to one recipient: a member or an admin.
- `ground_admin_application` and `ground_admin_stepdown_request` go to every admin of the member's sector (`sector_admin` and `sector_chief`), never to members.
- Approving or rejecting a `ground_admin_application` decides the application, with the rejection note as the reason. Only an admin can answer a `ground_admin_application` or a `ground_admin_stepdown_request`.
- An **action message** waits for an answer or an acknowledgement: it has an action type, and that is not `view`. The [dashboard](dashboard.md) counts the unread ones.
- A `verify_new_issue` or `verify_fix` message is answered by answering its [verification](verification.md), never on the message. The message of the ground admin who answered becomes `actioned` with the outcome. The other messages about that verification become `dismissed`, and so do all of them when it expires.
- A merge sends no message by itself.
- A message that names a member points to that member: as recipient, sender or related entity, or with the member's id in its metadata. [Erasure](personal-data.md) and the rejection of a registration delete every message that points to the member.
- `admin_welcome` is created with every new administrator, on both routes that create one, and carries the initial tasks in `metadata.tasks`. Until story B74 only `POST /pod/administrators` creates it.
- `issue_state_changed` and `issue_reported` point to the issue. They name no member, and do not repeat the note of a state change.
- `monthly_report` counts the issues in the chief's area that went to `fixed` in one calendar month, in the pod's time zone. An issue counts once, also when it was fixed twice.

## Relationships
- Produced by [ground admin](ground-admin.md) and [verification](verification.md) flows (a verification mostly starts by itself, story B128), by a new [issue](issue.md) and each change of its state, by member registration, by a new administrator, and once a month.

## Say / do not say
- Say **message** for the record. Say **notification** or **push** only for the delivery to a phone.

## Decided by
Ground admin messaging feature spec; V015, V016, V020, V024. The table of recipients: `specs/requirements/v1.md`, Messages. Push: `specs/features/v1-notifications/spec.md`.
