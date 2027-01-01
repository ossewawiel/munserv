#!/usr/bin/env bash
# Sets a PR up for remote eyeball: starts the factory console when it is not running, then asks it
# to check the PR out, prepare it, start or restart only the services that need it, and prints the
# links, accounts and firewall command.
#
# A console it starts is there for this check only: it ends, with the services it started, when the
# check is submitted or after remote.close_after_hours (scripts/console/closing.py). It runs in a
# systemd unit of its own, because whatever a factory run starts inside its own unit ends with the run.
#
# Usage: scripts/eyeball-up.sh <pr-number>
# Env:   CONSOLE_PORT (default 3999), EYEBALL_UNIT (default munserv-eyeball),
#        CONSOLE_START_TIMEOUT (seconds to wait for a started console, default 30)
set -euo pipefail

if [[ $# -ne 1 || ! "$1" =~ ^[0-9]+$ ]]; then
  echo "usage: $0 <pr-number>" >&2
  exit 2
fi
PR="$1"

# The factory's checkout in WSL runs no services: a session on the PC's desktop does the checks.
if [[ -n "${WSL_DISTRO_NAME:-}" ]]; then
  echo "$0: not in WSL. The checks of PR $PR wait for a desktop session on this PC" >&2
  exit 2
fi

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PORT="${CONSOLE_PORT:-3999}"
UNIT="${EYEBALL_UNIT:-munserv-eyeball}"
START_TIMEOUT="${CONSOLE_START_TIMEOUT:-30}"
STATE_URL="http://localhost:$PORT/api/state"

console_up() {
  curl -fsS "$STATE_URL" -o /dev/null 2>/dev/null
}

start_console() {
  local console=(python3 -m scripts.console --remote --for-check --port "$PORT")
  if systemctl --user show-environment >/dev/null 2>&1; then
    # A console that hangs or is still ending holds the unit's name.
    systemctl --user stop "$UNIT.service" 2>/dev/null || true
    local env=(--setenv=PATH="$PATH") name
    for name in JAVA_HOME ANDROID_HOME XDG_STATE_HOME; do
      [[ -z "${!name:-}" ]] || env+=(--setenv="$name=${!name}")
    done
    systemd-run --user --quiet --collect --unit="$UNIT" --description="MunServ console for one check" \
      --working-directory="$DIR" "${env[@]}" "${console[@]}"
  else
    # The log holds the link with the token, so only the owner may read it.
    LOG="${TMPDIR:-/tmp}/factory-console-$PORT.log"
    rm -f "$LOG"
    (umask 077 && : >"$LOG")
    (cd "$DIR" && setsid nohup "${console[@]}" </dev/null >>"$LOG" 2>&1 &)
  fi
}

if ! console_up; then
  start_console
  for _ in $(seq 1 "$START_TIMEOUT"); do
    console_up && break
    sleep 1
  done
  if ! console_up; then
    echo "eyeball-up.sh: the console did not come up on port $PORT within ${START_TIMEOUT}s" >&2
    exit 1
  fi
fi

cd "$DIR"
exec python3 -m scripts.console --port "$PORT" ensure "$PR"
