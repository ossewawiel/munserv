#!/usr/bin/env bash
# Starts scripts/factory-tick.sh in WSL: sets the PATH that the systemd unit sets on Linux, waits for
# Docker Desktop, which can lag behind a PC that just woke, and writes the output to tick.log.
#
# Usage: scripts/factory-tick-wsl.sh [--dry-run]
# Env:   MUNSERV_FACTORY_STATE (default ~/.local/state/munserv-factory), DOCKER_WAIT_SECONDS (default 180)
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
STATE_DIR="${MUNSERV_FACTORY_STATE:-${XDG_STATE_HOME:-$HOME/.local/state}/munserv-factory}"
LOG="$STATE_DIR/tick.log"
LOG_KEEP_LINES=5000
DOCKER_WAIT_SECONDS="${DOCKER_WAIT_SECONDS:-180}"
DOCKER_POLL_SECONDS=10

# mise's shims choose node, pnpm and flutter by the mise.local.toml of the checkout.
export PATH="$HOME/.local/share/mise/shims:$HOME/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

mkdir -p "$STATE_DIR"
if [[ -f "$LOG" ]]; then
  kept="$(tail -n "$LOG_KEEP_LINES" "$LOG")"
  printf '%s\n' "$kept" >"$LOG"
fi
exec > >(tee -a "$LOG") 2>&1
echo "== $(date -Iseconds) tick"

# Without Docker the backend gate ends every story with BLOCKED: environment, so skip the tick instead.
waited=0
until timeout "$DOCKER_POLL_SECONDS" docker info >/dev/null 2>&1; do
  if ((waited >= DOCKER_WAIT_SECONDS)); then
    echo "factory-tick: Docker did not answer in $DOCKER_WAIT_SECONDS seconds; the next tick tries again" >&2
    exit 1
  fi
  sleep "$DOCKER_POLL_SECONDS"
  waited=$((waited + DOCKER_POLL_SECONDS))
done

"$DIR/scripts/factory-tick.sh" "$@"
