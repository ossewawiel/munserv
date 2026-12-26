# Fast first visit (v1-performance)

Plan step: S29. Milestone M3 of `specs/requirements/v1.md`. GitHub: [v1-performance](https://github.com/ossewawiel/munserv/milestone/8).

## Goal
The portal opens quickly on a phone with a middling connection, lists stay quick as a pod grows, and CI keeps it so.

## Actors
- **Administrator**: opens the portal, often on a phone.
- **Member**: sees the map in the app, and lists of issues.
- **The project**: fails a PR that makes the first visit slow.
- **The prover**: writes the tests that prove both exits, after the code has merged.

## What the code does today (measured on master `ec753e9`, 2026-12-25)
| What | Measured | Settled by |
|---|---|---|
| Script and styles on every page of the portal | 385 KB gzip, in one script and one style file | W37, W38 |
| The street map picture | 17.8 MB, in the portal and in the app | I17 |
| Login page, Lighthouse mobile | LCP 46.8 s, CLS 0 | I17, W37, W38 |
| Dashboard, Lighthouse mobile | LCP 89.5 s, CLS 0 | I17, W37 |
| A crash in one page of the portal | White screen | W37 |
| `GET /issues`, 20,000 issues, page of 20 | 0.9 to 1.1 s, 21 statements, all rows read | B31 |
| The same, page of 100 | 0.9 to 1.0 s, 101 statements | B31 |
| `GET /admin/members`, 2,000 members, page of 20 | 0.1 to 0.17 s, 22 statements, all members read | B32 |
| The portal's map | The 100 hottest issues of the pod, never more | B33, W39 |
| The app's map | The 20 issues of the last list page | B33, M27 |
| The app's typeface | Downloaded from Google at the first start | M28 (#480), which moved to `specs/features/v1-look/` when the look was picked |

The times come from the planner's Windows machine, with a throwaway database. Only the ratio between before and after counts. Lighthouse ran three times on each page, with gzip and with a stub in place of the backend. The build with both parts done was a trial, not finished code:

| Build | Login LCP | Dashboard LCP | Login download |
|---|---|---|---|
| Today | 46.8 s | 89.5 s | 385 KB |
| Small picture (118 KB) only | 3.4 s | 1.8 s | 385 KB |
| Small picture, lazy pages, W38's five steps | 2.0 s | 1.9 s | 179 KB |

## Decisions
| # | Question | Choice | Why |
|---|---|---|---|
| 1 | What "initial route" means | `/login`, the first page of a new visitor: every script and style file that the browser asks for | It is the only page that everybody starts on. The dashboard, about 255 KB, has the budget for LCP |
| 2 | Lighthouse tool | `lighthouse` and size-limit behind our own command, `pnpm budgets`. No Lighthouse CI package | The dashboard needs a login and an API. One command gives one table, here and in CI |
| 3 | Where the table shows | In the summary and the log of the run, not as a comment | A comment needs write rights in a job that runs the PR's own code. Those rights could also set the labels that the guards read |
| 4 | When CI starts to check | Last, in I16, for every PR without a path filter | Earlier, every PR would be red |
| 5 | Enough by lazy pages alone? | No: 263 KB. W38 takes five more steps | Measured one by one in the trial |
| 6 | The file format of the map | Portal: AVIF, with WebP behind it. App: WebP | Flutter does not read AVIF on every phone |
| 7 | One picture or two | Two cuts of the same picture: 1600 wide, and the middle 3:4 for tall screens | On a phone the screen shows only the middle, enlarged. The cut keeps the same part in view |
| 8 | A crash or a missing file | The existing error message, and Retry reloads the page | React keeps a failed import. After a release the old files are gone |
| 9 | How lists page | `Pageable` with plain SQL: count, then one page joined with its first photo | The photo and the counts come in the same query. The answer stays the same |
| 10 | New indexes | None for lists; one for the map | 20,000 issues sort in 3 ms without one |
| 11 | The index for the map | A new GIST index on flat coordinates, beside the one on `geography` | A `geography` box has curved sides and can miss points at the edge of the screen |
| 12 | How many markers | The 500 hottest in the map area, with the total | More makes a phone slow. The new look can say "500 of 812" |
| 13 | Order of members | Newest first | There was none, and pages in SQL need one |
| 14 | Combining member filters | As today: only one counts | A story about speed changes no answers |

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B31 Issue lists read one page from the database | #470 | backend | M3-2 |
| B32 The member list reads one page from the database | #471 | backend | M3-2 |
| B33 The issues inside a map area can be read | #472 | backend | scope only |
| W36 One command checks the portal against its speed budgets | #473 | web | M3-1 |
| W37 Each page loads its own code, and a crash stays on its page | #474 | web | M3-1 |
| W38 The login page downloads 200 KB or less | #475 | web | M3-1 |
| I17 The street map background weighs 150 KB or less | #476 | infra (web and mobile files) | M3-1 |
| I16 CI checks the speed budgets on every PR | #477 | infra | M3-1 |
| W39 The portal's issue map loads the part that is on the screen | #478 | web | scope only |
| M27 The app's issue map loads the part that is on the screen | #479 | mobile | scope only |
| PROOF-M3-1 Prove exit M3-1: a page over its speed budget fails the build | #481 | web tests | M3-1 |
| PROOF-M3-2 Prove exit M3-2: issue and member lists page in SQL | #482 | backend tests | M3-2 |

"Scope only" means that the plan asks for it and no exit names it, so no proof waits for it.

## Contract
New: `GET /issues/map` (B33). No other route changes its shape.

## Domain
`domain/issue.md` gains the **map area**. No new enum value.

## Design
No story of this feature waits for the look: M28 (#480) went to `v1-look`. I17 keeps the picture and changes its files; its PR shows both, with the difference in numbers. By calculation no visual baseline moves. If one does, the owner's `design-approved` label is needed, once, on that PR.

W37 shows an existing error message where a white page was. W39 and M27 load other issues on the same map. None of them adds a look, so none needs a canvas.

## Known limits
- The portal names Source Sans 3 and loads no font, so most visitors see the fallback. The new look decides on that; a web font must fit in the budgets.
- With more than 500 issues in view, the map leaves out the coolest and does not say so yet.
- The budgets measure a portal with a stub in place of the backend. They do not measure the server.
- A list still counts all its issues for the number of pages: 5 ms for 20,000.

## Out of scope
- `DashboardService`, which loads all issues of a sector: M9.
- Search in the member list. The portal sends it and the backend ignores it.
- Grouping of markers, and any change of a page that the new look will draw again (S63 to S65).
- Compression and caching on the web server: M5.
