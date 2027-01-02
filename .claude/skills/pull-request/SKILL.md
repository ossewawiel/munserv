---
name: pull-request
description: Take a MunServ branch from push to merged - set the PR text, watch CI, read the watcher's last line, release each guard the right way, and clean up after the merge. Use before every push, whenever `scripts/watch-ci.sh` ends, and when a PR is held, behind or red.
---

# From push to merged

## 1. Push
`.github/workflows/auto-pr.yml` opens a PR on every branch push and arms `gh pr merge --auto --squash --delete-branch`. GitHub merges as soon as `CI status`, `CI edit guard`, `Infra review guard`, `Baseline guard` and `Hold guard` pass, often within seconds of green CI.

- Set the title and body with `gh pr edit <n>`. The body has a summary, `Closes #<issue>`, the commands that passed and `Plan step: S<nn>` (or `none`).
- A step must happen before the merge (an attended run, a review)? Add `hold` in the same turn as the push, with a PR comment saying why. Remove it with `gh pr edit <n> --remove-label hold`. Only whoever added a hold, or the owner, removes it.
- A draft stays unarmed. `gh pr ready <n>` arms it; do that only when nothing else waits on the draft.

## 2. Watch
Start `scripts/watch-ci.sh <n>` in the background in the same turn as the push. Do not use `gh pr checks --watch`: it exits green while new runs are pending. Report its `CI:` line, never a single `gh pr view`. While it runs, the line is `CI: watching`.

| Last line | Do this |
|---|---|
| `CI: green, merged` | Go to step 4. |
| `CI: red - see the failed jobs above` | Report it as `CI: red - <job>: <error>`, from the log tail above that line. Fix it on the same branch when the fix is in scope, push, watch again. Otherwise report the job, step and error. |
| `CI: not finished - <reason>` | Not red. When it names a run, look with `gh run view`; when the head moved, watch again. Otherwise report the reason. |
| `... behind master` | `gh pr update-branch <n>`. Never rebase a pushed branch: that needs a force push. Watch again. |
| `... conflicts` | Merge `origin/master` into the branch, resolve, run the gate and push. In `/factory`, the story's implementer does this. Watch again. |
| `... draft` | `gh pr ready <n>`, when nothing else waits on it. |
| `... held by infra review guard` | Step 3, review. |
| `... held by baseline guard` | Step 3, images. |
| `... held by CI edit guard` | Step 3, CI files. |
| `... held by the hold label` | Report the reason from the PR's comments. Leave the label unless you added it. |
| `... auto-merge not armed` | `gh pr merge <n> --auto --squash`, only when `autoMergeRequest` is empty. |
| still open after 90 seconds | Report `mergeStateStatus` and the check that blocks. |

A failed guard is not a red build: never re-dispatch an implementer for it. Never write "waits on your merge".

## 3. Release a guard
After each release, watch again.
- **Review** (`Infra review guard`): a change to `backend/`, `web/` or `mobile/` (their `.md` files aside), to the proof of an exit (`specs/requirements/exits.yaml`, `scripts/check-exits.py`, `scripts/test-showcase*.py`), or to `scripts/watch-ci.sh`, `scripts/factory-tick.sh`, `.claude/hooks/` or `.github/workflows/`. Dispatch the `reviewer` agent on the PR. Its `APPROVE` posts `Reviewer verdict: APPROVE <full head sha>` and adds `infra-reviewed`, which starts the check. The label alone releases nothing. The verdict still counts after `gh pr update-branch`, unless master moved the lines of a file you changed; any other push needs a new one. After `REQUEST CHANGES`, fix on the same branch, push and dispatch it again.
- **Images:** a change under `web/e2e/visual/__screenshots__/` or a PNG under `mobile/test/goldens/`. When the handoff says `ui: true`, dispatch the `design-reviewer`, and after its `APPROVE` add `design-approved`. On any other PR there is no design to compare, so end your message with the label command for the user.
- **CI files:** a change under `.github/workflows/` or `.github/actions/`. The owner reads the diff and runs `gh pr edit <n> --add-label ci-edit-approved`. End your message with that command. A new push removes the label, so finish the PR first. Agents share the owner's login, so this rule rests on you and on `guard-git.sh`.

Reviews stop after three rounds: the guard never releases a PR with three `REQUEST CHANGES`. Label the issue `status:blocked` and say what the reviewer and the builder disagree on.

## 4. After the merge, in the same turn
1. `git fetch origin && git switch master && git pull --ff-only`, then `git branch -d <branch>`. A session that starts on a stale branch works from old code.
2. The handoff has `ui: true` or `user_facing: true`? Run its checks: `try-a-change` skill.
3. Update the plan (`operation-plan` skill): the step, its exits and the `panel/now` lists.
4. End the message with the two lines, for example `CI: green, merged` and `Plan: S42 running - waits on your look at the pictures`. The other forms are `Plan: S42 done`, `Plan: S42 blocked - <reason>` and `Plan: no step`.
