---
issue: 553
story: B112
title: "The pod remembers from when to when members had each status"
platform: backend
status: pending
depends_on: []
touches: [backend/src/main/resources/db/migration, backend/src/test/kotlin/com/munserv/auth, backend/src/test/kotlin/com/munserv/privacy, domain]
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

# B112 · The pod remembers from when to when members had each status (Backend)

Read `domain/README.md`, `domain/member.md` and `domain/personal-data.md` first. This handoff is complete on its own.

`members.status` holds only today's status. The history can start only when this is on master, so each month of waiting is a month that the report leaves blank. That is why this story waits for nothing.

Several services write the status (`RegistrationService`, `AuthService`), more will come (#452, #499), and the seeds write it in SQL. A database trigger sees them all. The repository has one already: `update_updated_at_column` in V003.

## Outcome
Every status that a member gets from now on is on record, and the record forgets the person when the pod must.

## Acceptance criteria
- [ ] AC1 From the migration on, each member who is not `deleted` has exactly one open row with the status of today. The rows that the migration writes are marked as opening rows.
- [ ] AC2 Whoever changes a status, a service or SQL, the open row ends and a new one begins at the same moment. Saving a member without a new status writes nothing.
- [ ] AC3 The row in which a member becomes `active` for the first time is marked as joining. A reinstated member does not join again.
- [ ] AC4 When a member becomes `deleted`, or the row of a rejected registration is deleted, the open row ends and none of their rows points to them any more. The rows stay, with their sector.
- [ ] AC5 The pod knows the moment at which the record began. Nothing is made up for the time before.

## Contract
No API change. The table, in a migration with the next free number on master:
| Column | Type |
|---|---|
| `id` | `UUID`, primary key, `gen_random_uuid()` |
| `member_id` | `UUID NULL REFERENCES members(id) ON DELETE SET NULL` |
| `sector_id` | `UUID NOT NULL REFERENCES sectors(id) ON DELETE CASCADE` |
| `status` | `member_status NOT NULL` |
| `from_at`, `to_at` | `TIMESTAMPTZ`, `to_at` null while the status lasts |
| `is_opening`, `is_join` | `BOOLEAN NOT NULL DEFAULT FALSE` |

And `pods.member_history_since TIMESTAMPTZ NOT NULL DEFAULT NOW()`.

## Steps
Write step 1 first and see it fail.
1. `backend/src/test/kotlin/com/munserv/auth/repository/MemberStatusHistoryTest.kt` (new, with the real database; class annotations of `AdminManagementWardScopeTest`). Read the rows with JDBC:
   - AC2 and AC3 through `RegistrationService`: register, approve; then suspend and reinstate through `Member.withStatus` and the repository; and once with a plain `UPDATE`. A changed address writes no row.
   - AC4: a rejected registration, and an `UPDATE` to `deleted`.
   - AC1 and AC5 with a database of its own: run Flyway up to the version before, insert one member of each status, run the rest. Four members give three rows, all opening ones, none of them joining.
2. `backend/src/main/resources/db/migration/V<next>__create_member_status_history.sql` (new): the table; one partial unique index on `member_id WHERE to_at IS NULL`; an index on `(sector_id, status, from_at)`; the column of `pods`; the opening rows; one trigger function with three triggers. The comments say why a trigger, and give the rollback.
   - After an insert: a new row, joining when the status is `active`.
   - After an update of `status`, only when it differs (`IS DISTINCT FROM`): end the open row. For `deleted`, also set `member_id` to null in all rows of the member, and write no new row. Else a new row, joining when it goes from `pending_approval` to `active`.
   - Before a delete: end the open row, and set `member_id` to null.
3. When `backend/src/test/kotlin/com/munserv/privacy/PersonalDataRulesTest.kt` (#452) is on master, add the new reference: erasure takes the link away through the trigger; export comes with B113 (#554). When it is not, say so in the summary; #452 then adds the line.
4. `domain/member.md`: the name of the table, and take B112 out of the sentence. `database/CLAUDE.md` when it lists tables.

## Do not
- Do not write the history in Kotlin as well. Two writers make double rows.
- Do not guess earlier months from `created_at` or `updated_at`.
- Do not store who changed the status, or why. The audit log and the email do that.
- Do not write a row with the status `deleted`. It would say that somebody left, and no figure needs it.
- Do not add a route. B114 (#555) reads the table.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && git diff --exit-code specs/contracts/openapi.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
