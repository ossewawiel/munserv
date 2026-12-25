---
issue: 571
story: I40
title: "One command puts the showcase back to invented data"
platform: infra
status: completed
depends_on: []
touches: [scripts/console, scripts/tui, scripts/showcase-reset.py, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [scripts/console/showcase_reset.py, scripts/console/showcase.py, scripts/console/server.py, scripts/console/config.py, scripts/console/project.yaml, scripts/console/services.yaml, scripts/tui/api.py, scripts/tui/app.py, scripts/showcase-reset.py]
tests_added: [scripts/test-console.py, scripts/test-tui.py]
---

# I40 · One command puts the showcase back to invented data (Infra)

Read `domain/README.md`, `domain/demo-account.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it; there is no infra implementer. A demo leaves reports, photos and accounts behind, and a viewer may register with a real address. Today nothing removes them.

## Outcome
After a demo, one command makes the showcase as it was on its first day, and says so only after it has looked.

## Acceptance criteria
- [ ] AC1 (built and tested in parts; the whole run waits for the laptop) `python3 scripts/showcase-reset.py` on the laptop, and a key in the TUI pressed twice, stop the showcase, empty its database and its photo bucket, start it and seed it.
- [x] AC2 Before it reports success, it reads every email address in the showcase database. It fails and names the number of addresses when one is outside the invented domains.
- [x] AC3 The reset touches the database and the bucket of the showcase only. It refuses to run when the settings name the development database or bucket.
- [x] AC4 A step that fails ends the reset with the step's name, and the next reset starts again from the beginning.
- [x] AC5 The people check runs on its own too, without changing anything.

## Contract
None of the product API. The console gets `POST /api/showcase/reset` and `POST /api/showcase/check`; both answer `{"ok": true, "job": ...}` like the build.

Invented domains: `example.com` and all below it, `munserv.local`, and `pending-migration.local`. RFC 2606 and RFC 6762 keep the first two away from real people; the third comes from a migration.

## Steps
1. `scripts/console/showcase_reset.py` (new): the SQL to drop and create the database (`DROP DATABASE IF EXISTS ... WITH (FORCE)`), a query over every email column that the database has, `is_invented(address)`, and the job. It uses the same `psql` invocation as `showcase.py`.
2. The bucket: empty `munserv-demo` and put the seed photos back, inside the container `munserv-photos`, with the copy line that `docker-compose.yml` has.
3. `scripts/console/server.py`, `scripts/tui/api.py`, `scripts/tui/app.py`: the two routes, and the key. A single press asks for the second one, as Submit on the Eyeball screen does.
4. `scripts/showcase-reset.py` (new): calls the console on this machine, waits for the job and exits with its result. `--check` runs only the check.
5. Tests in `scripts/test-console.py` and `scripts/test-tui.py`: the guard of AC3, the domains (`a@example.com.evil.org` and `a@notexample.com` are not invented), a failing step, and the order of the steps.
6. `infrastructure/CLAUDE.md`, the showcase paragraph: one sentence. The card holds at most 80 lines.

## Do not
- Do not touch `munserv_dev`, its bucket, or `docker compose down -v`.
- Do not print an address that the check finds. A log is no place for it; a number is enough.
- Do not write rows with SQL. `scripts/dev-seed.py` makes the demo data through the API.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
scripts/test-in-container.sh scripts/test-console.py
TEST_PIP="textual==8.2.8" scripts/test-in-container.sh scripts/test-tui.py
python3 scripts/lint-handoffs.py --cards
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
