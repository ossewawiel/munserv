---
issue: 240
story: FIX240
title: "Pod Administrators search box follows the URL after Back and Forward"
platform: web
status: completed
depends_on: []
touches:
  - web/src/features/pod-chief
  - specs/features/pod-chief-mvp
ui: false
user_facing: true
eyeball_exempt: [AC4, AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-11-29"
files_changed:
  - web/src/features/pod-chief/PodAdministratorsPage.tsx
  - web/src/features/pod-chief/PodAdministratorsPage.test.tsx
  - specs/features/pod-chief-mvp/081-W21b-pod-administrators-live-table-web.md
  - specs/features/pod-chief-mvp/240-FIX240-search-follows-url-web.md
tests_added:
  - "PodAdministratorsPage search debounce: should empty the search box when back leaves the search"
  - "PodAdministratorsPage search debounce: should restore the search box when forward returns to the search"
  - "PodAdministratorsPage search debounce: should drop a search typed just before back"
  - "PodAdministratorsPage search debounce: should keep the typed text when a header is clicked before the debounce"
---

# FIX240 · Search box follows the URL after Back (Web)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so.

`ui: false` on purpose: no screen, state or component shape changes. The search box keeps the look of the approved W21 artboard `TableSearchActive`; only its value now follows the browser history. `user_facing: true`: a pod chief sees the box text and the list change.

## Outcome
After the browser Back or Forward button, the Pod Administrators search box shows the search of the address it lands on, and a search typed just before Back no longer overwrites that address.

## Acceptance criteria
Issue #240 has no checklist; the planner derived these from its three findings (1 and 2 here, 3 as AC4).
- [ ] AC1: After the browser Back or Forward button, the search box shows the `q` of the address it lands on, and is empty when that address has no `q`.
- [ ] AC2: A search typed less than 300ms before Back or Forward is dropped; it does not change the address Back or Forward restored.
- [ ] AC3: Typing still writes `q` 300ms after the last keystroke with no new history entry, and a header click or filter change during typing keeps the typed text.
- [ ] AC4: W21b handoff Eyeball E2 no longer expects Back to restore a search; its Back step proves one Back undoes a sort clicked after the search.
- [ ] AC5: `pnpm lint`, `pnpm typecheck`, `pnpm test:run` and `pnpm build` pass.

## Visual (ui stories only)
None.

## Contract
None. `GET /api/v1/pod/administrators` and its `q`, `role`, `wardId`, `sort` parameters are unchanged; this is page state only.

## Steps
1. `web/src/features/pod-chief/PodAdministratorsPage.test.tsx` (tests first, they fail on master):
   - Add a test-only `HistoryButtons` component in this file: `useNavigate()` from `react-router-dom`, two `<button>`s named `History back` (`navigate(-1)`) and `History forward` (`navigate(1)`). Render it next to `<PodAdministratorsPage />` inside the existing `MemoryRouter` in `renderPage`.
   - Inside `describe('search debounce')` (fake timers already on), add, using `fireEvent` like the tests around them:
     - `should empty the search box when back leaves the search`: click the Name sort button, change the `Search` textbox to `zzzz`, advance 300ms, assert `lastQuery()` has `q: 'zzzz'`; click `History back`; assert the textbox has value `''` and `lastQuery()` equals `{ sort: undefined }`.
     - `should restore the search box when forward returns to the search`: same start, Back, then `History forward`; assert the textbox has `zzzz` and `lastQuery()` matches `{ q: 'zzzz', sort: { column: 'displayName', direction: 'asc' } }`.
     - `should drop a search typed just before back`: click Name, change to `zzzz`, advance 100ms, click `History back`, advance 300ms; assert textbox `''` and `lastQuery()` equals `{ sort: undefined }`.
     - `should keep the typed text when a header is clicked before the debounce`: change to `ward`, advance 100ms, click Name, advance 300ms; assert textbox `ward` and `lastQuery()` matches `{ q: 'ward', sort: { column: 'displayName', direction: 'asc' } }`.
   Test: `cd web && pnpm test:run src/features/pod-chief/PodAdministratorsPage.test.tsx`; the first three fail before step 2, the fourth passes. If a history click does not re-render, wrap it in `act(() => { ... })`.
2. `web/src/features/pod-chief/PodAdministratorsPage.tsx`:
   - Import `useLocation` and `useNavigationType` from `react-router-dom`; read `const location = useLocation();` and `const navigationType = useNavigationType();`.
   - Right after the `searchInput` `useState`, resync during render, by React's "storing information from previous renders" pattern (the `react-hooks` lint allows a guarded `setState` in render). Back and Forward are `POP`; a header click is `PUSH` with the same `q`, so typed text survives it (AC3):
     ```ts
     const [synced, setSynced] = useState({ key: location.key, search: urlSearch });
     if (synced.key !== location.key) {
       setSynced({ key: location.key, search: urlSearch });
       if (navigationType === 'POP' || synced.search !== urlSearch) setSearchInput(urlSearch);
     }
     ```
   - Give `writeSearch` a second argument, `typedAtKey: string`. First line of its body: `if (navigationType === 'POP' && typedAtKey !== location.key) return;`, with a one-line comment that Back or Forward since the last keystroke means the URL wins. The hook keeps the latest callback in a ref, so the timer sees the latest render's `location` and `navigationType`. `handleSearchChange` calls `writeSearch(value, location.key)` and lists `location.key` in its dependencies.
   Test: step 1's file passes in full.
3. `specs/features/pod-chief-mvp/081-W21b-pod-administrators-live-table-web.md`, Eyeball E2 only: replace step 3 `'Press the browser Back button.'` with `'Click the Email header, then press the browser Back button.'`, and the expect's last clause `Back restores the previous result.` with `Back removes the arrow from Email and the search field still says zzzz.`
   Test: `grep -n "Back removes the arrow from Email" specs/features/pod-chief-mvp/081-W21b-pod-administrators-live-table-web.md` prints one line.

## Do not
- Do not add `cancel` to `useDebouncedCallback` or touch its file: the guard in step 2 covers the pending write, and an unused `cancel` is dead code.
- Do not `useEffect` to copy the URL into `searchInput`, do not reset the box on every location change (a header click mid-typing keeps the text), and do not drop `{ replace: true }` from the search write.
- Do not touch `DataTableCard.tsx`, the visual baselines, the locale files, `hooks.ts`, `api.ts` or the stale W14 doc comment on the page.
- Do not edit any other check in the W21b handoff, and do not try to make it pass `lint-handoffs.py`: CI lints only new handoffs.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: Back empties the search box and Forward brings it back
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Log in as podchief@munserv.local with password podchief123, then open the Pod Administrators page.
    - Click the Name header.
    - Type zzzz into the search field and wait two seconds.
    - Press the browser Back button once.
    - Press the browser Forward button once.
  expect: After Back the search field is empty, Name has no arrow and everyone is listed; after Forward the field says zzzz and nothing matches.
  covers: [AC1, AC3]
- id: E2
  title: A search typed just before Back is dropped
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Open http://localhost:3000/pod-administrators and click the Name header.
    - Click into the search field and type zzzz.
    - Straight away, press the Alt and Left arrow keys together, then wait two seconds.
  expect: The search field stays empty, Name has no arrow, every administrator is listed and the address bar has no q=zzzz.
  covers: [AC2]
- id: E3
  title: A header click while typing keeps the search
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/pod-administrators
  steps:
    - Open http://localhost:3000/pod-administrators.
    - Type ward into the search field, click the Email header at once, then wait two seconds.
  expect: The search field still says ward, only matching administrators are listed by email, and the address bar shows q=ward and sort=email:asc.
  covers: [AC3]
```
