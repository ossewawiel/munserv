#!/usr/bin/env bash
# A throwaway copy of the system, for a session that tries a merged change (.claude/skills/try-a-change).
# It has its own database, mail, photo store, backend and portal on its own ports, all on 127.0.0.1, so
# it stands beside the dev stack, an eyeball and the demo. Nothing in it is kept.
#
# Usage: scripts/try-copy.sh up     build this checkout, start the copy, seed the dev accounts
#        scripts/try-copy.sh down   stop the copy and throw it away
# Exit:  0 when the copy is up (or gone), 1 when a part does not come up, 2 on a wrong call.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PG_PORT=55435 MAIL_PORT=18026 SMTP_PORT=11026 PHOTO_PORT=19010 API_PORT=18080 WEB_PORT=13000
WAIT_SECONDS=120
CONTAINERS=(munserv-try-pg munserv-try-mail munserv-try-photos)
UNITS=(munserv-try-backend munserv-try-web)
COMPOSE="$ROOT/infrastructure/docker/docker-compose.yml"

image() { grep -oE "image: *$1:[^ ]+" "$COMPOSE" | head -1 | sed 's/image: *//'; }

down() {
  systemctl --user stop "${UNITS[@]}" 2>/dev/null || true
  systemctl --user reset-failed "${UNITS[@]}" 2>/dev/null || true
  docker rm -f "${CONTAINERS[@]}" >/dev/null 2>&1 || true
}

wait_for() {
  local name="$1"; shift
  for _ in $(seq "$WAIT_SECONDS"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done
  echo "try-copy.sh: $name did not come up in ${WAIT_SECONDS}s; see: journalctl --user -u 'munserv-try-*' -n 50" >&2
  exit 1
}

up() {
  down
  (cd "$ROOT/backend" && ./gradlew -q bootJar)
  [[ -d "$ROOT/web/node_modules" ]] || (cd "$ROOT/web" && pnpm install --frozen-lockfile)
  docker run -d --rm --name munserv-try-pg -p "127.0.0.1:$PG_PORT:5432" -e POSTGRES_DB=munserv_dev \
    -e POSTGRES_USER=munserv -e POSTGRES_PASSWORD=munserv_dev "$(image postgis/postgis)" >/dev/null
  docker run -d --rm --name munserv-try-mail -p "127.0.0.1:$MAIL_PORT:8025" -p "127.0.0.1:$SMTP_PORT:1025" \
    "$(image axllent/mailpit)" >/dev/null
  docker run -d --rm --name munserv-try-photos -p "127.0.0.1:$PHOTO_PORT:7070" -e ROOT_ACCESS_KEY=munserv \
    -e ROOT_SECRET_KEY=munserv_dev --entrypoint sh "$(image versity/versitygw)" \
    -c 'mkdir -p /data/munserv-dev; exec versitygw posix /data' >/dev/null
  # Over TCP: while the image sets itself up, the database answers on its socket only.
  wait_for database docker exec munserv-try-pg pg_isready -h 127.0.0.1 -U munserv -d munserv_dev
  local jar
  jar="$(find "$ROOT/backend/build/libs" -name '*.jar' ! -name '*-plain.jar' | head -1)"
  systemd-run --user --quiet --collect --unit=munserv-try-backend --setenv=PATH="$PATH" \
    --working-directory="$ROOT/backend" --setenv=SPRING_PROFILES_ACTIVE=local,mailpit \
    --setenv=SERVER_PORT="$API_PORT" --setenv=SPRING_MAIL_PORT="$SMTP_PORT" \
    --setenv=SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$PG_PORT/munserv_dev" \
    --setenv=SPRING_DATASOURCE_USERNAME=munserv --setenv=SPRING_DATASOURCE_PASSWORD=munserv_dev \
    --setenv=S3_ENDPOINT="http://127.0.0.1:$PHOTO_PORT" --setenv=PUBLIC_BASE_URL="http://localhost:$API_PORT" \
    --setenv=MUNSERV_APP_ADMIN_PORTAL_URL="http://localhost:$WEB_PORT" java -jar "$jar"
  systemd-run --user --quiet --collect --unit=munserv-try-web --setenv=PATH="$PATH" \
    --working-directory="$ROOT/web" --setenv=VITE_API_URL="http://localhost:$API_PORT/api/v1" \
    pnpm dev --port "$WEB_PORT" --strictPort
  wait_for backend curl -fsS "http://localhost:$API_PORT/actuator/health"
  wait_for portal curl -fsS "http://localhost:$WEB_PORT"
  python3 "$ROOT/scripts/dev-seed.py" --base-url "http://localhost:$API_PORT" --mailpit-url "http://localhost:$MAIL_PORT"
  cat <<TXT
Portal   http://localhost:$WEB_PORT
Backend  http://localhost:$API_PORT/api/v1
Mail     http://localhost:$MAIL_PORT
Database docker exec munserv-try-pg psql -U munserv -d munserv_dev
Remove it with: scripts/try-copy.sh down
TXT
}

case "${1:-}" in
  up) up ;;
  down) down ;;
  *) echo "usage: $0 up|down" >&2; exit 2 ;;
esac
