#!/usr/bin/env bash
# Installs the factory tick: an enabled systemd user timer on Linux (no sudo), a Windows scheduled task in WSL,
# because WSL stops when nothing runs in it and a timer inside it would stop too. The Windows task stays
# switched off, so that the owner starts each run, unless you ask for the schedule.
#
# Copies infrastructure/systemd/tick.env.example to ~/.config/munserv-factory/tick.env when that
# file does not exist yet, then writes the units or the task from their templates. Rerun it after changing
# the hours in tick.env, after the checkout moves, after the toolchain PATH changes, or after
# factory-tick-windows.ps1 changes: the Windows task runs a copy of it.
#
# Usage: scripts/install-factory-tick.sh [--on-schedule]
#        --on-schedule (WSL only) switches the task on, so that it starts on the hours of tick.env.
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

if [[ -n "${WSL_DISTRO_NAME:-}" ]]; then
  windows_args=(-Distro "$WSL_DISTRO_NAME" -Repo "$DIR" -FirstHour "$FIRST" -LastHour "$LAST" -EveryHours "$EVERY")
  ((ON_SCHEDULE)) && windows_args+=(-OnSchedule)
  /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass \
    -File "$(wslpath -w "$DIR/scripts/install-factory-tick-windows.ps1")" "${windows_args[@]}"
  echo "Output: ${XDG_STATE_HOME:-$HOME/.local/state}/munserv-factory/tick.log"
  exit 0
fi
if ((ON_SCHEDULE)); then
  echo "--on-schedule is for WSL; on Linux the timer always follows the hours of tick.env" >&2
  exit 2
fi

ON_CALENDAR="$(printf '*-*-* %02d..%02d/%d:00:00' "$FIRST" "$LAST" "$EVERY")"
systemd-analyze calendar "$ON_CALENDAR" >/dev/null

# '|' cannot occur in either value's role here; a path containing it would be unusual enough to fail loudly.
sed -e "s|@REPO@|$DIR|g" -e "s|@PATH@|$PATH|g" "$TEMPLATES/munserv-factory.service" >"$UNIT_DIR/munserv-factory.service"
sed -e "s|@ON_CALENDAR@|$ON_CALENDAR|g" "$TEMPLATES/munserv-factory.timer" >"$UNIT_DIR/munserv-factory.timer"

systemctl --user daemon-reload
systemctl --user enable --now munserv-factory.timer

echo "Installed munserv-factory.{service,timer} (runs $DIR/scripts/factory-tick.sh, $ON_CALENDAR)."
echo "Next tick: systemctl --user list-timers munserv-factory.timer"
echo "Logs:      journalctl --user -u munserv-factory -f"
echo "To keep it running after you log out, run once:  loginctl enable-linger $USER"
