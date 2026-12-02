# .bob — the implementer gate's settings

`factory.json` tells bob's gate (the `bob-core` plugin, from the `prject-bob` marketplace) which agents it
holds and which command each one must pass before it may finish. It replaces the `Stop` hooks that used to
run `.claude/hooks/verify-platform.sh` from each implementer's frontmatter. That script stayed as a
rollback copy until the canary passed (5 of 5 handoffs clean on 2026-11-29, PRs #340–#344), then it was
removed. JSON has no comments, so they live here.

- **`agents`** maps munserv's own implementers to a bob pack name. The pack name only picks the key in
  `gates`; munserv does not install the packs.
- **`gates`** holds one gate per pack, run in the implementer's worktree. Node runs it through a shell:
  `command` through `/bin/sh` on Linux and macOS, `commandWindows` through `cmd.exe` on Windows (bob-core
  0.3.0 picks the one for the platform). Both keep the old `verify-platform.sh` order: an environment probe that
  asks for `BLOCKED: environment` when a tool is missing, then the platform's lint and tests (the web gate
  installs `node_modules` first in a fresh worktree). On Windows the web probe checks `pnpm`, not `mise`.
  Change a command in both forms.
- **Every gate also runs CI's handoff lint** (`scripts/lint-handoffs.py --cards --changed-since
  origin/master`) before the platform's lint and tests, with its own probe for `python3` and PyYAML.
  Implementers edit their handoff, and the platform gates never read it: on #55 (PR #325) the backend gate
  passed and CI failed on the same commit, on a handoff of 126 lines. `-X utf8` keeps Windows from reading
  the files as cp1252.
- **`requires`** is the oldest `bob-core` munserv works with (`"bob-core": "0.6.0"`, the first with the dispatch
  guard). What an older copy does with it: 0.6.0 and later refuse a gated dispatch below the floor (the guard);
  0.5.0 and later have `bob-doctor`, which reports a copy below the floor; 0.4.0 has neither and reads
  `requires` as an unknown key, so its gate blocks every subagent once with that error, not only an
  implementer, because it reads the manifest before it checks who is gated (prject-bob 6db3a82). It lets the
  agent go on the second identical stop, without running the gate command; 0.3.x ignores the key. Every
  munserv check runs `bob-doctor`, so a copy older than 0.5.0 has nothing to vouch for it: the tick,
  `/factory` and `guard-dispatch.sh` refuse its implementers, and every other subagent on 0.4.0 still pays one
  extra stop. Update every machine to 0.6.0. Raise the floor in a PR when munserv starts to need a newer
  feature, after every machine that runs implementers has updated.
- **`handback`** is the marker an implementer ends with to hand a story back (`BLOCKED: <reason>`, as the
  implementer cards and the `factory` skill use it). The gate lets an agent whose last message holds it
  stop without running.

The gate also keeps what the old `verify-platform.sh` did: it skips a gate that already passed on the same files,
and it lets an agent stop when it hits the same red twice in a row. It writes one JSON line per decision
to `$BOB_GATE_LOG`, which the tick sets to `~/.local/state/munserv-factory/bob-gate.jsonl`.

**Agents cannot edit the JSON here.** bob-core reads `factory.json` from the agent's own worktree, so an
implementer that could edit it could switch its own gate off. `.claude/settings.json` denies `Edit` and
`Write` on `**/.bob/**/*.json` in every session, worktrees included. Change `factory.json` by hand, in a PR.

**CI checks that the two lists agree** (`scripts/check-bob-factory.py`, in the domain job). It fails when a
key in `agents` has no `.claude/agents/<key>.md` (a renamed agent leaves its gate guarding a name nobody
dispatches), when an agent file named `*implementer` has no key (bob-core would never gate it), when a
pack name is not `bob-<name>` (bob-core rejects it and lets the agent go ungated), and when a key's pack
has no gate, a gate has no `command`, or `handback` is missing. Rename an implementer in both places in
one PR.

## Setup on every machine that runs implementers (once, as that user)

```bash
claude plugin marketplace add ossewawiel/prject-bob   # git credentials must reach the private repo
claude plugin install bob-core@prject-bob             # user scope: loads in headless runs; 0.6.0 or later
```

Then check it: `bob-doctor` in a session (bob-core puts it on the Bash tool's PATH), or
`node <installPath>/bin/bob-doctor` from a shell. It prints one `ok` line, or one line per problem with its fix
(prject-bob `docs/doctor.md`).

The tick then refreshes and updates `bob-core` before each run, runs `bob-doctor` from the checkout, records
the version from doctor's `ok` line in the ledger (`unknown` when the line does not name one), and stops with doctor's lines when it finds a problem: `bob-core` missing, disabled
or below `requires`, no `node`, a broken manifest, a mapped agent with no file. The implementers have no gate
of their own any more, so a tick that can't vouch for bob-core runs none. In a plain session, `/factory run`
and `/factory story` run `bob-doctor` before they dispatch an implementer.

Two hooks refuse an implementer dispatch on their own. **bob-core's guard** (from 0.6.0) refuses on a broken
manifest, below `requires`, with no gate command for the pack, or when `node` can't start. It can't see
bob-core missing or disabled, because then it doesn't run, and a plugin that is not loaded can't check itself
(prject-bob `docs/doctor.md`, "What the core can't do"). **`.claude/hooks/guard-dispatch.sh`** covers that
case, on every `*implementer` dispatch, in every session and in the tick's runs. It judges nothing itself: it
finds the install that counts for this checkout with the tick's lookup line (copied from prject-bob
`docs/doctor.md`; a test pins the two copies equal) and runs that copy's `bob-doctor`. Any problem doctor
reports refuses the dispatch, with doctor's lines. It fails closed: no `node`, no `claude`, a plugin list it
cannot read, a lookup past `GUARD_LOOKUP_TIMEOUT` (8 s) or a doctor past `GUARD_DOCTOR_TIMEOUT` (18 s)
refuses, inside the hook's 30 s timeout. Each check runs `claude plugin list --json` twice from the checkout
(once for the lookup, once inside doctor), about 2 s in all. It reads what is installed, not what the session
loaded, and a session does not load a plugin installed after it started: after a refusal, install the fix
and start a new session.
