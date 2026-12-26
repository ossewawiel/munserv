#!/usr/bin/env bash
# Starts scripts/factory-tick.sh in WSL: sets the PATH that the systemd unit sets on Linux, asks the tick
# to wait for Docker Desktop, limits the time of a run, and writes the output to tick.log.
#
# Usage: scripts/factory-tick-wsl.sh [--dry-run]
# Env:   MUNSERV_FACTORY_STATE (default ~/.local/state/munserv-factory),
#        TICK_TIME_LIMIT (default 345m, just below the 6 hours of the Windows task)
# Exit:  as scripts/factory-tick.sh; 124 or 137 when the time limit ended it
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
STATE_DIR="${MUNSERV_FACTORY_STATE:-${XDG_STATE_HOME:-$HOME/.local/state}/munserv-factory}"
LOG="$STATE_DIR/tick.log"
LOG_KEEP_LINES=5000
# Windows can end the task without ending what runs in WSL. A run that hangs would then keep its lock and
# block every later tick, so the limit stands here too.
TICK_TIME_LIMIT="${TICK_TIME_LIMIT:-345m}"

# mise's shims choose node, pnpm and flutter by the mise.local.toml of the checkout.
export PATH="$HOME/.local/share/mise/shims:$HOME/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
# Docker Desktop can lag behind a PC that just woke.
export DOCKER_WAIT_SECONDS="${DOCKER_WAIT_SECONDS:-180}"

mkdir -p "$STATE_DIR"
if [[ -f "$LOG" ]]; then
  kept="$(tail -n "$LOG_KEEP_LINES" "$LOG")"
  printf '%s\n' "$kept" >"$LOG"
fi
echo "== $(date -Iseconds) tick" >>"$LOG"
start="$(stat -c %s "$LOG")"

# Straight into the file: a pipe would wait for any process that a run leaves behind.
exit_code=0
timeout --kill-after=60s "$TICK_TIME_LIMIT" "$DIR/scripts/factory-tick.sh" "$@" >>"$LOG" 2>&1 </dev/null || exit_code=$?
if ((exit_code == 124 || exit_code == 137)); then
  echo "factory-tick: ended by the time limit of $TICK_TIME_LIMIT" >>"$LOG"
fi
tail -c "+$((start + 1))" "$LOG"
exit "$exit_code"
