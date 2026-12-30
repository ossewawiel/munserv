---
name: operation-plan
description: Read and update the Operation V1 site, MunServ's project site - what is built, the roadmap, the proof, the diary, the library of every artifact, and the working plan with its steps. Use before starting a plan step, when a PR merges or blocks, when an exit is built or proven, when you create any artifact, and when a change makes the site's text untrue.
---

# The Operation V1 site

Site: https://claude.ai/artifact/3y9tTBbG7o2a7NLm8MnVut (slug `180967c2-2166-4a8f-9987-9dd46b8b6913`). It is how the user follows the project from anywhere, so it must be true today.

- `specs/site/` is the source: `index.html`, `site.css`, `site.js`, and `plan.js` with the milestones, their exits in plain words, and the steps with their prompts.
- The site's store holds everything that changes. Writing to it needs no publish.

A headless run (`claude -p`, the factory tick) has no tool for the store. There, print the `Plan:` line in the report and carry on. The next session with the artifact tools catches up: when `panel/now` is older than the newest merge on master, refresh the site before other plan work.

Before you start a step, list `steps` and `decisions` in the store (`db_list`) and read the step's prompt in `plan.js`.

## The store
| Document | Holds |
|---|---|
| `panel/now` | `headline`; the lists `busy`, `next`, `landed` and `waiting`, whose items have `title` and optionally `detail`, `url`, `action` and `command`; `updatedAt`, which the Overview shows as the site's age. |
| `panel/factory` | `text`: one or two sentences on the factory's last known state. |
| `panel/demo` | `text`: whether the demo is on now, for the page "Try the demo". `updatedAt` goes with it. Write it when you start or stop the demo. |
| `panel/road` | `phases`: the big phases, each with `name`, `when`, `state` (`done`, `now`, `next`, `later`) and `line`. |
| `panel/pace` | What the forecast is worked out from: `budget`, `costLow`, `costHigh`, `capPerDay`, the build `order`, and `basis`, the sentence that explains it. |
| `panel/proof` | `text`: the result of the newest North star run. |
| `milestones/<id>` | The counts and pieces of one roadmap part. `scripts/site-facts.py` writes it. `M7` holds a `guess` until it is planned; then add its milestone to that script. |
| `features/<id>` | One thing a person can use now: `where`, `title`, `line`, `icon`, `since`, `order`. |
| `diary/<day>` | What happened on a day, such as `2026-12-26`: `title`, and `items` with `text` and optionally `url`. |
| `library/<id>` | One page, design, report or tool: `kind` (`Start here`, `Designs`, `Reports and decisions`, `Guides`, `Live tools`), `title`, `line`, `url`, `icon`, `date`. |
| `steps/<id>` | `status` (`running`, `done`, `blocked`, `changed`), `note`, `updatedAt`. `ownerNote` is the user's note to you: read it before you work on the step and never overwrite it. |
| `exits/<id>` | One exit of `specs/requirements/v1.md`, such as `M4-2`, or a role journey, such as `R-ground-admin`: `state` (`built` or `proven`) and `proof`. |
| `decisions/<id>` | What the user decided. Read only. |

A step or exit with no document has not started. Merge into a document, with its current version; never replace it whole, except the `milestones` files from the script. `icon` is a Material Symbols name.

## When to write
- **You create an artifact for this project**, of any kind: its `library/<id>`, in the same turn. The library is how the user finds it again.
- **A PR merges:** in that same turn,
  1. `python3 scripts/site-facts.py --out <scratch folder> --since <last diary day>`, and write the `milestones` files it names (`db_write_files`).
  2. A line in today's `diary`, when a person would notice the change. Several technical PRs can share one line, or have none.
  3. The `features` document, when somebody can now do something new.
  4. `panel/now`: `landed`, `busy`, `next`, `waiting`, `updatedAt`.
  5. The step: `done` when its "Done when" check passed, `running` with what is left when it waits on the user, `blocked` with the reason. The user saying the check passed counts as passed.
- **You start a branch for a step:** the step is `running`. Add the PR number to the note when it opens.
- **An exit:** `built` when the code merged. `proven` only from the newest North star run on master; `proof` holds that run's detail and its link, and `panel/proof` gets the new totals. Never decide it yourself, and take `proven` back when a later run does. An exit with an open bug in `waits_on` (`specs/requirements/exits.yaml`) is not `built`. A `by_hand` exit is `proven` when the user says they saw it.
  ```bash
  run=$(gh run list --workflow north-star.yml --branch master --status completed --limit 1 --json databaseId --jq '.[0].databaseId')
  gh run download "$run" --name exits-result --dir <scratch folder>
  ```
- **The factory's cost or pace moves, or the build order changes:** `panel/pace`, from the reports in issue #239. Change `basis` with the numbers.
- **Something comes to wait on the user:** `waiting`, which holds only things that nobody else can do, each with its command or link. Take it off when it is done.

Write a step's note for the next session: what merged (PR, commit), what the check showed, what was not run. Write everything else for a reader who does not code: short sentences, what a person can now do, no file names, no technical terms. `domain/README.md` has the words.

## When the site itself changes
When a change alters a rule, tool or command that a step relies on, fix that step, its prompt, its "Done when" and every step that depends on it in `plan.js`, in the same turn. An exit that changes in `v1.md` changes in `plan.js` too.

Send the changed files to the same artifact (`publish_files`, with the live version as `base_version`), commit the source and say what changed. Open the site afterwards and look at the page you touched, on a phone width too.

Find a step by the id the user names, or by matching the prompt or branch name against `plan.js`. Say `Plan step: none` only when it has no match.
