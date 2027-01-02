# Infrastructure card

## Local services
`infrastructure/docker/docker-compose.yml` runs the local dependencies:

| Service | Image | Host port | Notes |
|---|---|---|---|
| PostgreSQL + PostGIS | `postgis/postgis:18-3.6` | 5435 | Volume mounted at `/var/lib/postgresql` as the 18 image requires |
| Mailpit | `axllent/mailpit:v1.35.1` | 1026 SMTP, 8026 UI | Catches all mail from a backend run with `SPRING_PROFILES_ACTIVE=local,mailpit` (`application-mailpit.yml`); localhost only |
| Photo store | `versity/versitygw:v1.9.0` | 9010 | S3 store for photos; localhost only. A folder under `/data` is a bucket: `munserv-dev`, and `munserv-demo` for the showcase. It starts with the photos of `backend/uploads` |
| OpenTelemetry collector | `otel/opentelemetry-collector-contrib:0.141.0` | 4318 (OTLP/HTTP) | Profile `telemetry`; localhost only; writes `infrastructure/telemetry/data/metrics.jsonl` and `logs.jsonl` (gitignored); see Cost meter below |

Ports 1025, 5432, 5433, 5434, 6379 and 8025 belong to other projects on the dev machine; do not reuse them. `python3 scripts/dev-seed.py` adds the accounts Flyway does not seed (a second member, a ground admin, a pending verification) through the API; it needs the mailpit profile. The accounts are listed in `scripts/console/accounts.yaml`.

Read Mailpit through its API, or open its page on the PC:
```bash
# Subject, recipient and time of the ten newest mails
curl -s 'localhost:8026/api/v1/messages?limit=10' | python3 -c 'import json,sys; [print(m["Created"][:19], m["To"][0]["Address"], "|", m["Subject"]) for m in json.load(sys.stdin)["messages"]]'
# Text of the newest mail to one address
curl -s "localhost:8026/api/v1/message/$(curl -s 'localhost:8026/api/v1/search?query=to:thandi.nkosi@example.com' | python3 -c 'import json,sys; print(json.load(sys.stdin)["messages"][0]["ID"])')" | python3 -c 'import json,sys; print(json.load(sys.stdin)["Text"])'
```

```bash
cd infrastructure/docker
docker compose up -d                              # start
docker compose down                               # stop
docker compose down -v && docker compose up -d    # reset (destroys data)
psql postgresql://munserv:munserv_dev@localhost:5435/munserv_dev
```
Backend tests do not use this database; they start their own PostGIS container through Testcontainers.

## Port allocations
| Service | Port |
|---|---|
| PostgreSQL (host, maps to 5432) | 5435 |
| Mailpit SMTP / UI; stand-in for the AI service (`scripts/fake-ai.py`, [`ai.md`](ai.md)) | 1026 / 8026; 8097 |
| Photo store (S3) | 9010 |
| Backend API | 8080 |
| Mock API | 3001 |
| Web dev server | 3000 |
| Factory console | 3999 |
| Showcase backend (`demo` profile, own database `munserv_demo`) / web (`vite preview`) / mail (`mailpit-demo`, SMTP 1027) / database (`showcase-db`) | 8090 / 4000 / 8027 / 5436 |

Remote eyeball exposes web 3000, backend 8080 and the console 3999 to the LAN; every port in `docker-compose.yml` is published on 127.0.0.1, because Docker goes around the firewall of a Linux machine.

## Throwaway copy and remote eyeball
`scripts/try-copy.sh up` builds the checkout and starts a copy with its own database (55435), mail (18026), photo store (19010), backend (18080) and portal (13000), all on 127.0.0.1, seeded. `down` throws it away. The `try-a-change` skill uses it after every merge. Remote eyeball is for a person who wants to click through a PR from another machine; no rule asks for it. `scripts/eyeball-up.sh <pr>` starts the console for that check in a systemd user unit of its own, `munserv-eyeball`, so it outlives the factory run that asked for it. The console and what it started end about two minutes after every check is submitted, or after `remote.close_after_hours` (`scripts/console/project.yaml`); by hand: `systemctl --user stop munserv-eyeball`. Nothing has to be installed; `scripts/install-console-service.sh` is only for a console that is always on. The firewall rule is opened once by a person: the console prints the exact command (`sudo ufw allow from <subnet> to any port 3000,3999,8080 proto tcp`). Design and risks: `specs/architecture/decisions/007-remote-eyeball.md`; usage: `scripts/console/README.md`.

## Showcase stack
A second, independent run of `origin/master` for demos, beside the dev stack. It lives in a detached git worktree at `../munserv-demo` that only ever follows `origin/master`; the database `munserv_demo` lives in a PostGIS container of its own, `munserv-db-demo` on 5436; photos go to the bucket `munserv-demo`; the backend runs as `java -jar` from `bootJar` under `SPRING_PROFILES_ACTIVE=local,mailpit,demo` on 8090 (`application-demo.yml` sets the port, the datasource and the mail port only); the web build is served by `vite preview` on 4000 and proxies `/api` to 8090. Code: `scripts/console/showcase.py`. The owner's Linux PC hosts the demo. It runs there from a checkout of its own, `~/Work/munserv-showcase`, never from the factory's: `scripts/showcase.py start [--update] [--phones]` runs all of it in one terminal, and Ctrl-C or `scripts/showcase.py stop` ends it. In the TUI (`./tui.sh`): `u` update from master, `b` build (the build log opens in the log pane), `d` start, `e` stop, `z` twice (or `python3 scripts/showcase-reset.py`) back to invented data. The first start runs `scripts/dev-seed.py --base-url http://localhost:8090`. The TUI prints the firewall command for 4000 and 8090. A phone outside the home comes in through the `tunnel` profile of docker compose, under the name in `~/.config/munserv/showcase-host`; the build then also puts an app for that name on the site, at `/munserv-demo.apk`. The showcase's mail has a page of its own with a password, which the console makes and the TUI shows. `tunnel-door` passes on 4000, 8090 and 8027 only, and must stay between the tunnel and this machine, because on Linux the console trusts localhost: `docs/demo-vpn.md`. On WSL it does not: Docker Desktop hands a container's call to `host.docker.internal` over as 127.0.0.1, so there every caller needs the token, and the console and the showcase listen on 127.0.0.1 only. On Linux `tunnel-relay` hands the door's calls to the showcase on 127.0.0.1, for the tunnel's network only. Update does not restart anything; build, then stop and start, to show new code.

## Environment variables (backend)
| Variable | Purpose | Default |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Datasource | `jdbc:postgresql://localhost:5435/munserv_dev`, `munserv`, `munserv_dev` |
| `JWT_SECRET` | Token signing | development value in the local profile; outside it the app does not start without one (32 bytes or more) |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Browser origins allowed to call /api/** (comma-separated Spring patterns, e.g. https://portal.example.org) | empty: no cross-origin calls; local profile allows localhost and 127.0.0.1; the console adds the LAN host |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `EMAIL_FROM`, `EMAIL_OVERRIDE_RECIPIENT` | Mail | localhost:587; override redirects all mail in dev/test |
| `BOOTSTRAP_SUPER_USER_ENABLED`, `SUPER_USER_EMAIL`, `SUPER_USER_PASSWORD` | Bootstrap (see `domain/bootstrap.md`) | disabled |
| `PUBLIC_BASE_URL` | What photo links start with (from #408) | `http://localhost:<server port>`; the console sets the LAN address |
| `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_PATH_STYLE` | Photo store, any S3 host; the backend does not create the bucket | the local photo store, bucket `munserv-dev` (`munserv-demo` under the `demo` profile) |
| `ADMIN_PORTAL_URL`, `APP_DOWNLOAD_URL`, `APP_NAME`; `FCM_SERVICE_ACCOUNT_FILE` | Links in emails; the path of the push key, see `docs/push.md` | localhost:3000; no push |
| `MUNSERV_AUTH_LIMIT_*` | Limits of `/api/v1/auth`: `REQUESTS_PER_ADDRESS`, `ADDRESS_WINDOW`, `FAILURES_PER_ACCOUNT`, `ACCOUNT_WINDOW` | 60 in 1m from one address, 5 failures in 15m per account; local profile 600 from one address |
| `PRIVACY_NOTICE_LOCATION` | A pod's privacy notice: a folder with `version.txt`, `en.txt`, `af.txt`, `zu.txt`, as `file:/path/` (see `domain/privacy-notice.md`) | the placeholder in the jar |
| `SERVER_FORWARD_HEADERS_STRATEGY` | Set it to `native` behind a proxy; without it every caller has the proxy's address and shares one limit | unset |

## CI
`.github/workflows/ci.yml`: `domain` (language validation), `backend`, `web`, `mobile`, each path-filtered, plus the `CI status` aggregate that branch protection requires. Other workflows: `standards-check` (advisory), `validate-specs` (weekly), `generate-changelog` (on tags). The `domain` job's script tests need Linux (`flock`, `jq`, `python3`). On the Windows checkout, run each one you touched with `scripts/test-in-container.sh <test script>`, for example `scripts/test-in-container.sh scripts/test-factory-tick.py`, before you push. It needs Docker and takes one to two minutes per script. It ships the working tree, uncommitted edits included, into a `python:3.12-slim` container and exits with the test's code. `scripts/test-tui.py` needs `TEST_PIP="textual==8.2.8"`. A guard, gate or check you add or change (`.claude/hooks/`, `scripts/check-*.py`, `scripts/factory-tick.sh`) refuses on every path it cannot judge: a missing tool, a call that can outlast the hook timeout (wrap it in `timeout`), empty or malformed input, and a value the consuming tool's own parser rejects (copy its rule exactly). Each of those paths gets a test case.

## MCP servers
Servers live in `.mcp.json`; plugins in `enabledPlugins` of `.claude/settings.json`. Export `MUNSERV_DB_URL` before you start Claude Code. Per-server notes (postgres, playwright, typescript-lsp, dart-flutter): `infrastructure/docs/mcp-servers.md`.

## Mock API
`infrastructure/mock-api` (Express) on port 3001 for mobile UI work without the backend: `npm start`, then `flutter run --dart-define=API_PORT=3001`.

## Deployment
Not set up yet. `specs/requirements/v1.md` (Decisions, M5) names the hosts for the demo and the pilot. Every outside service that gets personal data has a row in `specs/privacy/processors.md`; a new one adds its row in the same PR. The AI service's variables: `infrastructure/ai.md`. A data breach: `specs/privacy/breach-procedure.md`. After any restore: `specs/privacy/restore-procedure.md`.

## Cost meter (telemetry profile)
Start it with `docker compose --profile telemetry up -d otel-collector` in `infrastructure/docker`. The console's Cost section reads its output. Setup, env variables and verified facts: `infrastructure/docs/cost-meter.md`.
