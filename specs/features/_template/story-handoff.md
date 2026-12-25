---
issue: 0
story: W00
title: ""
platform: backend | web | mobile | infra
status: pending
depends_on: []          # other story ids or issue numbers that must be merged first
touches: []             # feature folders this story edits; the orchestrator serialises overlaps
ui: false               # true when the story adds or changes a screen; then a canvas is required before dispatch
user_facing: false      # true when a person outside the team sees or feels the change (API behaviour, mail, data they read); ui or user_facing requires an Eyeball block
proves: ""              # an exit id such as M1-3: the prover agent writes its tests; empty on a handoff that builds
eyeball_exempt: []      # acceptance criteria no person can see (a gate passing), e.g. [AC6]; every other AC needs a check that covers it
design_canvas: ""       # set by the designer: canvas URL
design_artboards: []    # set by the designer: artboard files under design/canvases/<feature>/
design_approved: false  # set by the orchestrator after the design-reviewer's APPROVE (the user's, until design/direction.md exists)
created_by: feature-planner
created_at: ""
files_changed: []
tests_added: []
---

# W00 · Title (Platform)

Read `domain/README.md` for every term used below. This handoff is complete on its own; do not read the feature spec or other platforms' handoffs unless a step says so.

## Outcome
One sentence: what a user or caller can do after this story that they could not before.

## Acceptance criteria
- [ ] AC1 (copied verbatim from the GitHub issue)
- [ ] AC2

## Visual (ui stories only)
Which artboard each screen and state must match, by file name. "None" for non-UI stories.
The artboards and their annotations outrank this handoff on visual detail (copy, order, severity,
formatting): describe *what* here, never restate *how it looks*. Each artboard in scope needs a
story or use-case so the visual gate renders it.

## Contract
API or type changes this story depends on, quoted from `specs/contracts/openapi.json` (generated from the controllers) / `types.md`; a shape not built yet is written here and the backend story makes it true. "None" if none.

## Steps
Numbered, imperative, one file per step where possible. Each step names the file path, what to add or change, and the test that proves it.

1. `path/to/File.kt`: add `X`. Test: `path/to/FileTest.kt` `should ... when ...`.
2. ...

## Do not
- Things that look reasonable but are wrong for this story (other platforms, renames, refactors outside the listed files).

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
**Required only when `ui: true` or `user_facing: true`.** For any other story, delete this section; the story goes from reviewer `APPROVE` straight to ready to merge.

Write 2 to 6 checks that together cover every acceptance criterion. The rules and the `auto` forms are in `specs/features/_template/eyeball-reference.md`. Do not copy them here. `python3 scripts/lint-handoffs.py <handoff>` checks this block. The implementer corrects `url` and `as` if what shipped differs.

```yaml
- id: E1
  title: Pod chief grants support access
  as: pod_chief
  services: [db, backend, web]
  url: http://localhost:3000/settings/pod
  steps:
    - Log in as the pod chief.
    - Open Pod Settings, then Support Access.
    - Click Grant.
  expect: A new active grant appears in the list with a revoke button.
  covers: [AC1]
- id: E2
  title: Anonymous delete is refused
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Photos/deletePhoto
  probe:
    method: DELETE
    path: /api/v1/photos/00000000-0000-0000-0000-000000000000
    expect_status: 401
    expect_body: UNAUTHENTICATED
  steps:
    - Open the deletePhoto operation without logging in.
    - Press Try it out, then Execute.
  expect: The answer is 401 with the code UNAUTHENTICATED.
  covers: [AC2]
```
