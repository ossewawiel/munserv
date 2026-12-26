---
issue: 538
story: W71
title: "The portal can merge a report and find a main issue nearby"
platform: web
status: pending
depends_on: [532, 533, 536, 478]
touches: [web/src/features/issues, web/src/test/mocks]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# W71 · The portal can merge a report and find a main issue nearby (Web)

Read `domain/README.md`, `domain/issue.md` (Merging a duplicate) and `web/CLAUDE.md` first. This handoff is complete on its own.

No screen calls these hooks yet; W75 (#542) does.

## Outcome
A dialog can list the likely main issues, merge, and say in plain words why a merge was refused.

## Acceptance criteria
- [ ] AC1 One hook gives the open issues of the same sector within 1 km of a report, the nearest first, each with its distance in metres. The report itself is not among them.
- [ ] AC2 Another hook merges. After a success the main issue is in the cache, and the issues, the map and the dashboards load again; after a refusal nothing does.
- [ ] AC3 Each refusal of the server becomes a typed problem, and an unknown error becomes one general problem.
- [ ] AC4 The mock server answers the merge, and lint, typecheck, tests and build pass.

## Contract
From B93 (#532): `POST /issues/{id}/merge` with `{"mainIssueId": "…"}`. `200` answers the main issue as `Issue`. `409`: `{"error": {"code": "CONFLICT", "message": "…", "details": {"reason": "already_merged" | "main_is_merged" | "other_sector" | "not_open"}}}`. Also `400` `VALIDATION_ERROR`, `403` `FORBIDDEN` and `404` `NOT_FOUND`.
From B94 (#533): `Issue` can have `mergedReports: [{"id": "…", "description": "…", "createdAt": "…"}]`; the description can be missing.
From B97 (#536): `GET /issues/map?west&south&east&north&sectorId&open=true` answers `{"items": IssueSummary[], "total": number}`.

## Steps
1. `web/src/features/issues/types.ts`: `MergedReport`, `mergedReports?` on `Issue`, `MainIssueCandidate` (an `IssueSummary` with `distanceMeters`) and `MergeProblem`, a union on `kind`: the four reasons, `not_allowed`, `not_found`, `unknown`.
2. `web/src/features/issues/distance.ts` (new, pure): `distanceMeters(a: GeoPoint, b: GeoPoint)` (haversine) and `areaAround(point: GeoPoint, meters: number): MapArea`. Test: `distance.test.ts`, two known points in Johannesburg within 1 m, and every point at 1 km inside the area.
3. `web/src/features/issues/mergeProblem.ts` (new): `toMergeProblem(error: unknown)`, with a type guard and no cast. Test: `mergeProblem.test.ts`, one case for each code and reason, a network error and a body without a code.
4. `web/src/features/issues/api.ts`: `merge(id, mainIssueId)`; `getOnMap(area, filter?)` takes an optional `{ sectorId, open }`. Test: `api.test.ts` (new).
5. `web/src/features/issues/hooks.ts`: `useMainIssueCandidates(issue: Issue | undefined)` and `useMergeIssue()`. After a success: `setQueryData(['issues', main.id], main)`, then invalidate `['issues']` and `['dashboard']`. Test: `hooks.test.tsx`: order, the 1 km limit (the corners of the square are further away), the report itself, a refusal.
6. `web/src/test/mocks/handlers.ts`: `POST */issues/:id/merge` with a success. A refusal is up to each test.

## Do not
- Do not add a dialog, a button or a text for a person. W75 (#542) does.
- Do not work out a new count or heat in the portal. The answer holds them.
- Do not filter by type. A burst pipe may be reported as a pothole.
- Do not rank by how alike the texts are. That hint belongs to M11.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd web && pnpm lint && pnpm typecheck && pnpm test:run && pnpm build
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
