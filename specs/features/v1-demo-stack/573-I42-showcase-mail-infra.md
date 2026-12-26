---
issue: 573
story: I42
title: "The owner reads the showcase's account email on a phone"
platform: infra
status: completed
depends_on: [I41]
touches: [infrastructure/docker, scripts/console, infrastructure/docs, backend/src/main/resources/application-demo.yml]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [infrastructure/docker/docker-compose.yml, infrastructure/docs/demo-vpn.md, infrastructure/CLAUDE.md, backend/src/main/resources/application-demo.yml, scripts/dev-seed.py, scripts/console/showcase_mail.py, scripts/console/showcase.py, scripts/console/showcase_reset.py, scripts/console/config.py, scripts/console/server.py, scripts/console/README.md, scripts/tui/api.py, scripts/tui/app.py]
tests_added: [scripts/test-console.py, scripts/test-tui.py]
---

# I42 · The owner reads the showcase's account email on a phone (Infra)

Read `domain/README.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it; there is no infra implementer. The showcase sends its mail to the same Mailpit as development. That one listens on this machine only, has no password, and mixes the two.

## Outcome
During the demo, the owner opens a page on the phone and reads the mail that a new member got.

## Acceptance criteria
- [x] AC1 The showcase has a mail catcher of its own. No mail of development shows in it, and none of the showcase in the other.
- [x] AC2 Its page asks for a name and a password. Without a password file it does not start.
- [x] AC3 The page opens on a phone at the showcase's host (I41), on the port that `demo-vpn.md` names.
- [x] AC4 A reset of the showcase (I40, #571) empties it.
- [x] AC5 `scripts/dev-seed.py` still reads the temporary password when it seeds the showcase.

## Contract
None of the product API. Mailpit reads its users from `MP_UI_AUTH_FILE`. Its API then asks for the same password.

Decided while building, 2026-12-25: the page is on localhost only, also when it has a password, and a phone reaches it through the tunnel's door. The home network never sees it. Without the password file the container cannot start, which is stricter than the plan's "listens on this machine only".

## Steps
1. `infrastructure/docker/docker-compose.yml`: a service `mailpit-demo`, the image of `mailpit`, ports 1027 (SMTP, this machine only) and 8027.
2. The password file: `~/.config/munserv/mailpit-demo.auth`, mode 600, made by the console on the first start with a random password, and shown in the TUI beside the showcase's links. Never in a log.
3. `application-demo.yml`: the SMTP port 1027. `scripts/dev-seed.py`: `--mailpit-url` may hold a name and a password; `showcase.py` passes them in the environment, not on the command line.
4. The reset (I40) deletes all messages through Mailpit's API.
5. `demo-vpn.md` and `infrastructure/CLAUDE.md`: the port and where the password shows.
6. Tests in `scripts/test-console.py`: the file's mode, the command without a password in it, and the deletion in the reset.

## Do not
- Do not send real mail. The funded part of M5 has the production path.
- Do not put the password in the repository, in a command line or in a log.
- Do not move the mail of development.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
scripts/test-in-container.sh scripts/test-console.py
docker compose -f infrastructure/docker/docker-compose.yml config -q
python3 scripts/lint-handoffs.py --cards
```
The owner then walks exit M5-3 on a phone. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
