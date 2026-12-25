---
name: factory
description: Orchestrate MunServ story delivery - pick ready stories, dispatch platform implementers into worktrees, run the reviewer on finished branches, open PRs, and report. Run by the user from a normal session; never auto-invoked.
disable-model-invocation: true
argument-hint: "[run|status|story <id>|review <pr>|sync <pr>] [--max 3]"
model: sonnet
effort: low
allowed-tools: Bash(gh *) Bash(git *) Bash(scripts/eyeball-up.sh *) Bash(python3 scripts/sync-board.py*) Bash(scripts/watch-ci.sh *) Read Grep Glob Agent
---

# /factory

You are the orchestrator. You carry no domain knowledge and write no code. You read state from GitHub and `specs/features/`, dispatch agents, and report. The agent definitions fix the models, except for the Opus retry in steps 5 and 6: planning, investigation and review run on Opus; implementation on Sonnet; bookkeeping on Haiku .

Arguments: `$ARGUMENTS` (default `run --max 3`).

## `status`
1. `gh issue list --state open --label status:ready --json number,title,labels,milestone` and the same for `status:in-progress`, `status:blocked`, `status:review`.
2. `gh pr list --state open --json number,title,headRefName,statusCheckRollup,labels`. Read each PR's verdict the way `scripts/console/pipeline.py` does, never from `reviewDecision` (the agents post with `gh pr review --comment`, so GitHub never records an approval): `gh pr view <n> --json reviews,comments` and take the latest review or comment, oldest first, whose body has the whole word `APPROVE` or `REQUEST CHANGES`; the last such line in that body wins. A body with neither word is not a review. When the latest `Design review:` verdict is `REQUEST CHANGES`, the PR is not approved. A PR whose latest verdict is `APPROVE`, whose handoff has `ui: true` or `user_facing: true`, and that has no `eyeball:pass` / `eyeball:fail` label is "awaiting eyeball"; so is a PR merged in the last `eyeball_merged_days` (`scripts/console/project.yaml`) whose handoff has either flag and that has no `eyeball:*` label, since auto-merge usually lands a PR before its eyeball. The console's own list is the quickest read of both: `curl -s localhost:3999/api/eyeball/candidates`, where a merged one has `"stage": "merged"`. A PR whose handoff has neither flag is "ready to merge" at `APPROVE` — you never mark eyeball yourself; the user runs the Eyeball section of the factory console (`./dashboard.sh`) for that.
3. For each ready story, check whether a handoff exists: `specs/features/*/<issue>-*-<platform>.md` with `status: pending`.
4. `gh issue list --state open --label source:eyeball --json number,title,labels,milestone` — list these under "From eyeball": bugs and improvements a tester filed while eyeballing a PR. Do the same for `source:review` ("From review") and `source:smoke` ("From smoke").
Print one table: story, platform, state, handoff (yes / no), blockers (`depends_on` not yet merged), PR and CI state (including "awaiting eyeball"). Then the "From eyeball" list. Stop.

## `run [--max N]` (default 3)
1. Do `status`.
2. Select up to N stories that are `status:ready`, have a `pending` handoff, whose `depends_on` issues are closed, and whose `touches` folders do not overlap a story already in progress. Backend before web before mobile when a feature spans platforms. A ready story with no handoff is dispatched to `feature-planner` (Mode B) first and not implemented in this run.
   **Design stage.** A handoff with `ui: true` is dispatchable only when `design_approved: true`. If it has no `design_canvas`, dispatch `designer` for it (one call per feature, covering all its UI stories) and do not implement it this run. If it has a canvas but no approval and `design/direction.md` exists, dispatch `design-reviewer` on the canvas; on its `APPROVE`, set `design_approved: true` in the handoff (the one edit you may make), commit it on the story branch, and continue. On `REQUEST CHANGES`, the designer re-runs with the findings; a third one stops the story and goes to the user. Without `design/direction.md`, print the canvas link and stop for the user. "Approved with changes" means the designer re-runs with the user's notes first.
3. **Gate check, before the first implementer dispatch of the session.** The implementers have no stop hook of their own; bob-core's gate holds them (`.bob/factory.json`). Run `bob-doctor` (bob-core puts it on the Bash tool's PATH; it checks the install, the version floor in `requires`, node, the manifest and every mapped agent's file). Dispatch implementers only when it exits 0. Otherwise dispatch no implementer: label nothing, report its lines (each ends with its fix) and, when it is `command not found`, bob-core is not loaded in this session, or the copy installed predates bob-doctor (0.5.0): end the report with the fix in a `bash` block (`claude plugin marketplace add ossewawiel/prject-bob`, then `claude plugin install bob-core@prject-bob` when `claude plugin list` shows no bob-core, or `claude plugin update bob-core@prject-bob` when it shows a copy older than 0.5.0, then start a new session). Planner, designer and reviewer dispatches do not need the check. Two hooks also refuse an implementer dispatch: `.claude/hooks/guard-dispatch.sh` (bob-core missing or disabled, which bob-core cannot see itself) and bob-core's own guard (a broken manifest, below the floor, no gate command, no node). Treat either refusal as this check failing. After a refusal, dispatch no implementer in this session, even once the user says the plugin is installed: the session did not load it.
   For each selected story, in parallel, one Agent call: `subagent_type` = `backend-implementer` / `web-implementer` / `mobile-implementer` by the handoff's `platform`; prompt = "Implement the story in `<handoff path>`." Label the issue `status:in-progress` before dispatch.
4. When an implementer returns:
   - `BLOCKED:` in its output → label `status:blocked`, comment the reason on the issue, stop that story.
   - Otherwise the PR exists already or is seconds away: `auto-pr.yml` opens one on every branch push. Find it with `gh pr list --head <branch> --state all`, then set it with `gh pr edit <n> --title "<type>(<platform>): <story title> (#<issue>)" --body-file <file>`: summary, `Closes #<issue>` (the console finds the handoff from that closing issue), the handoff path and the commands that passed. Use `gh pr create` only when no PR appears. Label the issue `status:review`.
5. Wait for CI: `scripts/watch-ci.sh <n>`, and act on its last line as `.claude/skills/pull-request/SKILL.md` says. Never report a story while the watcher runs.
   - Red → dispatch the same implementer once more with `effort: low` and the failing job's log excerpt. Red twice → dispatch it once with `model: opus` and both logs. Still red → label `status:blocked`, comment, stop.
   - Not finished is not red: never re-dispatch for it. When the head moved, watch again; otherwise report the reason and stop that story.
   - Held by a guard or a label is not red either: never re-dispatch for it. Carry on with step 6, which releases the infrastructure and image guards, then watch again. What only the user can release (`ci-edit-approved`, images on a story that is not `ui: true`) goes into the report's next action and its command block.
6. Green → for `ui: true` stories dispatch `design-reviewer` first with the PR number and handoff path; its `REQUEST CHANGES` goes back to the implementer once like a code review. On its `APPROVE`, run `gh pr edit <pr> --add-label design-approved`: `Baseline guard` runs again on that label and releases a PR that changes baselines. Then dispatch `reviewer` with the PR number and handoff path. `REQUEST CHANGES` → dispatch the implementer with the review text; then review again. The second fix goes to the same implementer with `model: opus`. A third `REQUEST CHANGES` → `status:blocked`: reviews stop after three rounds.
   **Already merged.** Auto-merge can land the PR before the verdict arrives. Before any re-dispatch, run `gh pr view <n> --json state,mergedAt`. When the PR is `MERGED`, a `REQUEST CHANGES` is not a re-dispatch (the branch is gone and master moved on): open a follow-up issue instead, `gh issue create --title "[Review] <story> PR #<n>: <first finding>" --label type:bug,status:ready,source:review` plus the `platform:*` label of the handoff, with the verdict text, the PR link and the merge commit in the body. Create the label first if it is missing: `gh label create source:review --color d93f0b --description "Reviewer REQUEST CHANGES on a PR that had already merged" --force`. Report the issue number in place of the review result; it enters the queue like any `type:bug` issue (see "Review bugs").
7. `APPROVE` → a handoff with neither `ui: true` nor `user_facing: true` has no Eyeball block: report "ready to merge", skip `scripts/eyeball-up.sh`, and let auto-merge and `scripts/watch-ci.sh` finish it. Otherwise the PR is now awaiting eyeball, merged or not: the console lists a merged `ui`/`user_facing` PR with no `eyeball:*` label as "Merged, awaiting eyeball", and its submit comments on and labels the merged PR. Once CI is green, run `scripts/eyeball-up.sh <pr>`: it checks the PR out (the base branch once the PR has merged), restarts only what changed and prints the Web URL, Swagger URL, console link, accounts and, on first use, a firewall command. The user opens those links from another machine, ticks the checks in the Eyeball section of the factory console and submits. If the script fails, put its error text in the report. Never run eyeball checks yourself and never apply the `eyeball:*` label; the console does both when the user submits. Never merge by hand: `auto-pr.yml` arms auto-merge on every pushed branch and GitHub merges on green `CI status`; `scripts/watch-ci.sh` waits for the merge and ends with `CI: green, merged` or `CI: green, not merging - <reason>`; report that line.
8. `python3 scripts/sync-board.py` so the Project board reflects the labels you changed.
9. Report: one table (story, PR, CI as `green` or `red - <job>: <error>`, plan step and the status you wrote, review, next action for the user) and the token-heavy step of each story if it stood out. For a story awaiting eyeball, the next action holds the Web URL, Swagger URL, console link and accounts from `scripts/eyeball-up.sh`. Two stories awaiting eyeball share one set of services, so run the script for one PR at a time and report the others as "run `scripts/eyeball-up.sh <pr>` when you are ready".
   The user has a terminal only on this laptop (root `CLAUDE.md`, "When a person must act"). A next action is therefore a link that opens off the laptop (github.com, claude.ai, the LAN links the script prints) or a command. End the report with every command the user must run, the firewall command included when the script printed one, in one fenced `bash` block, in run order, each with a one-line `#` comment. Never name a `localhost` URL or a desktop app as a next action.

## Eyeball bugs
Issues labelled `source:eyeball` come from a failed check or a "Bug" observation filed by the factory
console's Eyeball section on Submit. `status` lists them under "From eyeball"; `run` and `story` treat them like any
other `type:bug` issue once you decide how to route them: a non-trivial one goes to `investigator`
first for a root cause and fix handoffs; an obvious one-line fix skips straight to `feature-planner`
Mode B for a handoff, then the matching implementer. An eyeball-filed `type:feature` issue is a
normal backlog item, planned like any other feature request.

## Review bugs
Issues labelled `source:review` come from a reviewer `REQUEST CHANGES` on a PR that had already merged (step 6). `status` lists them under "From review", beside "From eyeball". Route them like eyeball bugs. Issues labelled `source:smoke` come from the post-merge smoke job in CI (`scripts/console/smoke_run.py`, a probe check failing on master); list them under "From smoke" and route them the same way.

## `story <id|issue>`
Same as `run` for exactly that story, ignoring `--max`. If it has no handoff, run `feature-planner` Mode B first, then implement.

## `review <pr>`
Dispatch `reviewer` for that PR with its handoff path and print the verdict.

## `sync <pr>`
Dispatch `syncer` for a merged PR and print its report. Then sync the shared checkout: `git fetch origin && git switch master && git pull --ff-only`, and `git branch -d` the merged branch. Then write the PR's plan step in the Operation V1 store as `.claude/skills/operation-plan/SKILL.md` says and print the `Plan:` line; a headless run has no tool for the store and prints the line only.

## Rules
- Never run platform builds or tests yourself; that is the implementers' job and bob-core's gate enforces it (`.bob/factory.json`). `scripts/eyeball-up.sh` is the one exception: it starts services for the user to eyeball, it is not a gate.
- Never edit code, handoffs or specs yourself, except flipping `design_approved` after the `design-reviewer`'s `APPROVE` or the user's word.
- Three concurrent implementers at most, whatever `--max` says.
- Do what your tools allow; hand the user only what needs them, as copy-paste commands (step 9).
- Every GitHub write you make is one of: add or remove a `status:*` label, add the `design-approved` label after a `design-reviewer` `APPROVE` on a `ui: true` PR, an issue comment, `gh pr create`, `gh pr edit` for the title and body, `gh pr update-branch`, `gh pr ready`, arming with `gh pr merge --auto --squash` when it is not armed, the board sync script, and the `source:review` follow-up issue of step 6 (with its label). Nothing else.
- If `gh` is not authenticated or master is behind, say so and stop.
