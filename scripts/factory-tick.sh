#!/usr/bin/env bash
# One unattended factory tick, run by a systemd user timer, by a Windows task through factory-tick-wsl.sh, or by hand.
#
# On every exit after the pause check (skip, stop or run) the pinned "Waiting on you" issue is refreshed from
# `python3 -m scripts.console inbox --publish`; it comments, mentioning the owner, only when items arrived.
#
# Order: lock -> the owner's switches from GitHub (scripts/switchboard.py: pause, resume, approve, first)
# -> pause file -> hours window -> fast-forward master -> bob-core refreshed (the implementers'
# gate) and bob-doctor run (the tick stops on any problem it reports; the version is recorded) -> requirement rows synced from
# GitHub -> daily budget -> room in the Claude plan (scripts/usage_gate.py) -> on RETRO_WEEKDAY,
# the day's first tick runs `/factory-retro` once (Opus, capped at RETRO_BUDGET_USD) -> clerk picks up
# to STORIES_PER_TICK dispatchable stories (Haiku, structured output) -> one `/factory story <n>` run
# per story (Sonnet), each capped at the smaller of RUN_BUDGET_USD and what is left of today's budget.
# Every Claude run appends its total_cost_usd to the ledger; today's sum is the budget gate.
#
# The plan's 5-hour window and weekly limit are checked before the clerk and before each story. When one is used
# faster than its line, the tick waits up to USAGE_MAX_WAIT_MINUTES for room, else it ends and a later tick
# goes on. A run that meets a limit half-way waits for the reset when that is at most USAGE_RUN_WAIT_MINUTES away.
#
# Settings live in one file, ~/.config/munserv-factory/tick.env (template:
# infrastructure/systemd/tick.env.example). Another host needs its own copy and something that starts the tick.
#
# Usage: scripts/factory-tick.sh [--dry-run]
#        --dry-run asks the clerk and prints the picks, but dispatches nothing.
# Env:   MUNSERV_FACTORY_CONFIG (default ~/.config/munserv-factory),
#        MUNSERV_FACTORY_STATE (default ~/.local/state/munserv-factory),
#        DOCKER_WAIT_SECONDS (when set, wait this long for Docker, then stop; factory-tick-wsl.sh sets it)
# Exit:  0 on a tick that ran or skipped on purpose (pause, lock, hours, budget, no room in the plan, nothing ready),
#        1 when the switches cannot be read or applied, Docker does not answer, master cannot be fast-forwarded,
#          the plan's usage or the pieces marked priority:critical cannot be read, or the clerk fails,
#        2 on usage.
set -euo pipefail

DRY_RUN=0
case "${1:-}" in
  "") ;;
  --dry-run) DRY_RUN=1 ;;
  *) echo "usage: $0 [--dry-run]" >&2; exit 2 ;;
esac

SCRIPT_REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONFIG_DIR="${MUNSERV_FACTORY_CONFIG:-${XDG_CONFIG_HOME:-$HOME/.config}/munserv-factory}"
STATE_DIR="${MUNSERV_FACTORY_STATE:-${XDG_STATE_HOME:-$HOME/.local/state}/munserv-factory}"
PAUSE_FILE="$CONFIG_DIR/pause"
LEDGER="$STATE_DIR/ticks.jsonl"

if [[ -f "$CONFIG_DIR/tick.env" ]]; then
  set -a
  # shellcheck source=/dev/null
  source "$CONFIG_DIR/tick.env"
  set +a
fi
DAILY_BUDGET_USD="${DAILY_BUDGET_USD:-10}"
RUN_BUDGET_USD="${RUN_BUDGET_USD:-5}"
SELECT_BUDGET_USD="${SELECT_BUDGET_USD:-0.50}"
STORIES_PER_TICK="${STORIES_PER_TICK:-2}"
TICK_FIRST_HOUR="${TICK_FIRST_HOUR:-7}"
TICK_LAST_HOUR="${TICK_LAST_HOUR:-21}"
STORY_MAX_TURNS="${STORY_MAX_TURNS:-150}"
SELECT_MODEL="${SELECT_MODEL:-haiku}"
STORY_MODEL="${STORY_MODEL:-sonnet}"
REPO_DIR="${REPO_DIR:-$SCRIPT_REPO}"
# A tick that fires right after the machine wakes can beat the network; retry the fetch for 2 minutes.
FETCH_ATTEMPTS="${FETCH_ATTEMPTS:-6}"
FETCH_WAIT_SECONDS="${FETCH_WAIT_SECONDS:-20}"
INBOX_UPDATE="${INBOX_UPDATE:-1}"
BOB_UPDATE="${BOB_UPDATE:-1}"
# Weekly retro: `date +%u` day (1 = Monday); empty turns it off.
RETRO_WEEKDAY="${RETRO_WEEKDAY-1}"
RETRO_BUDGET_USD="${RETRO_BUDGET_USD:-5}"
RETRO_MODEL="${RETRO_MODEL:-opus}"
RETRO_MAX_TURNS="${RETRO_MAX_TURNS:-120}"
# The lines themselves (USAGE_5H_START and so on) have their defaults in scripts/usage_gate.py.
USAGE_CHECK="${USAGE_CHECK:-1}"
USAGE_MAX_WAIT_MINUTES="${USAGE_MAX_WAIT_MINUTES:-45}"
USAGE_RUN_WAIT_MINUTES="${USAGE_RUN_WAIT_MINUTES:-180}"

mkdir -p "$STATE_DIR"
exec 9>"$STATE_DIR/tick.lock"
if ! flock -n 9; then
  echo "factory-tick: another tick holds $STATE_DIR/tick.lock"
  exit 0
fi

TICK_ID="$(date +%Y%m%dT%H%M%S)"

# record <kind> [jq --arg/--argjson pairs...] -- appends one ledger line; total_cost_usd defaults to 0.
record() {
  local kind="$1"
  shift
  jq -cn --arg ts "$(date -Iseconds)" --arg date "$(date +%F)" --arg tick "$TICK_ID" --arg kind "$kind" "$@" \
    '{ts: $ts, date: $date, tick: $tick, kind: $kind, total_cost_usd: 0} + $ARGS.named' >>"$LEDGER"
}

notify() {
  notify-send --app-name="MunServ factory" "MunServ factory" "$1" 2>/dev/null || true
}

# Today's spend: unreadable lines are skipped, so one bad line never zeroes the sum.
spent_today() {
  if [[ ! -f "$LEDGER" ]]; then
    echo 0
    return
  fi
  jq -nR --arg d "$(date +%F)" '[inputs | fromjson? | select(.date == $d) | (.total_cost_usd // 0)] | add // 0' "$LEDGER"
}

left_today() {
  jq -n --argjson daily "$DAILY_BUDGET_USD" --argjson spent "$(spent_today)" '($daily - $spent) * 100 | floor / 100'
}

# Comment on the pinned "Factory log" issue, creating and pinning it on first use. Never fails the tick.
log_to_issue() {
  local body number url
  # Query-string tokens never belong in an issue comment.
  body="$(sed -E 's/([?&]token=)[A-Za-z0-9_-]+/\1hidden/g' <<<"$1")"
  number="$(gh issue list --state open --search 'in:title "Factory log"' --json number,title \
    --jq '[.[] | select(.title == "Factory log")][0].number // empty' 2>/dev/null || true)"
  if [[ -z "$number" ]]; then
    url="$(gh issue create --title "Factory log" \
      --body "One comment per factory tick that dispatched work or failed. Written by \`scripts/factory-tick.sh\`." 2>/dev/null || true)"
    number="${url##*/}"
    [[ "$number" =~ ^[0-9]+$ ]] || return 0
    gh issue pin "$number" >/dev/null 2>&1 || true
  fi
  gh issue comment "$number" --body "$body" >/dev/null 2>&1 || true
}

stop() {
  echo "factory-tick: $1" >&2
  record stop --arg reason "$1"
  notify "Tick stopped: $1"
  log_to_issue "**Tick $TICK_ID stopped:** $1"
  exit 1
}

# The switches come before the pause file, so a resume from the page can reach a paused factory. When
# GitHub cannot be read or a switch fails, a pause may still wait there, so the tick stops.
if [[ -f "$REPO_DIR/scripts/switchboard.py" ]]; then
  switch_args=(--config "$CONFIG_DIR")
  ((DRY_RUN)) && switch_args+=(--dry-run)
  switch_rc=0
  switched="$(cd "$REPO_DIR" && python3 scripts/switchboard.py "${switch_args[@]}" 2>&1)" || switch_rc=$?
  [[ -z "$switched" ]] || echo "factory-tick: switches: $switched"
  if ((switch_rc != 0)) && [[ ! -e "$PAUSE_FILE" ]]; then
    stop "$switched"
  fi
fi
if [[ -e "$PAUSE_FILE" ]]; then
  echo "factory-tick: paused ($PAUSE_FILE exists)"
  exit 0
fi

# Refresh the pinned "Waiting on you" issue. Never fails the tick and never changes its exit code.
update_inbox() {
  ((INBOX_UPDATE)) || return 0
  [[ -f "$REPO_DIR/scripts/console/inbox.py" ]] || return 0
  local result
  if result="$(cd "$REPO_DIR" && python3 -m scripts.console inbox --publish 2>&1)"; then
    echo "factory-tick: inbox: $result"
  else
    echo "factory-tick: inbox update failed: $(tail -n 1 <<<"$result")" >&2
  fi
  return 0
}
trap update_inbox EXIT

hour="$(date +%-H)"
if ((hour < TICK_FIRST_HOUR || hour > TICK_LAST_HOUR)); then
  echo "factory-tick: $hour:00 is outside $TICK_FIRST_HOUR:00-$TICK_LAST_HOUR:00"
  record skip --arg reason "outside hours"
  exit 0
fi

# Without Docker the backend gate ends every story with BLOCKED: environment, so a host whose Docker can be
# down stops here, before any Claude run.
if [[ -n "${DOCKER_WAIT_SECONDS:-}" ]]; then
  SECONDS=0
  until timeout 10 docker info >/dev/null 2>&1; do
    ((SECONDS < DOCKER_WAIT_SECONDS)) || stop "Docker did not answer in $DOCKER_WAIT_SECONDS seconds; start Docker Desktop"
    sleep 5
  done
fi

cd "$REPO_DIR"
branch="$(git symbolic-ref --short -q HEAD || true)"
[[ "$branch" == master ]] || stop "$REPO_DIR is on '${branch:-detached HEAD}', not master"
git diff --quiet && git diff --cached --quiet || stop "$REPO_DIR has uncommitted changes"
fetched=0
for ((attempt = 1; attempt <= FETCH_ATTEMPTS; attempt++)); do
  if git fetch -q origin; then
    fetched=1
    break
  fi
  ((attempt < FETCH_ATTEMPTS)) && sleep "$FETCH_WAIT_SECONDS"
done
((fetched)) || stop "git fetch failed after $FETCH_ATTEMPTS attempts"
git merge -q --ff-only origin/master || stop "master cannot fast-forward to origin/master"

# bob-core's gate holds the implementers (.bob/factory.json, prject-bob ADR-0029). Claude Code does not
# document plugin auto-update for headless runs, so the tick refreshes and updates bob-core itself
# (BOB_UPDATE=0 pins the installed copy), then runs bob-core's own bob-doctor (prject-bob ADR-0034,
# docs/doctor.md): installed for this checkout, enabled, at or above requires.bob-core in .bob/factory.json,
# node, the manifest parses, every mapped agent has its file. Any problem stops the tick with doctor's lines
# as the reason. A plugin that is not installed cannot check itself, so finding bob-doctor through the
# plugin list is the one line the repo keeps, copied from prject-bob docs/doctor.md (tick:bash, cc8983a). It
# picks the install that counts for this checkout (user scope, or project or local scope whose projectPath is
# here), not another project's. With no such install, no bob-doctor, an unreadable list or no node, it stops.
BOB_PLUGIN="${BOB_PLUGIN:-bob-core@prject-bob}"
export BOB_GATE_LOG="${BOB_GATE_LOG:-$STATE_DIR/bob-gate.jsonl}"
if ((BOB_UPDATE)); then
  claude plugin marketplace update prject-bob >/dev/null 2>&1 \
    || echo "factory-tick: refreshing the prject-bob marketplace failed; the installed bob-core runs" >&2
  claude plugin update "$BOB_PLUGIN" --scope user >/dev/null 2>&1 \
    || echo "factory-tick: updating $BOB_PLUGIN failed; the installed copy runs" >&2
fi
doctor="$( { bob=$(claude plugin list --json | node -e 'let s=``;process.stdin.on(`data`,(d)=>s+=d).on(`end`,()=>{let l=[];try{l=JSON.parse(s)}catch{}const P=require(`path`),w=process.platform===`win32`,n=(x)=>{const r=P.resolve(String(x)).replace(/[\\/]+$/,``);return w?r.toLowerCase():r},h=n(process.cwd()),R={local:0,project:1,user:2};const p=(Array.isArray(l)?l:[]).filter((x)=>x&&x.id===`bob-core@prject-bob`&&(x.scope===`user`||((x.scope===`project`||x.scope===`local`)&&typeof x.projectPath===`string`&&n(x.projectPath)===h))).sort((a,b)=>R[a.scope]-R[b.scope])[0];if(!p){console.error(`bob-doctor: bob-core@prject-bob is not in claude plugin list --json for this checkout (user scope, or project or local scope here), so its gate does not run here. Fix: claude plugin install bob-core@prject-bob`);process.exit(1)}if(!require(`fs`).existsSync(p.installPath+`/bin/bob-doctor`)){console.error(`bob-doctor: bob-core ${p.version} has no bob-doctor (it came in 0.5.0), so this tick cannot check its gate. Fix: claude plugin update bob-core@prject-bob`);process.exit(1)}process.stdout.write(p.installPath)})') && node "$bob/bin/bob-doctor"; } 2>&1 )" \
  || stop "$(printf '%s' "${doctor:-bob-doctor did not run}" | tr '\n' ' ' | sed 's/ *$//')"
# The ledger version comes from doctor's ok line ("bob-doctor: ok — bob-core 0.6.0 (user), floor ..."), so it
# is the copy doctor checked for this checkout, not the first entry in the plugin list.
bob_version="$(sed -n 's/^bob-doctor: ok — bob-core \([^ ]*\) .*/\1/p' <<<"$doctor")"
bob_version="${bob_version:-unknown}"
record bob --arg plugin "$BOB_PLUGIN" --arg version "$bob_version"
echo "factory-tick: $BOB_PLUGIN $bob_version"

# Bring specs/requirements back in step with GitHub from a throwaway worktree: closing an issue drifts
# a row, and CI checks only the rows a PR changes. auto-pr.yml opens and merges the branch. Costs no Claude.
sync_requirements() {
  [[ -f scripts/render-requirements.py ]] || return 0
  python3 scripts/render-requirements.py --check >/dev/null 2>&1 && return 0
  local open branch="chore/sync-requirements-$TICK_ID" dir=".claude/worktrees/requirements-$TICK_ID" rc=0
  open="$(gh pr list --state open --json headRefName \
    --jq '[.[] | select(.headRefName | startswith("chore/sync-requirements-"))] | length' 2>/dev/null || true)"
  [[ "${open:-0}" == 0 ]] || return 0
  git worktree add -q "$dir" -b "$branch" origin/master || return 1
  (cd "$dir" && python3 scripts/render-requirements.py >/dev/null && git add specs/requirements \
    && git commit -q -m "chore(specs): sync requirement status from GitHub" && git push -q origin "$branch") || rc=$?
  git worktree remove --force "$dir" || rc=1
  git branch -qD "$branch" || rc=1
  ((rc == 0)) && record requirements_sync --arg branch "$branch"
  return "$rc"
}
if ((!DRY_RUN)); then
  sync_requirements || echo "factory-tick: requirements sync failed; the next tick retries" >&2
fi

left="$(left_today)"
if jq -en "$left <= 0" >/dev/null; then
  echo "factory-tick: daily budget of \$$DAILY_BUDGET_USD reached"
  record skip --arg reason "daily budget reached"
  exit 0
fi

# Bash takes a value such as 45m for a broken sum, and the wait would then have no end.
[[ "$USAGE_MAX_WAIT_MINUTES" =~ ^(0|[1-9][0-9]{0,3})$ ]] \
  || stop "USAGE_MAX_WAIT_MINUTES=$USAGE_MAX_WAIT_MINUTES in tick.env is not a whole number of minutes"
[[ "$USAGE_RUN_WAIT_MINUTES" =~ ^[1-9][0-9]{0,3}$ ]] \
  || stop "USAGE_RUN_WAIT_MINUTES=$USAGE_RUN_WAIT_MINUTES in tick.env is not a whole number of minutes above 0"
# Claude Code's own wait for a limit to reset (code.claude.com/docs/en/errors.md, "Tune retry behavior"), for
# the long runs only; the clerk fails at once instead. With MAX_USAGE_LIMIT_WAIT a reset that is further away,
# such as the week's, ends the run at once with a report. Without it the time limit of the tick would end it silently.
run_wait_ms="$((USAGE_RUN_WAIT_MINUTES * 60000))"
WAIT_AT_LIMIT=(env CLAUDE_CODE_RETRY_WATCHDOG=1
  CLAUDE_CODE_RETRY_WATCHDOG_MAX_WAIT_MS="$run_wait_ms"
  CLAUDE_CODE_RETRY_WATCHDOG_MAX_USAGE_LIMIT_WAIT_MS="$run_wait_ms"
  CLAUDE_CODE_RETRY_WATCHDOG_USAGE_LIMIT_RECHECK_MS=600000)

# usage_room -- waits for room in the Claude plan; returns 1 when it comes too late for this tick, or the owner paused.
# Sets usage_text for the reports and usage_used ({"five_hour": 4, "seven_day": 21}) for the ledger.
usage_text=""
usage_used=null
usage_waited=0
usage_room() {
  ((USAGE_CHECK)) || return 0
  local answer wait
  while :; do
    answer="$(python3 "$SCRIPT_REPO/scripts/usage_gate.py")" || stop "${answer:-scripts/usage_gate.py failed}"
    usage_text="$(jq -r .text <<<"$answer")"
    usage_used="$(jq -c .used <<<"$answer")"
    echo "factory-tick: usage: $usage_text"
    [[ "$(jq -r .room <<<"$answer")" == true ]] && return 0
    wait="$(jq -r .wait_seconds <<<"$answer")"
    ((DRY_RUN || usage_waited + wait > USAGE_MAX_WAIT_MINUTES * 60)) && return 1
    echo "factory-tick: too fast for the plan, waiting $((wait / 60)) minutes"
    sleep "$wait"
    usage_waited=$((usage_waited + wait))
    if [[ -e "$PAUSE_FILE" ]]; then
      usage_text="paused during the wait for room"
      return 1
    fi
  done
}
throttled_today() {
  [[ -f "$LEDGER" ]] && jq -enR --arg d "$(date +%F)" \
    'first(inputs | fromjson? | select(.date == $d and .kind == "throttle")) // false' "$LEDGER" >/dev/null
}

room_or_end() {
  usage_room && return 0
  echo "factory-tick: no room in the plan, a later tick goes on"
  ((DRY_RUN)) && exit 0
  # One comment a day: a full week would otherwise repeat it every tick.
  throttled_today || log_to_issue "**Tick $TICK_ID waits for room in the Claude plan:** $usage_text. Later ticks look again."
  record throttle --arg reason "$usage_text" --argjson used "$usage_used"
  exit 0
}
room_or_end

# Weekly retro, once per RETRO_WEEKDAY: any retro line in today's ledger (run, failed or capped) means
# it was tried, and a last-retro of today means someone ran it by hand. A failed retro never stops the tick.
retro_tried_today() {
  [[ "$(cat "$REPO_DIR/specs/metrics/last-retro" 2>/dev/null)" == "$(date +%F)" ]] && return 0
  [[ -f "$LEDGER" ]] && jq -enR --arg d "$(date +%F)" \
    'first(inputs | fromjson? | select(.date == $d and .kind == "retro")) // false' "$LEDGER" >/dev/null
}
if [[ -n "$RETRO_WEEKDAY" && "$(date +%u)" == "$RETRO_WEEKDAY" ]] && ! retro_tried_today; then
  if ((DRY_RUN)); then
    echo "factory-tick: dry run, the weekly retro is due but not run"
  else
    retro_budget="$(jq -n --argjson a "$RETRO_BUDGET_USD" --argjson b "$left" '[$a, $b] | min')"
    echo "factory-tick: /factory-retro (budget \$$retro_budget)"
    mkdir -p "$STATE_DIR/runs"
    rc=0
    out="$(OTEL_RESOURCE_ATTRIBUTES="story.id=retro" "${WAIT_AT_LIMIT[@]}" claude -p "/factory-retro" --model "$RETRO_MODEL" \
      --max-turns "$RETRO_MAX_TURNS" --output-format json --max-budget-usd "$retro_budget" \
      --permission-mode acceptEdits </dev/null)" || rc=$?
    printf '%s\n' "$out" >"$STATE_DIR/runs/$TICK_ID-retro.json"
    cost="$(jq -r '.total_cost_usd // 0' <<<"$out" 2>/dev/null || echo 0)"
    subtype="$(jq -r '.subtype // "unknown"' <<<"$out" 2>/dev/null || echo no_json)"
    summary="$(jq -r '.result // "" | split("\n") | map(select(test("^(CI:|https://github.com/.*/pull/)"))) | join(" / ")' \
      <<<"$out" 2>/dev/null | head -c 300 || true)"
    record retro --argjson exit "$rc" --argjson total_cost_usd "$cost" --arg subtype "$subtype" --arg summary "$summary"
    log_to_issue "**Tick $TICK_ID retro** - $subtype, \$$cost: ${summary:-no PR line in the report}"
    room_or_end
  fi
  left="$(left_today)"
  if jq -en "$left <= 0" >/dev/null; then
    echo "factory-tick: daily budget of \$$DAILY_BUDGET_USD reached after the retro"
    exit 0
  fi
fi

SCHEMA="$(jq -cn --argjson max "$STORIES_PER_TICK" '{
  type: "object",
  properties: {
    stories: {type: "array", items: {type: "integer"}, maxItems: $max},
    reason: {type: "string"}
  },
  required: ["stories", "reason"],
  additionalProperties: false
}')"
# `gh issue list` shows the 30 newest unless it gets a limit, so an older piece stays out of sight. The
# marked ones are looked up here and named, because they are what a person asked for.
critical="$(gh issue list --state open --label priority:critical --label status:ready --limit 300 --json number \
  --jq '[.[].number] | sort | map("#\(.)") | join(", ")')" || stop "the pieces marked priority:critical cannot be read from GitHub"
SELECT_PROMPT="Pick up to $STORIES_PER_TICK story issues the factory can implement now, unattended. \
Use the selection rules of \`run\` step 2 in .claude/skills/factory/SKILL.md, with these limits: \
the issue is open and labelled status:ready; it has a handoff specs/features/*/<issue>-*-<platform>.md \
with status: pending; every depends_on issue is closed; its touches folders do not overlap a story \
labelled status:in-progress; it has no open PR; a handoff with ui: true has design_approved: true. \
Skip a story without a handoff and a ui story without approval: both wait on a person. \
Give every \`gh issue list\` the option --limit 300: without it, it hides all but the 30 newest. \
Labelled priority:critical and status:ready now: ${critical:-none}. When you leave one of those out, start \
the reason with its number and the limit it missed. \
Order: an issue labelled priority:critical first, then backend before web before mobile, then by priority label, then oldest issue first. \
Return the issue numbers in stories (an empty list when nothing qualifies) and one line in reason."

select_budget="$(jq -n --argjson a "$SELECT_BUDGET_USD" --argjson b "$left" '[$a, $b] | min')"
# Not `--agent clerk`: the agent's tool list leaves out the structured-output tool, so the schema is
# ignored and the answer comes back as prose. The clerk's body and tool limits are passed instead.
CLERK_PROMPT="$(awk 'n >= 2; /^---$/ { n++ }' "$REPO_DIR/.claude/agents/clerk.md")"
select_rc=0
select_out="$(claude -p "$SELECT_PROMPT" --model "$SELECT_MODEL" --output-format json --json-schema "$SCHEMA" \
  --append-system-prompt "$CLERK_PROMPT" --allowedTools Read Grep Glob 'Bash(gh *)' \
  --disallowedTools Edit Write Agent WebFetch WebSearch \
  --max-budget-usd "$select_budget" --no-session-persistence </dev/null)" || select_rc=$?
select_cost="$(jq -r '.total_cost_usd // 0' <<<"$select_out" 2>/dev/null || echo 0)"
picks="$(jq -c '[.structured_output.stories // [] | .[] | select(type == "number")] | .[:'"$STORIES_PER_TICK"']' <<<"$select_out" 2>/dev/null || echo '[]')"
reason="$(jq -r '.structured_output.reason // .result // ""' <<<"$select_out" 2>/dev/null | head -c 300 || true)"
record select --argjson total_cost_usd "$select_cost" --argjson stories "$picks" --arg reason "$reason" --argjson exit "$select_rc"
((select_rc == 0)) || stop "clerk selection failed (exit $select_rc): $reason"

if [[ "$picks" == "[]" ]]; then
  echo "factory-tick: nothing to dispatch - $reason"
  exit 0
fi
echo "factory-tick: picked $picks - $reason"
if ((DRY_RUN)); then
  echo "factory-tick: dry run, dispatching nothing"
  exit 0
fi

# The run's final report goes into the Factory log comment, because commands it hands to a person
# reach nobody otherwise; the raw result is kept under runs/ for `claude --resume <session_id>` triage.
mkdir -p "$STATE_DIR/runs"

# subagent_denials <session_id> -- prints a JSON array of the denials in the run's subagent transcripts.
# A background subagent's denials never reach the result's permission_denials; a foreground one's reach
# both, so the caller removes duplicates by tool_use_id. A transcript marks a denial with toolDenialKind.
subagent_denials() {
  local files=("${CLAUDE_CONFIG_DIR:-$HOME/.claude}"/projects/*/"$1"/subagents/*.jsonl)
  [[ -e "${files[0]}" ]] || { echo '[]'; return 0; }
  jq -cnR '[inputs | fromjson? | select(.message?.content? | type == "array")] as $rows
    | ($rows | map(.message.content[] | select(.type == "tool_use")) | INDEX(.id)) as $uses
    | [$rows[] | select(.toolDenialKind) | .message.content[] | select(.type == "tool_result")
       | $uses[.tool_use_id] // empty | {tool_use_id: .id, tool_name: .name, tool_input: .input}]' "${files[@]}" \
    || echo '[]'
}

lines=()
reports=""
for id in $(jq -r '.[]' <<<"$picks"); do
  left="$(left_today)"
  if jq -en "$left <= 0" >/dev/null; then
    lines+=("#$id not dispatched: daily budget of \$$DAILY_BUDGET_USD reached")
    record skip --arg reason "daily budget reached" --argjson story "$id"
    break
  fi
  if ! usage_room; then
    lines+=("#$id not dispatched, no room in the Claude plan: $usage_text")
    record throttle --arg reason "$usage_text" --argjson used "$usage_used" --argjson story "$id"
    break
  fi
  run_budget="$(jq -n --argjson a "$RUN_BUDGET_USD" --argjson b "$left" '[$a, $b] | min')"
  echo "factory-tick: /factory story $id (budget \$$run_budget)"
  rc=0
  # acceptEdits lets implementers edit their worktrees, except under .claude/. Shell commands outside the
  # allow list are denied, never prompted for and never bypassed.
  out="$(OTEL_RESOURCE_ATTRIBUTES="story.id=$id" "${WAIT_AT_LIMIT[@]}" claude -p "/factory story $id" --model "$STORY_MODEL" \
    --max-turns "$STORY_MAX_TURNS" --output-format json --max-budget-usd "$run_budget" \
    --permission-mode acceptEdits </dev/null)" || rc=$?
  printf '%s\n' "$out" >"$STATE_DIR/runs/$TICK_ID-$id.json"
  if jq -e 'type == "object"' <<<"$out" >/dev/null 2>&1; then
    cost="$(jq -r '.total_cost_usd // 0' <<<"$out")"
    subtype="$(jq -r '.subtype // "unknown"' <<<"$out")"
    # The report's CI and Plan lines, else its last line that is not a code fence.
    summary="$(jq -r '.result // "" | split("\n") | map(select(length > 0 and (startswith("```") | not))) as $l
      | ([$l[] | select(test("^(CI|Plan):"))] | join(" / ")) as $status
      | if $status != "" then $status else ($l | last // "") end' <<<"$out" | head -c 300)"
    denied="$({ printf '%s\n' "$out"; subagent_denials "$(jq -r '.session_id // ""' <<<"$out")"; } \
      | jq -cs '[(.[0].permission_denials // []) + .[1] | unique_by(.tool_use_id)[] | "\(.tool_name): \(.tool_input.command // .tool_input | tostring | .[0:120])"]')"
    record story --argjson story "$id" --argjson exit "$rc" --argjson total_cost_usd "$cost" \
      --arg subtype "$subtype" --argjson is_error "$(jq '.is_error // false' <<<"$out")" \
      --argjson num_turns "$(jq '.num_turns // 0' <<<"$out")" \
      --argjson duration_ms "$(jq '.duration_ms // 0' <<<"$out")" \
      --arg session_id "$(jq -r '.session_id // ""' <<<"$out")" \
      --argjson permission_denials "$denied" \
      --argjson usage_before "$usage_used" \
      --arg summary "$summary"
    reports+=$'\n\n'"<details><summary>#$id report</summary>"$'\n\n'"$(jq -r '.result // "" | .[0:20000]' <<<"$out")"
    if [[ "$denied" != "[]" ]]; then
      reports+=$'\n\n'"Denied: "$'\n'"$(jq -r '.[] | "- `" + gsub("`"; "\u2032") + "`"' <<<"$denied")"
    fi
    reports+=$'\n\n'"</details>"
  else
    cost=0
    subtype="no_json"
    summary="$(tail -c 300 <<<"$out")"
    record story --argjson story "$id" --argjson exit "$rc" --arg subtype "$subtype" --arg summary "$summary"
  fi
  lines+=("#$id $subtype, \$$cost: $summary")
done

spent="$(spent_today)"
notify "Tick $TICK_ID: ${#lines[@]} run(s), \$$spent of \$$DAILY_BUDGET_USD spent today"
body="**Tick $TICK_ID** - \$$spent of \$$DAILY_BUDGET_USD spent today"
for line in "${lines[@]}"; do
  body+=$'\n'"- $line"
done
log_to_issue "$body$reports"
printf '%s\n' "${lines[@]}"
