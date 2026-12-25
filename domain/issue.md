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
| `reporterId` | The first member who reported it; hidden from other members |
| `reportCount` | How many members have reported this same problem; feeds [heat](heat.md) |
| `location`, `address` | GPS point plus an optional reverse-geocoded address |
| `state` | See [issue-state](issue-state.md) |
| `type` | See [issue-type](issue-type.md) |

## Invariants
- An issue is created in state `reported` with heat 10.
- A state change writes an `issue_state_history` row with the actor and an optional note.
- Duplicate reports are linked to the existing issue rather than creating a new one; they raise `reportCount` (manual linking for now).
- Reporter identity is visible to admins only.
- When the reporter is [erased](personal-data.md), the issue stays with its state, heat and history, and its reporter has no name any more.
- An issue that is `fixed`, `closed` or `rejected` is deleted when its [retention period](personal-data.md) ends (story B58). An open issue is not.
- The app keeps a copy of the member's own issue list on the phone. The **last sync** is the time the server last sent that list; the app shows it with the copy.
- A **map area** is the part of a map that is on the screen, given by its four sides: `west`, `south`, `east` and `north`, in degrees. An issue exactly on a side is inside. A map loads the issues in its map area, the hottest first and at most 500.

## Relationships
- Belongs to a [sector](sector.md) and a reporting [member](member.md).
- Has many [photos](photo.md) and [verifications](verification.md).
- Starts as a [queued report](queued-report.md) on the member's phone.

## Say / do not say
- Say **issue** for the tracked problem and **report** for one member's submission. Several reports can belong to one issue.
- Do not say "ticket" or "case".
- Say **map area**. Do not say "bounding box" or "viewport". It has nothing to do with a [sector](sector.md) or a [boundary](boundary.md).

## Decided by
Domain model v0.3 §4; ADR 004 (result pattern for transitions).
