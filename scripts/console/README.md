# Factory console

A portable local dashboard over a factory's checkouts, dev services, knowledge base, GitHub state
and the eyeball flow. No build step, no CDN: Python 3 stdlib + PyYAML on the server, vanilla ES
modules on the client.

Run it with `./dashboard.sh` from the repo root, or directly with
`python3 -m scripts.console [--port 3999] [--checkout DIR]`.

## Sections

Cost (Claude Code spend and tokens per day, agent, model and story, read from the OTLP metrics the telemetry collector writes; see `infrastructure/CLAUDE.md`).

Overview (Inbox of everything waiting on a human, milestones, PR pipeline, eyeball-filed issues, quick links), Knowledge (domain language,
requirements, ADRs), Design (canvases, component registry, colour tokens), Eyeball (candidates,
guided checkout/prepare/start/test/submit, services, checklist), Release (latest tag, commits,
changelog, master CI, release checklist).

## Inbox

The top of Overview lists every item waiting on a human, oldest first, with its age: `status:triage`
issues (story awaiting approval), pending UI handoffs with a canvas and `design_approved: false`,
PRs with a reviewer `APPROVE` and no eyeball label (with the web, Swagger and console links and the
`scripts/eyeball-up.sh <pr>` command), PRs labelled `eyeball:pass`, and `status:blocked` issues with
the last comment as the reason. `python3 -m scripts.console inbox [--json]` prints the same list.

`python3 -m scripts.console inbox --publish` writes it into the pinned issue "Waiting on you"
(created and pinned on first use). `scripts/factory-tick.sh` runs it on every exit; set
`INBOX_UPDATE=0` in `tick.env` to stop that. An issue edit sends no notification, so the command also
posts a comment that mentions the repo owner whenever items have arrived since the last run.
GitHub does not notify an account about its own comments: if the tick runs under your own `gh`
login, put another account's `GH_TOKEN` in `tick.env` for the phone notification to fire. The
issue is public, so its links carry no console access token.

## Installing into another repository

1. Copy `dashboard.sh` and `scripts/console/` (this directory) into the new repo.
2. Write `scripts/console/project.yaml` for that repo -- see the key reference below. Every key is
   optional; a missing file or a disabled section renders an empty state, never an error.
3. Write `scripts/console/services.yaml`, `accounts.yaml` and `smoke.yaml` for that repo's own dev
   services, test accounts and baseline smoke checklist (shapes below).
4. Handoffs need an `## Eyeball` section (a fenced ```yaml block, a list of `{id, title, ...}`
   checks) for the Eyeball section to build a checklist from them.
5. `python3 scripts/test-console.py`.

### `project.yaml` keys

| Key | Default | Meaning |
|---|---|---|
| `name` | the repo directory's name | Used to name the default checkout directory and shown in the top bar. |
| `port` | `3999` | Default `--port`. |
| `accent` | `#2f6fed` | The app's one accent colour. |
| `checkout_dir` | `<name>-console` | Directory name (a sibling of the repo) for the working copy under test. |
| `handoff_glob` | `specs/features` | Path `git ls-tree` searches for handoffs. |
| `story_label_prefix` | `story:` | The PR label prefix naming the story a PR implements. |
| `eyeball_merged_days` | `14` | How many days a merged PR stays in the Eyeball list when its handoff is `ui` or `user_facing` and it has no `eyeball:*` label. |
| `domain_language` | `domain/language.yaml` | Path to the domain-language YAML mirror. |
| `requirements_dir` | `specs/requirements` | Directory of requirements markdown files. |
| `adr_dir` | `specs/architecture/decisions` | Directory of ADR markdown files. |
| `registry_dir` | `design/registry` | Directory of component-registry markdown files. |
| `canvases_dir` | `design/canvases` | Directory of `<feature>/canvas.json` design canvases. |
| `tokens` | `design/tokens/color.tokens.json` | Path to a DTCG colour tokens file. |
| `telemetry_dir` | `infrastructure/telemetry/data` | Directory holding the collector's `metrics.jsonl`, read by the Cost section. |
| `changelog` | `CHANGELOG.md` | Path to the changelog. |
| `remote` | disabled | Remote eyeball (see below): `enabled`, `bind` (default `0.0.0.0`), `token_file` (default `$XDG_STATE_HOME/<name>-console/token`, i.e. `~/.local/state/<name>-console/token`), `ports` (`web`, `backend`, `console` -- exposed to the LAN and named in the firewall command), `swagger_path` (default `/swagger-ui.html`), `ensure_services` (default `[db, photo-store, backend, web]`, started in that order). `--remote` / `--local` override `enabled`. |
| `showcase` | see below | Showcase stack (`checkout_dir`, `database`, `backend_port`, `web_port`, `db_host`, `db_port`, `db_user`, `db_password`, `public_host_file`, `mail_auth_file`). The ports must match the `demo-*` entries in `services.yaml`. |
| `links` | `{}` | Name -> URL quick links shown on Overview. |
| `sections` | all enabled | `{overview: true, knowledge: true, design: true, eyeball: true, release: true, cost: true}` -- set any to `false` to hide it. |
| `repo` | detected via `gh repo view` | `owner/name` passed to every `gh --repo`; set only if detection is wrong. |
| `local_files` | `[mise.local.toml, .tool-versions, .mise.toml, backend/src/main/resources/application-local.yml, web/.env, mobile/android/app/google-services.json]` | Paths (relative to the repo root) of untracked, machine-local config copied from the main repo into the checkout -- see "Local-only config" below. |

### `services.yaml` shape

One entry per service: `cwd` (relative to the checkout), `start` (shell command), `health` (a URL
or `tcp:<port>`), `url`/`notes` for display, `manual: true` to list without starting. Optional
`prepare`: `marker` (a path, relative to `cwd`, whose absence means prepare is needed),
`newer_than` (a second path that, when newer than `marker`, also means prepare is needed),
`command` (the install command), `copy` (a list of `{src, dest}` files copied from the repo root
into the checkout when `dest` is missing). See the MunServ `services.yaml` for a worked example
covering an npm/pnpm install, a Flutter `pub get`, and copying a local config file.

`start`, `url` and `notes` accept placeholders: `{bind}` (`0.0.0.0` in remote mode, else
`localhost`), `{host}` (the LAN address in remote mode, else `localhost`), `{hostname}` and
`{api_base}` (empty in remote mode, so the web client calls its own origin; the backend's localhost
URL otherwise). `health` always probes localhost. `detached: true` marks a service whose start
command exits at once (`docker compose up -d`); `start_timeout` is the seconds `ensure` waits for
it to turn healthy.

### `accounts.yaml` and `smoke.yaml`

Same shapes the eyeball dashboard used: `accounts.yaml` is free-form, keyed by the `as` field a
check names; `smoke.yaml` is a list of checks in the same shape as a handoff's `Eyeball` block.

### Auto checks

A check with `auto: true` in a handoff's Eyeball block is run by `autocheck.py` before a tester opens
the PR: `ensure` (and so `scripts/eyeball-up.sh`) runs them once the services are up, and the
Eyeball section has a "Run auto checks" button. Each is pre-ticked Pass or Fail with its evidence (the
requests and responses, or a screenshot) in `<checkout>/.console/results/<candidate>.json`; the
tester can still flip the tick. A check has a `probe` (HTTP requests as the `as` account, no
screen) or a `page` (headless Chromium opens `url` as that account, asserts `page.expect_text`,
saves a screenshot). Both go to the public host, `remote.host()`, not `localhost`. Fields are in the
handoff template. Page checks need Playwright in `web/node_modules` (`pnpm install`).

### Local-only config

A fresh checkout is a real `git worktree`, so it has everything git tracks -- but nothing a
tester's own working copy keeps locally and gitignored: a tool-version pin
(`mise.local.toml`/`.tool-versions`/`.mise.toml`) or a local override file
(`application-local.yml`, `web/.env`). Without one of these, a step as ordinary as `flutter pub
get` can fail with `mise ERROR No version is set for shim: flutter` in a checkout that otherwise
looks identical to the tester's own. `project.yaml`'s `local_files` lists what to copy in (see the
key table above); on every checkout create/switch, and again before every Prepare/Start (including
the mobile install/run jobs below), the console copies each listed file from the repo root into the
checkout when the repo has it, the checkout doesn't yet, and git does not track it -- never
overwriting an existing copy, never touching a file git tracks. What has been copied into a given
checkout is shown under the checkout chip on the Eyeball page ("Copied mise.local.toml,
application-local.yml from the main checkout").

### Testing on a phone

The Eyeball page's Services panel has a **Phone** card for putting the latest mobile build on a
connected phone -- the emulator's `10.0.2.2` route to the host does not exist outside the emulator,
so a phone needs this machine's own LAN address instead. The card shows that address (the first
non-loopback IPv4 the console can find), the list of `adb`-visible devices (refreshed every 10s, or
on demand with Refresh), and, per device, **Install latest** (a background job: `flutter pub get`
if needed, then `flutter build apk --debug` with `--dart-define=API_HOST=<lan ip>
--dart-define=API_PORT=<mobile.api_port>`, then `adb install -r`) and **Run** (starts `flutter run
-d <device>` with the same `--dart-define`s as a tracked process, tailable and stoppable exactly
like any other service's log). No device connected shows the exact USB/wireless-debugging steps to
connect one, plus a reminder that the emulator still works with no setup at all. `mobile.py`'s
`emulator_host`/`api_port` come from `services.yaml`'s `mobile` entry, matching
`mobile/lib/shared/providers/dio_provider.dart`'s `--dart-define=API_HOST`/`API_PORT` contract.

### Remote eyeball

With `remote.enabled` the console listens on `remote.bind` and the services bind the LAN, so a
tester on another machine can open the links while everything runs on this one. Requests from
loopback need no token; every other request (static files and API) needs the access token, sent as
the `console_token` cookie, a `?token=` query (a GET with a valid one sets the cookie and redirects
to the same path without it) or an `X-Console-Token` header, else 403. The token is created on first
start in `remote.token_file` (mode 0600) and never changes, so a bookmark keeps working. The web
client calls `/api/v1` on its own origin and the Vite proxy forwards it to the backend; handoff
`localhost` URLs are shown with the machine's address on the Eyeball page, handoffs are not edited.
On WSL a container's call arrives from 127.0.0.1 too, so there loopback needs the token as well, in both
modes, and local mode is the default. The TUI and `scripts/showcase.py` read the token file; a browser
uses the link that the console prints.
Security trade-offs: `specs/architecture/decisions/007-remote-eyeball.md`.

`scripts/eyeball-up.sh` starts a console when none runs, in the systemd user unit `munserv-eyeball`
(without systemd, as a detached process). That console is there for the check only. `closing.py` stops
what `ensure` started once every check of the PR has a submitted result, after two minutes to read it,
or after `remote.close_after_hours` (12) without one; then the console ends too. A submit that leaves a
check open closes nothing. What was up before `ensure` stays up, and so does the showcase: while it
runs from this console the console stays, and its photo store is left alone. In a console that a person
opened, `ensure` closes its services in the same way and the console stays.

First-time setup, once:
1. `loginctl enable-linger $USER`, when the services must stay up after you log out.
2. Run the firewall command shown in the Eyeball page's Remote access panel (or printed by
   `eyeball-up.sh`), e.g. `sudo ufw allow from <subnet> to any port 3000,3999,8080 proto tcp`. The
   console cannot test it from this machine; open the Web link from another machine to confirm.
3. Bookmark the console link with the token (the Console line of `eyeball-up.sh`).

`scripts/install-console-service.sh` is for someone who wants the console on all the time: it installs
`munserv-console`, which starts at every login and never ends by itself.

Per PR, after review: `scripts/eyeball-up.sh <pr>` (or `python3 -m scripts.console ensure <pr>`
with the console running). It checks out the PR head, runs Prepare when needed, and starts db,
backend and web. A service restarts only when its process exited, the checkout HEAD differs from the
one recorded in `<checkout>/.console/running-sha` when it started, or it is unhealthy; a re-run with
nothing changed restarts nothing. It prints the Web, Swagger and Console links, the accounts the
PR's checks log in as, the latest OTP and the firewall command. A service that does not turn healthy
in `start_timeout` fails the run with its last log line.

## Notes

- Requires Python 3, PyYAML, and the `gh` CLI, logged in.
- The checkout under test is a separate `git worktree`, always added detached against
  `origin/<branch>` -- it never claims a branch name, so it does not conflict with a feature
  branch already checked out elsewhere (e.g. a factory implementer's own worktree).
- Every write to the console server's own state lives under `<checkout>/.console/` (results, logs,
  the current branch marker).
- `checkout_dir` names a directory that is a *sibling of the repo*, created on first use -- it
  need not exist beforehand, and its mere existence does not count as "checked out": the Eyeball
  stepper's Check out step is only done once that directory is a real `git worktree` on the
  selected candidate's branch (`master` for the smoke checklist). If the configured directory is
  not yet a worktree but a pre-rename directory named `<name>-eyeball` already is, the server
  reuses that one instead of starting a second checkout (a one-line notice appears next to
  Checkout on the Eyeball page); this only matters across a `checkout_dir` rename and stops
  applying once the configured directory has been checked out into.
- Pressing a step button (Prepare, Start, or "Run all steps") that needs a checkout no longer
  requires Check out to have run first: `/api/prepare` and `/api/service/start-required` both
  accept a `branch` and check it out themselves if the checkout is missing or on another branch,
  failing with a 409 and the underlying git error text only if that checkout itself fails.

## Showcase stack

`showcase.py` runs a second copy of `origin/master` for demos: worktree `../<name>-demo` (detached, only follows `origin/master`), its own database server (`showcase-db`, 5436), `java -jar` backend on 8090 and `vite preview` web on 4000. API: `POST /api/showcase/update|build|start|stop|reset|check`; `/api/state` carries a `showcase` block (SHA, built SHA, master SHA) and `/api/remote` the demo links and firewall command. The `demo-backend`, `demo-web` and `demo-build` rows in `services.yaml` give it health dots and logs; `demo-build` holds the build log. `showcase_reset.py` empties the database, the photos, the mail and the logs, seeds again and fails when an email address outside `example.com`, `munserv.local` or `pending-migration.local` is left; its log is `demo-reset`. When the file `showcase.public_host_file` (default `~/.config/<name>/showcase-host`) holds a host name, every showcase link uses it and the build ends with a debug APK for that host, served at `/munserv-demo.apk`; `infrastructure/docs/demo-vpn.md` has the owner's steps. `showcase_mail.py` starts the showcase's own Mailpit with it and makes the password of its page; `/api/remote` gives that login to a caller on this machine only. The TUI binds `u`, `b`, `d`, `e`, and `z` pressed twice for the reset.

### Phone over wireless debugging

`mobile.py` serves the TUI's Phone screen (`p`; `scripts/tui/phone.py`). API: `POST /api/mobile/pair` (`address`, `code`; runs `adb pair`), `POST /api/mobile/connect` (`address`; runs `adb connect`), `GET /api/mobile/devices` (id, model, Android release and API level, `min_android_sdk`, both backend ports), `POST /api/mobile/install` (`device_id`, `source`: `eyeball` builds the console checkout against its API port, `showcase` builds `../<name>-demo` against the demo port; the job installs with `adb install -r`, then opens the app), `POST /api/mobile/launch`, `POST /api/mobile/logcat` (tails the app's process into the `phone-logcat` log; the app must be running) and `POST /api/mobile/logcat/stop`. The build log is `mobile-install`, always in the console checkout's log folder.

The TUI's Eyeball screen (`y`; `scripts/tui/eyeball.py`) reads `GET /api/eyeball/candidates` and writes `POST /api/eyeball/save` and `/submit`. A step that is one backtick span (or starts with `$ `) is a command: the Run key runs it on the laptop through `scripts/tui/runner.py` (30 second limit) and prints the output under the step.
