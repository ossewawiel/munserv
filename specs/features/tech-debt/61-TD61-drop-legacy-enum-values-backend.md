---
issue: 61
story: TD61
title: "Database and API carry only the canonical issue types and member statuses"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/resources/db/migration, backend/src/main/kotlin/com/munserv/issues/api, specs/contracts, domain]
ui: false
user_facing: true
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-01"
files_changed: [backend/src/main/resources/db/migration/V039__drop_legacy_enum_values.sql, backend/src/main/kotlin/com/munserv/issues/api/IssueRequest.kt, backend/src/test/kotlin/com/munserv/issues/api/IssuesApiContractTest.kt, backend/src/test/kotlin/com/munserv/shared/persistence/DomainEnumSchemaTest.kt, specs/contracts/openapi.json, domain/issue-type.md, domain/member.md]
tests_added: [DomainEnumSchemaTest, IssuesApiContractTest road_damage]
---

# TD61 · Database and API carry only the canonical issue types and member statuses (Backend)

Read `domain/README.md`, `domain/issue-type.md` and `domain/member.md` first. This handoff is complete on its own. Title `fix(backend): drop graffiti, road_damage and legacy pending (#61)`; the PR body says `Plan step: none` and `Refs #61` (the mobile handoff closes it).

## Outcome
The database enums `issue_type` and `member_status` and the `createIssue` contract hold exactly the values of the Kotlin enums, so no client can be offered `graffiti`, `road_damage` or `pending`.

## Acceptance criteria
- [ ] AC1: Decide (ADR or note in domain file) whether `graffiti` and `road_damage` are real issue types; add to all platforms or remove from DB/mobile
- [ ] AC2: Legacy `pending` value in `member_status` DB enum cleaned up by migration if unused

Source of truth: the backend Kotlin enums (`IssueType`, `IssueState`, `MemberStatus`), mirrored in `domain/language.yaml`. Web, mobile and the database conform to them. Decided by the owner: neither `graffiti` nor `road_damage` is an issue type (a road defect is a `pothole`); legacy `pending` members become `pending_approval`. The web and mobile handoffs of #61 do the rest; `drift_issue: 61` stays in `domain/language.yaml` until the mobile handoff removes it.

## Visual (ui stories only)
None.

## Contract
`CreateIssueRequest.type` in `specs/contracts/openapi.json` today:
```json
"enum" : [ "pothole", "water_leak", "street_light", "traffic_light", "sewage_leak", "illegal_dumping", "road_damage", "other" ],
"pattern" : "^(pothole|water_leak|street_light|traffic_light|sewage_leak|illegal_dumping|road_damage|other)$",
```
After this story both lose `road_damage`; nothing else in the file changes. `POST /api/v1/issues` with `"type": "road_damage"` answers 400 `{ "error": { "code": "VALIDATION_ERROR", "message": "Invalid issue type", ... } }` (today it reaches `IssueType.fromString` and answers `Unknown issue type: road_damage`).

## Steps
1. `backend/src/main/resources/db/migration/V039__drop_legacy_enum_values.sql` (new; header like V038, rollback comment pointing at the V028 pattern). Check V038 is still the highest number; if not, take the next. Postgres cannot drop an enum value, so use the create-new / alter-column-using / drop-old / rename sequence (`database/CLAUDE.md`, Migrations; V028):
   - A `DO $$ ... $$` block that `RAISE EXCEPTION`s when `SELECT 1 FROM issues WHERE type = 'graffiti'` finds a row. Chosen: fail loudly, never remap silently; an operator reclassifies by hand first. Keep the words `DROP TYPE` out of the message (the domain validator parses migrations).
   - `UPDATE members SET status = 'pending_approval' WHERE status = 'pending';`
   - `CREATE TYPE issue_type_new AS ENUM ('pothole', 'water_leak', 'sewage_leak', 'traffic_light', 'street_light', 'illegal_dumping', 'other');` then `ALTER TABLE issues ALTER COLUMN type TYPE issue_type_new USING type::text::issue_type_new;`, `DROP TYPE issue_type;`, `ALTER TYPE issue_type_new RENAME TO issue_type;`
   - Same for `member_status_new` (`'pending_approval', 'active', 'suspended', 'deleted'`) on `members.status`, with `ALTER COLUMN status DROP DEFAULT` before the type change and `SET DEFAULT 'active'` after it (the old default cannot be cast).
   Test: step 2.
2. `backend/src/test/kotlin/com/munserv/shared/persistence/DomainEnumSchemaTest.kt` (new; `@DataJpaTest` annotations as `issues/repository/IssueStateHistoryRepositoryTest.kt`, inject `JdbcTemplate`). `should match IssueType when reading issue_type enum` (`SELECT unnest(enum_range(NULL::issue_type))::text` equals `IssueType.entries.map { it.toApiString() }` in any order); `should hold the four member statuses when reading member_status enum`; `should keep active as the members status default` (`information_schema.columns.column_default` contains `active`).
3. `backend/src/main/kotlin/com/munserv/issues/api/IssueRequest.kt`: remove `road_damage` from the `@Pattern` regexp and from `allowableValues` of `CreateIssueRequest.type`. Test: `backend/src/test/kotlin/com/munserv/issues/api/IssuesApiContractTest.kt`, nested `CreateIssue`: `POST api-v1-issues should return 400 Invalid issue type for road_damage` (copy the `invalid_type` test, assert `jsonPath("$.error.message") { value("Invalid issue type") }`).
4. `specs/contracts/openapi.json`: regenerate, never edit by hand: `./gradlew test --tests '*OpenApiContractTest*'` (fails once and rewrites the file), check the diff is only the two `road_damage` removals, run it again until it passes.
5. `domain/issue-type.md`: replace the "Known drift" paragraph with "Not issue types (#61, decided 2026-12-01): `graffiti` and `road_damage`. A road defect is a `pothole`; graffiti is out of scope. V039 removed `graffiti` from the database and the API stopped accepting `road_damage`." Add "#61 (graffiti and road_damage removed)" under Decided by. In `domain/member.md` add "V039 moved legacy `pending` rows to `pending_approval` and removed the value." under Decided by. Test: `python3 scripts/validate-domain-language.py` shows no `database enum` warning for `issue_type` or `member_status`.

## Do not
- Do not edit merged migrations (V002, V011, V028) or remap `graffiti` to `other` in V039.
- Do not change `UpdateIssueStateRequest`: `closed` is set by the verification flow, not by the state PATCH.
- Do not touch `domain/language.yaml` (`drift_issue` goes in the mobile story), web, mobile, or `.claude/`.
- Do not add `road_damage` or `graffiti` to `IssueType`.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/validate-domain-language.py
test -z "$(grep -n road_damage specs/contracts/openapi.json backend/src/main/kotlin -r)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The API refuses road damage as an issue type
  as: member
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  probe:
    method: POST
    path: /api/v1/issues
    body: {type: road_damage, sectorId: 550e8400-e29b-41d4-a716-446655440001, latitude: -26.135, longitude: 27.98}
    expect_status: 400
    expect_body: Invalid issue type
  steps:
    - Press Authorize and paste the member's access token.
    - "Open createIssue, press Try it out and send: {\"type\": \"road_damage\", \"sectorId\": \"550e8400-e29b-41d4-a716-446655440001\", \"latitude\": -26.135, \"longitude\": 27.98}"
  expect: The answer is 400 with the message Invalid issue type.
  covers: [AC1]
- id: E2
  title: The documented issue types no longer list road damage
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Issues/createIssue
  steps:
    - Open createIssue and switch the request body to Schema.
    - Read the allowed values of type.
  expect: The values are pothole, water_leak, street_light, traffic_light, sewage_leak, illegal_dumping and other.
  covers: [AC1]
- id: E3
  title: The database holds only the canonical values
  as: none
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html
  steps:
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"SELECT enum_range(NULL::issue_type), enum_range(NULL::member_status)\"`"
    - "`psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev -c \"SELECT status, count(*) FROM members GROUP BY status\"`"
  expect: Neither list contains graffiti or pending, and no member has the status pending.
  covers: [AC1, AC2]
```
