---
issue: 441
story: I21
title: "One command starts an empty pod"
platform: infra
status: pending
depends_on: [426]
touches: [scripts, infrastructure/CLAUDE.md]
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

# I21 · One command starts an empty pod (Infra)

Read `domain/README.md`, `domain/bootstrap.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own. The main session builds it; there is no infra implementer.

Exit M4-1 is about an empty database. The development database holds demo data, so nobody can walk through the setup of a new pod today.

## Outcome
A tester can set up a new pod in the portal from the first login on, and throw it away afterwards.

## Acceptance criteria
- [ ] AC1 `scripts/fresh-pod.sh up` starts a new empty database and a backend on port 8080 without the local profile, and prints the super user's login.
- [ ] AC2 The mails of that pod arrive in Mailpit, and the portal of the development stack works with it.
- [ ] AC3 `scripts/fresh-pod.sh down` stops both and removes the database. The development database is never touched.
- [ ] AC4 When port 8080 is in use, `up` stops and says so.

## Contract
The backend reads `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `BOOTSTRAP_SUPER_USER_ENABLED`, `SUPER_USER_EMAIL`, `SUPER_USER_PASSWORD`, `CORS_ALLOWED_ORIGIN_PATTERNS` and `MUNSERV_APP_ADMIN_PORTAL_URL`. After B40 (#426) a start without the local profile removes the demo data.

## Steps
1. `scripts/fresh-pod.sh` (new) with `up` and `down`, in the style of `scripts/eyeball-up.sh`.
   - `up` stops with a message when port 8080 is in use, or when Mailpit does not answer on 1026.
   - It starts the container `munserv-fresh-pod` from the image in `infrastructure/docker/docker-compose.yml`, on `127.0.0.1:5436`, without a volume.
   - It starts `./gradlew bootRun` in `backend` with `SPRING_PROFILES_ACTIVE=mailpit`, the variables above, and a `JWT_SECRET` and a super user password made with `openssl rand`. It takes the origins and the portal's address from the host that `scripts/eyeball-up.sh` uses, so that a tester on the LAN can log in.
   - It waits for `/actuator/health/liveness`, then prints the portal's link, the super user's email and password, and the command that reads the newest mail.
   - It writes the process id and the log to `.fresh-pod/`, which goes in `.gitignore`.
2. `down` stops the process group of that id and removes that container, and nothing else. It works when `up` stopped halfway.
3. `infrastructure/CLAUDE.md`: port 5436 in the table, and a short part on the script. Keep the card within its 80 lines.
4. Walk through it once: super user, pod chief, name, outline, sector, first administrator. The screens for the outline and the sector come with W48 (#437) and W49 (#438); before that, do those two steps in Swagger. Put what you saw in the summary.

## Do not
- Do not stop a backend that somebody else started. Say that the port is in use.
- Do not use the development database or its container.
- Do not write a password or a secret into the repository, also not as a default.
- Do not add it to the console. A script is enough for a check that is done a few times.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
bash -n scripts/fresh-pod.sh
python3 scripts/lint-handoffs.py --cards
scripts/fresh-pod.sh up
scripts/fresh-pod.sh down
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
