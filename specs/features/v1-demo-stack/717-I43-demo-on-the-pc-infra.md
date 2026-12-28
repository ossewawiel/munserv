---
issue: 717
story: I43
title: "The demo runs on the owner's Windows PC"
platform: infra
status: pending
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
files_changed: []
tests_added: []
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
- No user session of systemd in Ubuntu (`systemctl --user` says `offline`), so `munserv-console.service` cannot run there.

## Acceptance criteria
- [ ] AC1 The showcase builds, starts, seeds, resets and stops in Ubuntu from a checkout of its own, never from the factory's checkout.
- [ ] AC2 One command starts it and one stops it, without systemd. After the stop, no process and no container of the showcase is left.
- [ ] AC3 The tunnel's door reaches the showcase's site (4000), backend (8090) and mail page (8027) from its container, and the console (3999) stays out of reach.
- [ ] AC4 `demo-vpn.md` and `push.md` give the commands for the PC. Nothing in them names the laptop. The step to copy files between machines is gone.
- [ ] AC5 The guide says that the PC must be on and awake during a demo. Nothing changes the PC's sleep settings.
- [ ] AC6 A factory run and the showcase do not share a port, a database or a checkout.

## Contract
None of the product API. The showcase keeps its ports: 4000 site, 8090 backend, 8027 mail page. Its private name stays `showcase.munserv.internal`.

## Steps
1. Clone the repository to its own folder in Ubuntu and start the showcase by hand. Write down what fails.
2. Fix what fails in `scripts/console/`. Test each fix in `scripts/test-console.py`.
3. Check the door: `host.docker.internal` leads to Docker Desktop's idea of the host. Prove with `wget` from the door's container that it finds the ports that Ubuntu listens on.
4. Rewrite the two guides from what worked.

## Do not
- Do not open a port to the internet or on the router, and do not add a Windows firewall rule without the owner's word.
- Do not make a Cloudflare or a Firebase account. Only the owner can.
- Do not put a real resident's data in the showcase. The factory's agents share this machine.
- Do not start the showcase with Windows, and do not wake the PC.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
scripts/test-in-container.sh scripts/test-console.py
docker compose -f infrastructure/docker/docker-compose.yml config -q
python3 scripts/lint-handoffs.py --cards
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
