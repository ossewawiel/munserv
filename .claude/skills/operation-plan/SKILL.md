---
name: operation-plan
description: Read and update the Operation V1 page, MunServ's progress panel and switchboard - steps, exits, decisions and the lists of what runs and what waits on the user. Use before starting a plan step, when a PR merges or blocks, when an exit is built or proven, and when a change makes the plan's text untrue.
---

# The Operation V1 page

Page: https://claude.ai/artifact/3y9tTBbG7o2a7NLm8MnVut. Source: `.critique/2026-10-28-factory-road-to-v1/plan.html`. The text and prompts live in the source; the state lives in the page's store.

A headless run (`claude -p`, the factory tick) has no tool for the store. There, print the `Plan:` line in the report and carry on; the next session with the artifact tools writes it.

Before you start a step, list `steps` and `decisions` in the store (`db_list`) and read the step's prompt in the source.

## The store
| Document | Holds |
|---|---|
| `steps/<id>` | `status` (`running`, `done`, `blocked`, `changed`), `note`, `updatedAt`. `ownerNote` is the user's note to you: read it before you work on the step and never overwrite it. |
| `exits/<id>` | One exit of `specs/requirements/v1.md`, such as `M4-2`, or a role journey, such as `R-ground-admin`: `state` (`built` or `proven`) and `proof`. |
| `panel/now` | `busy`, `landed` and `waiting` lists. Each item has `title`, and optionally `detail`, `url`, `action` and `command`. |
| `panel/factory` | One sentence on the factory's last known state. |
| `decisions/<id>` | What the user decided. Read only. |

A step or exit with no document has not started. Merge into a document, with its current version; never replace it whole.

## When to write
- **You start a branch for a step:** `running`. Add the PR number to the note when it opens.
- **A PR merges or blocks:** in that same turn, `done` when the step's "Done when" check passed, `running` with what is left when it waits on the user, `blocked` with the reason. The user saying the check passed counts as passed.
- **An exit:** `built` when the code merged. `proven` only from the newest North star run on master; `proof` holds that run's detail and its link. Never decide it yourself, and take `proven` back when a later run does. An exit with an open bug in `waits_on` (`specs/requirements/exits.yaml`) is not `built`. A `by_hand` exit is `proven` when the user says they saw it.
  ```bash
  run=$(gh run list --workflow north-star.yml --branch master --status completed --limit 1 --json databaseId --jq '.[0].databaseId')
  gh run download "$run" --name exits-result --dir <scratch folder>
  ```
- **Work starts, lands or comes to wait on the user:** `panel/now`. Keep `waiting` to things only the user can do, each with its command or link.

A note says what merged (PR, commit), what the check showed and what was not run.

## When the plan's text changes
When a change alters a rule, tool or command that a step relies on, fix that step, its prompt, its "Done when" and every step that depends on it in `plan.html`, in the same turn. Publish it to the same page, commit the source and say which steps changed.

Find a step by the id the user names, or by matching the prompt or branch name against the source. Say `Plan step: none` only when the source has no match.
