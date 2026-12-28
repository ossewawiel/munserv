---
issue: 717
story: I43
title: "The demo runs on the owner's Windows PC"
platform: infra
status: completed
depends_on: [I41, I42]
touches: [scripts/console, infrastructure/docker, infrastructure/docs, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: claude-session
created_at: "2026-12-28"
files_changed: [scripts/showcase.py, scripts/console/remote.py, scripts/console/server.py, scripts/console/services.py, scripts/console/showcase.py, scripts/console/ensure.py, scripts/console/project.yaml, scripts/tui/api.py, tui.sh, dashboard.sh, infrastructure/docker/docker-compose.yml, backend/src/main/resources/application-demo.yml, infrastructure/docs/demo-vpn.md, infrastructure/docs/push.md]
tests_added: [scripts/test-console.py, scripts/test-tui.py]
---

# I43 · The demo runs on the owner's Windows PC (Infra)

Read `domain/README.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it; there is no infra implementer. On 2026-12-28 the owner decided that the Windows PC hosts the demo, because the laptop is out of use. The showcase and its guides were written for a Linux machine.

## Outcome
The owner starts the showcase on the PC with one command, and a phone reaches it the way `demo-vpn.md` says.

## What the PC has (read on 2026-12-28)
- Windows 11 with WSL 2, Ubuntu, mirrored networking, 31 GB for WSL and 12 processors.
- Docker Desktop, whose `docker` and `docker compose` answer inside Ubuntu. Containers run in Docker Desktop's own machine, not in Ubuntu.
- Java 21 and the pinned Flutter in Ubuntu, and Android platform 37.
- A container on Docker Desktop that calls `host.docker.internal` reaches a Windows program that listens on `127.0.0.1` only, and that program sees the call as local (the reviewer of #718 tried it; a program in Ubuntu was not tried). The console lets local callers in without a token (`granted_by` in `scripts/console/remote.py`).
- No user session of systemd in Ubuntu (`systemctl --user` says `offline`), so `munserv-console.service` cannot run there.

## Acceptance criteria
- [x] AC1 The showcase builds, starts, seeds, resets and stops in Ubuntu from a checkout of its own, never from the factory's checkout.
- [x] AC2 One command starts it and one stops it, without systemd. Start also brings up `munserv-db-demo` and `munserv-photos` when they are down. Stop ends the showcase's processes, `munserv-db-demo`, `munserv-mail-demo`, `munserv-tunnel` and `munserv-tunnel-door`, and leaves the photo store, which development shares.
- [x] AC3 From the door's container, `showcase.munserv.internal` answers on 4000, 8090 and 8027 and refuses 3999. A container that calls `host.docker.internal:3999` gets nothing from the console without its token.
- [x] AC4 `demo-vpn.md`, `push.md` and `infrastructure/CLAUDE.md` give the commands for the PC. Nothing in them names the laptop. The step to copy files between machines is gone.
- [x] AC5 The guide says that the PC must be on and awake during a demo. Nothing changes the PC's sleep settings.
- [x] AC6 A factory run and the showcase do not share a port, a checkout or a database: the showcase has a database server of its own, and the factory's tests start theirs.

## Contract
None of the product API. The showcase keeps its ports: 4000 site, 8090 backend, 8027 mail page. Its private name stays `showcase.munserv.internal`.

Decided while building, 2026-12-28:
- The showcase gets its own database server, `showcase-db` on 5436. The PC holds an old development database (`munserv-db`, PostgreSQL 15) whose volume the current compose file would hand to PostgreSQL 18.
- The start command stays open instead of leaving processes behind, because nothing promises that WSL keeps running when its last window closes.
- On WSL a port with no listener lets a call time out. The console now checks its ports at the same time; one after another took 30 seconds.

Seen on the PC, 2026-12-28, while a factory run was busy:
- The first start built everything in 6 minutes. The reset took 82 seconds and the stop 6. After the stop only `munserv-photos` was left, also when the window closed in the middle of a build.
- From the door: 4000 and 8090 answer 200, 8027 answers 401, 3999 refuses. `host.docker.internal:3999` answers 403 without the token. Every port listens on 127.0.0.1 only.
- Not tried: the tunnel itself, and a phone. They need the owner's Cloudflare account.

## Steps
1. Clone the repository to its own folder in Ubuntu and start the showcase by hand. Write down what fails.
2. Fix what fails in `scripts/console/`. Test each fix in `scripts/test-console.py`.
3. Check the door. With `wget` from its container, prove that the name finds the ports that Ubuntu listens on.
   Then call `host.docker.internal:3999` from a container, with the console running. Write down whether it answers without a token. If it does, close that before the tunnel runs even once.
4. Rewrite the two guides and the card from what worked.

## Do not
- Do not open a port to the internet or on the router, and do not add a Windows firewall rule without the owner's word.
- Do not make a Cloudflare or a Firebase account. Only the owner can.
- Do not put a real resident's data in the showcase. The factory's agents share this machine.
- Do not start the tunnel before AC3 holds.
- Do not start the showcase with Windows, and do not wake the PC.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
TEST_APT=gh scripts/test-in-container.sh scripts/test-console.py
docker compose -f infrastructure/docker/docker-compose.yml config -q
python3 scripts/lint-handoffs.py --cards
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
