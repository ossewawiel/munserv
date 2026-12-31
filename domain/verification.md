# Verification

## Definition
A request for a ground admin to confirm on site that a reported issue exists, or that a fix is real, with an outcome and an optional reason.

## Why it exists
Administrators cannot visit every report. Trusted members on the ground turn a `reported` issue into a `confirmed` one and catch fixes that did not happen.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.verification.domain.IssueVerification`, `VerificationType`, `VerificationStatus`, `VerificationOutcome`, `VerificationReason`, `VerificationMode`, `IssueVerificationId` |
| Database | `issue_verifications`, enums `verification_mode`, `verification_reason` |
| TypeScript | `IssueVerification`, `VerificationType`, `VerificationStatus`, `VerificationResult`, `VerificationReason`, `VerificationMode` |
| Dart | `VerificationType`, `VerificationResult`, `VerificationReason`, `VerificationAnswer` |

## Values
| Set | Values |
|---|---|
| type | `existence` (is the issue real), `fix` (is it fixed) |
| status | `pending` → `completed` or `expired` |
| outcome | `confirmed`, `not_found`, `not_fixed`, `cannot_verify` |
| reason (when declining) | `busy`, `away`, `cannot_find`, `wrong_location`, `not_an_issue` |

`expired` is set when a sector chief overrides the issue's state, or when the assigned ground admin's role ends (revocation or approved step-down).

What a ground admin chooses on site, and what it sends. The main button (`Confirm Issue Exists`, `Confirm Fix is Complete`) sends `confirmed` without a reason. The other button (`Cannot Verify`, `Not Fixed`) offers these choices:

| Choice | `existence` | `fix` |
|---|---|---|
| Not Fixed | not offered | `not_fixed`, no reason |
| Cannot find the issue (`cannot_find`), This is not actually an issue (`not_an_issue`) | `not_found` + reason | `cannot_verify` + reason |
| I am busy right now (`busy`), I am away from the area (`away`), Location seems incorrect (`wrong_location`) | `cannot_verify` + reason | `cannot_verify` + reason |

## Verification mode (per sector)
How a request reaches ground admins is a [sector](sector.md) setting: `all_notified`, `admin_assigns`, `nearest_auto`, `first_come`.

## When one starts
A new [issue](issue.md) starts one of the type `existence`, and each change to `fixed` one of the type `fix` (story B128). An administrator can also ask by hand while the issue is `reported` or `fixed`. The mode says who is asked by itself:

| Mode | What happens |
|---|---|
| `all_notified`, `first_come` | Every ground admin who can be asked gets a message, and the first answer counts |
| `nearest_auto` | The same in v1. The pod does not know where a ground admin is |
| `admin_assigns` | Nothing, until an administrator chooses one person |

- A person **can be asked** when they are an active ground admin of the issue's sector and did not report the issue (story B127). When nobody can, no verification starts.
- One issue has at most one pending verification of each type. A new request by an administrator takes the place of a pending one, which expires (story B127).
- When the issue leaves the state that a verification asks about, the pending one expires (story B127).
- When everybody was asked, the answer `cannot_verify` with the reason `busy` or `away` counts for that person only. The verification ends when nobody is left (story B129).
- A report or a change of state never fails because its verification could not start.

## Who reads one
An administrator of the area reads everything. A ground admin reads their own answers. Everybody else reads the type, result and times, without a name, a reason or a note (story B130).

## Invariants
- A `confirmed` existence outcome moves the issue to `confirmed`; a `not_fixed` fix outcome moves it to `reopened`; a `not_found` existence outcome moves it to `rejected`.
- An outcome that changes the issue's state writes an `issue_state_history` row that names the ground admin. When the issue has already moved on and the change is not legal, the answer is kept and the state stays.
- When an issue is [merged](issue.md) into another one, its pending verifications expire. A merged report takes no new ones.
- A verification done by a member who was [erased](personal-data.md) keeps its outcome, reason and time, and shows no name.
- A ground admin's response rate is derived from verifications answered versus requested.
- A ground admin's pending count is the pending verifications in their sector assigned to them or unassigned; an ended role has none.
- Only an active ground admin of the issue's sector can be assigned a verification or answer one.

## Relationships
- Belongs to an [issue](issue.md) and is assigned to a [ground admin](ground-admin.md).
- Creates [messages](message.md) of type `verify_new_issue` and `verify_fix`.

## Say / do not say
- Say **verification** in code and specs. On a screen say **check on site**. Do not say "inspection" or "review". "Audit" is the security log.

## Decided by
Ground admin messaging feature spec; V021.
