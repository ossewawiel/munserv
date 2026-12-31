# Issue

## Definition
A reported infrastructure problem at a GPS location inside a sector, with photos, a type, a lifecycle state and a heat score.

## Why it exists
It is the thing the whole system tracks: from a member's photo to a municipal fix, with a visible history.

## Code names
| Platform | Identifier |
|---|---|
| Kotlin | `com.munserv.issues.domain.Issue`, `IssueStateHistoryEntry`, `IssueId` |
| Database | `issues`, `issue_state_history` |
| TypeScript | `Issue`, `IssueSummary`, `StateHistoryEntry`, `IssueFilterParams` |
| Dart | `Issue`, `IssueFilter`, `StateHistory` |

## Fields that carry meaning
| Field | Meaning |
|---|---|
| `sectorId` | The sector of the member who reported it; a member can only report in their own sector |
| `reporterId` | The first member who reported it; only administrators and support grants receive it |
| `reportCount` | How many members have reported this same problem, counting the members of merged reports; feeds [heat](heat.md) |
| `location`, `address` | GPS point plus an optional reverse-geocoded address |
| `state` | See [issue-state](issue-state.md) |
| `type` | See [issue-type](issue-type.md) |

## Invariants
- An issue is created in state `reported` with heat 10.
- The app gives each report the id of its issue. The same id sent again is the same issue.
- A state change writes an `issue_state_history` row with the actor (an admin, a ground admin or a support grant) and an optional note.
- Every new report makes an issue of its own. An administrator who sees that two issues are the same problem merges them (see below; stories B93 to B96).
- Reporter identity is visible to admins only: the API leaves `reporterId` out for every member, the reporter included.
- When the reporter is [erased](personal-data.md), the issue stays with its state, heat and history, and its reporter has no name any more.
- An issue that is `fixed`, `closed` or `rejected` is deleted when its [retention period](personal-data.md) ends (story B58). An open issue is not.
- The app keeps a copy of the member's own issue list on the phone. The **last sync** is the time the server last sent that list; the app shows it with the copy.
- A **map area** is the part of a map that is on the screen, given by its four sides: `west`, `south`, `east` and `north`, in degrees. An issue exactly on a side is inside. A map loads the issues in its map area, the hottest first and at most 500.

## Merging a duplicate
Two members report the same pothole, so there are two issues. A sector administrator **merges** one into the other.
- The **main issue** is the one that goes on. The administrator chooses it.
- The **merged report** is the one that was merged into it. It is no issue any more, only a report that belongs to the main issue.

| Question | Answer |
|---|---|
| Which two | Both open, in the same sector, and neither merged before. The type may differ |
| Count and heat | `reportCount` of the main issue rises by the number of members it did not have yet, and [heat](heat.md) by 5 for each of them. The same member twice adds nothing |
| State of the merged report | It stays as it was and never changes again. A merge is no state change and no rejection, and writes no state history |
| Where the merged report shows | In no list, on no map and in no count. Its id leads to the main issue |
| Its reporter | Sees the main issue in their own list, and gets a [message](message.md) for each change of its state |
| Its photos | Show on the main issue, after the main issue's own. The [photo check](photo.md) compares each photo with the report it came with |
| Its pending verifications | Expire |
| Reports merged into it before | Move along to the new main issue |
| Undo | None in v1. The row keeps everything, so that an undo can be built |

## Relationships
- Belongs to a [sector](sector.md) and a reporting [member](member.md).
- Has many [photos](photo.md) and [verifications](verification.md).
- Starts as a [queued report](queued-report.md) on the member's phone.

## Say / do not say
- Say **issue** for the tracked problem and **report** for one member's submission. Several reports can belong to one issue.
- Say **merge**, **main issue** and **merged report**. Do not say "link", "close as duplicate", "master" or "parent".
- Do not say "ticket" or "case".
- Say **map area**. Do not say "bounding box" or "viewport". It has nothing to do with a [sector](sector.md) or a [boundary](boundary.md).

## Decided by
Domain model v0.3 §4; ADR 004 (result pattern for transitions). Merging: `specs/features/v1-dashboards/spec.md`.
