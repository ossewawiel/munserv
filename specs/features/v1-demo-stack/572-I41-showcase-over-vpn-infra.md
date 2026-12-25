---
issue: 572
story: I41
title: "The showcase answers over the VPN, and serves its own app"
platform: infra
status: completed
depends_on: []
touches: [scripts/console, infrastructure/docs, infrastructure/CLAUDE.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [infrastructure/docker/docker-compose.yml, infrastructure/docs/demo-vpn.md, infrastructure/CLAUDE.md, scripts/console/config.py, scripts/console/showcase.py, scripts/console/README.md, scripts/tui/app.py]
tests_added: [scripts/test-console.py]
---

# I41 · The showcase answers over the VPN, and serves its own app (Infra)

Read `domain/README.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it; there is no infra implementer. The host for the demo was decided on 2026-11-05: the laptop over Cloudflare Tunnel. The laptop's address changes and the project owns no domain, so the route is a private hostname. Cloudflare's docs (read 2026-12-25): such a route needs no domain, suits an address that changes, and the machine that runs `cloudflared` resolves the name.

## Outcome
A phone anywhere, enrolled by the owner, opens the showcase and installs an app that talks to it.

## Acceptance criteria
- [x] AC1 With a public host set, every link of the showcase, its CORS origins, its mail links and photo links use that name. Without it, all stay as today.
- [x] AC2 The showcase build also makes an APK for that host, with the demo accounts, and the showcase site serves it at `/munserv-demo.apk`.
- [x] AC3 `infrastructure/docs/demo-vpn.md` gives the owner every step in order: the Cloudflare account, the tunnel, the hostname route, who may enrol, and the phone. Commands for the laptop stand in one `bash` block.
- [x] AC4 The page says how to check it from the laptop, how to let a person out again, and how to turn the tunnel off.
- [x] AC5 No token, team name or person's address is in the repository.

## Contract
The name stands in a file of the owner's user, `~/.config/munserv/showcase-host` (`showcase.public_host_file` in `project.yaml` changes the path). The console reads it at each start and build, so its service needs no change. A file that holds anything but a host name is refused. Name: `showcase.munserv.internal`. ICANN keeps `.internal` for private use.

Decided while building, 2026-12-25:
- **The name leads to a door, not to the laptop.** With `cloudflared` on the host's network, an enrolled phone would reach every port, and the console gives its access token to whoever comes from localhost. `tunnel-door` passes on 4000 and 8090 only.
- **`cloudflared` runs in Docker**, so the owner needs no sudo, except for a firewall rule when ufw stops the door.
- **The APK is a debug build.** CI builds that one on every change and never builds a release; the release build is signed with the debug key today as well.

## Steps
1. `scripts/console/showcase.py`: one function `public_host()`; `backend_command`, `web_command` and `remote_block` use it. Tests in `scripts/test-console.py`: with and without the variable.
2. The APK: a step at the end of the build. `flutter build apk --release`, or `--debug` when the release build refuses plain HTTP; write down which, and why. Copy it to `web/dist/munserv-demo.apk`. A build without Flutter skips the step and says so in the log.
3. `infrastructure/docs/demo-vpn.md` (new). Read Cloudflare's current pages while you write, and put the date on it. The docs left these open on 2026-12-25, so try them first and write down what worked: a name from `/etc/hosts`, plain HTTP on the ports 4000 and 8090, and `cloudflared` as an ordinary user. Known already: the phone's app is the Cloudflare One Client (once WARP), version 2.4.2 or later; the Gateway proxy must be on for TCP; the free plan holds 50 people.
4. `infrastructure/CLAUDE.md`: one row and a link.

## Do not
- Do not open a port to the internet, and do not make a public hostname. The demo is private.
- Do not install anything with sudo. The owner runs that block.
- Do not route the whole home network. Only the showcase's name goes through the tunnel.
- Do not change how the app finds its server in production. The funded part of M5 does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
scripts/test-in-container.sh scripts/test-console.py
python3 scripts/lint-handoffs.py --cards
```
The owner then walks exit M5-1 on a phone. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
