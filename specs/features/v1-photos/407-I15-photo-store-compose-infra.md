---
issue: 407
story: I15
title: "The development stack runs a photo store"
platform: infra
status: completed
depends_on: []
touches: [infrastructure, scripts/console, scripts/tui, specs/operations]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [infrastructure/docker/docker-compose.yml, infrastructure/CLAUDE.md, scripts/console/services.yaml, scripts/console/project.yaml, scripts/console/config.py, scripts/console/showcase.py, scripts/console/README.md, scripts/tui/app.py, specs/operations/environments.md]
tests_added: [scripts/test-console.py, scripts/test-tui.py]
---

# I15 · The development stack runs a photo store (Infra)

Read `domain/photo.md` and `infrastructure/CLAUDE.md` first. The main session builds this story; the factory has no infra implementer.

The plan said MinIO. Its images are gone from Docker Hub and Quay, and its repository is archived. VersityGW takes its place: Apache 2.0, the same S3 interface, plain files on disk. The planner ran the exact image and command of step 1: seed photos read back, a new photo written, read and deleted twice, an anonymous read refused with `403`, photos still there after a restart.

## Outcome
`docker compose up -d` gives the backend an S3 bucket that already holds the seed photos.

## Acceptance criteria
- [x] AC1 `docker compose up -d` in `infrastructure/docker` starts `photo-store` on `127.0.0.1:9010`, and Docker reports it healthy.
- [x] AC2 The buckets `munserv-dev` and `munserv-demo` each hold the 12 seed photos that migration V009 names. Photos are still there after `docker compose down` and `up`.
- [x] AC3 The console starts the photo store before the backend, also when the database already runs. The showcase refuses to start its backend while the store is down, and says which service to start.
- [x] AC4 The console starts the backend with `PUBLIC_BASE_URL` set to the address a tester's browser uses, on port 8080, and the showcase does the same on its own port.
- [x] AC5 The infrastructure card lists the service, its port, `PUBLIC_BASE_URL` and the `S3_*` variables, and no longer lists `R2_*`.

## Contract
Environment variables that the backend stories read. Setting them earlier does no harm.

| Variable | Default | Read by |
|---|---|---|
| `PUBLIC_BASE_URL` | `http://localhost:<server port>` | B26 (#408) |
| `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET` | `http://localhost:9010`, `us-east-1`, `munserv-dev` | B27 (#409) |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY` | `munserv`, `munserv_dev` | B27 (#409) |
| `S3_PATH_STYLE` | `true` | B27 (#409) |

## Steps
1. `infrastructure/docker/docker-compose.yml`: add the service, and `photodata:` under `volumes`.
   ```yaml
   photo-store:
     image: versity/versitygw:v1.9.0
     container_name: munserv-photos
     environment: { ROOT_ACCESS_KEY: munserv, ROOT_SECRET_KEY: munserv_dev }
     entrypoint: ["sh", "-c"]
     command:
       - |
         mkdir -p /data/munserv-dev /data/munserv-demo
         cp -n /seed/* /data/munserv-dev/
         cp -n /seed/*-[0-9].jpg /seed/*-[0-9]-thumb.jpg /data/munserv-demo/
         exec versitygw --port :7070 --health /health posix /data
     ports: ["127.0.0.1:9010:7070"]
     volumes: ["photodata:/data", "../../backend/uploads:/seed:ro"]
     healthcheck:
       test: ["CMD", "wget", "-q", "-O-", "http://127.0.0.1:7070/health"]
       interval: 5s
       retries: 5
   ```
   A folder under `/data` is a bucket and a file in it is an object. The dev bucket also takes the photos that a developer uploaded before this change; the demo bucket takes the seed photos only.
2. `scripts/console/services.yaml`: add `photo-store` after `db` (`cwd: infrastructure/docker`, `start: docker compose up -d photo-store`, `stop: docker compose stop photo-store`, `detached: true`, `start_timeout: 60`, `health: http://localhost:9010/health`, `url: http://localhost:9010`). In the `backend` start command add `PUBLIC_BASE_URL=http://{host}:8080`.
3. `scripts/console/project.yaml`: `ensure_services: [db, photo-store, backend, web]`. `scripts/console/config.py`: the same default. `scripts/tui/app.py`: add it to `EYEBALL_STACK`.
4. `scripts/console/showcase.py`: `backend_command` sets `PUBLIC_BASE_URL=http://<remote.host()>:<backend_port>`. `start` answers 409 `The photo store is down; start the photo-store service first` when its health check fails, next to the database check.
5. Tests: `scripts/test-console.py` (the ensure order, the showcase refusal, both `PUBLIC_BASE_URL` values) and `scripts/test-tui.py` (the stack order).
6. `infrastructure/CLAUDE.md`: a services row, a port row (9010), the variables above in place of the `R2_*` row, and `/data` in one line. `specs/operations/environments.md`: replace "R2" with "photo store". `scripts/console/README.md`: the new `ensure_services` default.

## Do not
- Do not add the store to CI. Backend tests start their own container (B27 (#409)).
- Do not open port 9010 to the LAN. Browsers and phones get photos from the backend.
- Do not use ports 9000 or 9001; other projects on the laptop often hold them.
- Do not change `backend/`. The seed photos stay in `backend/uploads`, where git tracks them.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd infrastructure/docker && docker compose up -d --wait
curl -sf http://localhost:9010/health
docker exec munserv-photos sh -c 'ls /data/munserv-dev | wc -l; ls /data/munserv-demo | wc -l'
cd ../.. && scripts/test-in-container.sh scripts/test-console.py
TEST_PIP="textual==8.2.8" scripts/test-in-container.sh scripts/test-tui.py
python3 scripts/lint-handoffs.py --cards
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
