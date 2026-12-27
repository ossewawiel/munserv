# Investigation: a filter set on page 2 can show nothing

Issue: #668 · Investigated 2026-12-26 on `20e929a` · Platform: mobile · Fix handoff: `668-filter-starts-on-page-1-mobile.md`

## Problem
A member stands on page 2 of the issues and sets a filter. The app asks for page 2 of the filtered list. When fewer than 21 issues fit, that page is empty and the app says that there are no issues.

## Steps taken
1. Read both providers, their pages, `IssueFilter`, `IssueController.listIssues` and the tests.
2. Read M61 (#644), M65 (#648), M23 (#416), M27 (#479), #485 and #664, which change the same feature folders.
3. Ran a scratch test in a container with Flutter 3.47.2, before and after a trial of the fix. The scratch files are not in this branch.

## Root cause
- `mobile/lib/features/issues/providers/issue_providers.dart`: `setStateFilter` (`:72`), `setTypeFilter` (`:77`) and `setSortBy` (`:82`) copy the filter and keep its page. `resetPage` (`:99`) says "when filters change", and nothing calls it.
- `mobile/lib/features/messages/providers/messages_providers.dart`: `setStatusFilter` (`:79`) and `setTypeFilter` (`:83`) do the same, with an uncalled `resetPage` (`:97`).

The server is right: page 2 of a list with one page is empty.

The member cannot page back. `issue_list_page.dart` draws the page buttons only below rows, and an empty page has none. "Clear" helps, because `clearFilters` makes a new filter on page 1.

## Evidence
| On page 2, then | Page asked for today | With the fix |
|---|---|---|
| Set a state | 2 | 1 |
| Set a type | 2 | 1 |
| Change the order | 2 | 1 |
| The member's sector changes | 2 | 1 |
| Set a status on the messages | 2 | 1 |

With the fix the whole phone suite passes (470 tests with the five of the trial), and so does `flutter analyze --fatal-infos`.

- **The sector** has the same cause in the listener at the top of `IssueFilterState`. The filter outlives a logout, so the next member can start on page 2 of another sector.
- **The messages** cannot show the fault today. No button calls their `nextPage`, so they always stand on page 1. The fix is one word in each setter, so it goes along.

## Affected components
Mobile: two providers and their tests. Backend and web: no change.

## Order
- **This fix goes before M61 (#644).** M61 waits for the kit of the new look (#642), and this fix waits for nothing. M61 changes `clearFilters` in the same file and draws new filter buttons, which then get the right page without knowing about it. `depends_on` of M61 now names #668.
- M65 (#648) changes only `presentation` of the messages. It is free.
- #485 changes `issues/domain`, and may run at the same time. Until it is in, a type or state of two words is refused on every page.
- M23 (#416) and M27 (#479) change `issue_providers.dart` elsewhere. `touches` keeps them apart.

## Found beside it, not solved here
All read in the code, not run.
1. **A member sees only the newest 20 messages.** `MessagesPage` has no way to the next page. M65 does not add one. No issue yet.
2. **Home shows the filtered list.** `home_page.dart:117` reads `issuesProvider`, the list with the filter and the page that were set last. The recent issues of Home follow a filter set on another page, also after a new login. No issue yet.
3. **A slow answer can win.** `_fetch` stores what arrives last, not what was asked last. No issue yet.

## Risk
Low. No screen, text or request changes, except the page number.
