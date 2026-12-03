#!/usr/bin/env bash
# PreToolUse guard for Agent: refuse an implementer dispatch unless bob-core's own bob-doctor vouches for
# its gate in this checkout.
#
# bob-core (prject-bob) gates the implementers at SubagentStop from .bob/factory.json. From 0.6.0 its own
# dispatch guard refuses a gated dispatch on a broken manifest, below requires.bob-core, with no gate
# command, or when node cannot start. A bob-core that is not installed here, or is disabled, runs neither
# hook, so an implementer finishes ungated and nothing says so. A plugin that is not loaded cannot check
# itself, so the repo keeps this hook for that case (prject-bob docs/doctor.md, "What the core can't do";
# retro 2026-11-19, cluster 1).
#
# It judges nothing itself. It finds the bob-core install that counts for this checkout with the tick's
# lookup line (copied from prject-bob docs/doctor.md, tick:bash; scripts/test-guard-dispatch.py pins it to
# the copy in scripts/factory-tick.sh) and runs that copy's bob-doctor: installed for this checkout,
# enabled, at or above requires.bob-core, node, the manifest, the agent map. Any problem refuses, with
# doctor's lines and fixes.
#
# Gated: any subagent_type ending in "implementer" (backend-implementer, bob-kotlin:implementer).
# scripts/test-guard-dispatch.py pins that every agent in .bob/factory.json matches.
# Fail closed: no node, no claude CLI, a failing or unreadable plugin list, a lookup past
# GUARD_LOOKUP_TIMEOUT (8 s) or a doctor past GUARD_DOCTOR_TIMEOUT (18 s) refuses. Together they stay
# under the 30 s hook timeout, because Claude Code runs the tool when a hook outlives it.
# Doctor reads what is installed, not what this session loaded. A plugin installed after the session
# started is not loaded in it, so every refusal tells the model to dispatch no implementer in this session.
# Bash with no jq (the Windows laptop has none). Exit 2 blocks the call and returns the message to the model.
set -u

input=$(cat)
# A JSON string cannot hold an unescaped quote, so "subagent_type" followed by a quote and a colon
# only matches the real key, never text inside the prompt or description.
agent=$(printf '%s' "$input" | grep -o '"subagent_type"[[:space:]]*:[[:space:]]*"[^"\\]*"' | head -n 1 \
  | sed -E 's/.*:[[:space:]]*"([^"]*)"$/\1/')
case "$agent" in
  *implementer) ;;
  *) exit 0 ;;
esac
# From here on, any exit but 0 (pass) or 2 (refuse) is a refusal: Claude Code runs the tool on
# other codes.
trap 'rc=$?; if [ "$rc" -ne 0 ] && [ "$rc" -ne 2 ]; then echo "guard-dispatch: not dispatching $agent: the check stopped with exit $rc. Dispatch no implementer; report this to the user." >&2; exit 2; fi' EXIT

# deny <reason with its fix>
deny() {
  echo "guard-dispatch: not dispatching $agent: $1 Its stop gate is bob-core (.bob/factory.json), and it would finish ungated. Dispatch no implementer in this session, even after the fix: a running session does not load a plugin installed or updated after it started. Report this to the user with the fix." >&2
  exit 2
}

command -v node >/dev/null 2>&1 || deny "node is not on PATH, so bob-core's hooks and bob-doctor cannot start. Fix: install Node.js, then start a new session."

claude_bin=""
for c in "$(command -v claude 2>/dev/null)" "$HOME/.local/bin/claude" "$HOME/.local/bin/claude.exe"; do
  if [ -n "$c" ] && [ -x "$c" ]; then claude_bin="$c"; break; fi
done
[ -n "$claude_bin" ] || deny "the claude CLI is not on PATH, so the plugin list cannot be read. Fix: put claude on PATH for hooks, then start a new session."
# bob-doctor runs the plugin list itself; it must find the same claude.
PATH="$(dirname "$claude_bin")${PATH:+:$PATH}"
export PATH

# The lookup and doctor run from the checkout: the plugin list's "enabled" is the value for the cwd's project.
project="${CLAUDE_PROJECT_DIR:-$(pwd)}"
cd "$project" 2>/dev/null || deny "the checkout $project does not exist. Fix: start the session from the munserv checkout."

lookup_timeout="${GUARD_LOOKUP_TIMEOUT:-8}"
doctor_timeout="${GUARD_DOCTOR_TIMEOUT:-18}"
# A missing `timeout` exits 127, which also refuses.
list=$(timeout "$lookup_timeout" "$claude_bin" plugin list --json 2>/dev/null) \
  || deny "claude plugin list --json failed or ran past ${lookup_timeout}s. Fix: run claude plugin list --json and fix what it reports."
# Prints the install path of the bob-core that counts here, or one bob-doctor-style problem line on stderr.
bob=$(printf '%s' "$list" | node -e 'let s=``;process.stdin.on(`data`,(d)=>s+=d).on(`end`,()=>{let l=[];try{l=JSON.parse(s)}catch{}const P=require(`path`),w=process.platform===`win32`,n=(x)=>{const r=P.resolve(String(x)).replace(/[\\/]+$/,``);return w?r.toLowerCase():r},h=n(process.cwd()),R={local:0,project:1,user:2};const p=(Array.isArray(l)?l:[]).filter((x)=>x&&x.id===`bob-core@prject-bob`&&(x.scope===`user`||((x.scope===`project`||x.scope===`local`)&&typeof x.projectPath===`string`&&n(x.projectPath)===h))).sort((a,b)=>R[a.scope]-R[b.scope])[0];if(!p){console.error(`bob-doctor: bob-core@prject-bob is not in claude plugin list --json for this checkout (user scope, or project or local scope here), so its gate does not run here. Fix: claude plugin install bob-core@prject-bob`);process.exit(1)}if(!require(`fs`).existsSync(p.installPath+`/bin/bob-doctor`)){console.error(`bob-doctor: bob-core ${p.version} has no bob-doctor (it came in 0.5.0), so this tick cannot check its gate. Fix: claude plugin update bob-core@prject-bob`);process.exit(1)}process.stdout.write(p.installPath)})' 2>&1) \
  || deny "${bob:-the bob-core lookup failed with no output. Fix: run claude plugin list --json and fix what it reports.}"

doctor=$(timeout "$doctor_timeout" node "$bob/bin/bob-doctor" "$project" 2>&1)
rc=$?
case "$rc" in
  0) exit 0 ;;
  124) deny "bob-doctor ran past ${doctor_timeout}s. Fix: run bob-doctor and fix what it reports." ;;
  *) deny "$(printf '%s' "${doctor:-bob-doctor stopped with exit $rc and no output. Fix: run bob-doctor and fix what it reports.}" | tr '\n' ' ' | sed 's/ *$//')" ;;
esac
