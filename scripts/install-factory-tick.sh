#!/usr/bin/env bash
# Installs the factory tick: systemd user units on Linux (no sudo), a Windows scheduled task in WSL, because
# WSL stops when nothing runs in it and a timer inside it would stop too. The timer and the task stay switched
# off, so that the owner starts each run, unless you ask for the schedule. Without --on-schedule a rerun also
# switches off a schedule that was on.
#
# Copies infrastructure/systemd/tick.env.example to ~/.config/munserv-factory/tick.env when that
# file does not exist yet, then writes the units or the task from their templates. Rerun it after changing
# the hours in tick.env, after the checkout moves, after the toolchain PATH changes, or after
# factory-tick-windows.ps1 changes: the Windows task runs a copy of it.
#
# Usage: scripts/install-factory-tick.sh [--on-schedule]
#        --on-schedule switches the timer or the task on, so that it starts on the hours of tick.env.
#        Only on the owner's word, and on one machine: two would build the same story.
set -euo pipefail

ON_SCHEDULE=0
case "${1:-}" in
  "") ;;
  --on-schedule) ON_SCHEDULE=1 ;;
  *) echo "usage: $0 [--on-schedule]" >&2; exit 2 ;;
esac

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONFIG_DIR="${MUNSERV_FACTORY_CONFIG:-${XDG_CONFIG_HOME:-$HOME/.config}/munserv-factory}"
UNIT_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user"
TEMPLATES="$DIR/infrastructure/systemd"

mkdir -p "$CONFIG_DIR" "$UNIT_DIR"
if [[ ! -f "$CONFIG_DIR/tick.env" ]]; then
  cp "$TEMPLATES/tick.env.example" "$CONFIG_DIR/tick.env"
  echo "Wrote $CONFIG_DIR/tick.env from the template."
fi

# shellcheck source=/dev/null
source "$CONFIG_DIR/tick.env"
FIRST="${TICK_FIRST_HOUR:-7}"
LAST="${TICK_LAST_HOUR:-21}"
EVERY="${TICK_EVERY_HOURS:-2}"
if [[ -n "${REPO_DIR:-}" && ! -d "$REPO_DIR" ]]; then
  echo "Warning: REPO_DIR in $CONFIG_DIR/tick.env names $REPO_DIR, which is not on this machine." >&2
  echo "         A tick fails until you correct it, or empty it to use $DIR." >&2
fi

if [[ -n "${WSL_DISTRO_NAME:-}" ]]; then
  windows_args=(-Distro "$WSL_DISTRO_NAME" -Repo "$DIR" -FirstHour "$FIRST" -LastHour "$LAST" -EveryHours "$EVERY")
  ((ON_SCHEDULE)) && windows_args+=(-OnSchedule)
  /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass \
    -File "$(wslpath -w "$DIR/scripts/install-factory-tick-windows.ps1")" "${windows_args[@]}"
  echo "Output: ${XDG_STATE_HOME:-$HOME/.local/state}/munserv-factory/tick.log"
  exit 0
fi

ON_CALENDAR="$(printf '*-*-* %02d..%02d/%d:00:00' "$FIRST" "$LAST" "$EVERY")"
systemd-analyze calendar "$ON_CALENDAR" >/dev/null

# First, so that reloading the units cannot start a tick that the old schedule missed.
if ((!ON_SCHEDULE)) && [[ -f "$UNIT_DIR/munserv-factory.timer" ]]; then
  systemctl --user disable --now munserv-factory.timer
fi

# '|' cannot occur in either value's role here; a path containing it would be unusual enough to fail loudly.
sed -e "s|@REPO@|$DIR|g" -e "s|@PATH@|$PATH|g" "$TEMPLATES/munserv-factory.service" >"$UNIT_DIR/munserv-factory.service"
sed -e "s|@ON_CALENDAR@|$ON_CALENDAR|g" "$TEMPLATES/munserv-factory.timer" >"$UNIT_DIR/munserv-factory.timer"

systemctl --user daemon-reload

echo "Installed munserv-factory.{service,timer} (runs $DIR/scripts/factory-tick.sh)."
if ((ON_SCHEDULE)); then
  systemctl --user enable --now munserv-factory.timer
  echo "Schedule:  on, $ON_CALENDAR. Switch it off: rerun this script without --on-schedule"
  echo "Next tick: systemctl --user list-timers munserv-factory.timer"
  echo "To keep it running after you log out, run once:  loginctl enable-linger $USER"
else
  echo "Schedule:  off. Nothing starts a tick by itself."
  echo "Run one:   systemctl --user start --no-block munserv-factory.service"
fi
echo "Logs:      journalctl --user -u munserv-factory -f"
