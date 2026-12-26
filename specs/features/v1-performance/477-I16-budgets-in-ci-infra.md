---
issue: 477
story: I16
title: "CI checks the speed budgets on every PR"
platform: infra
status: pending
depends_on: [473, 474, 475, 476]
touches: [.github/workflows/ci.yml, scripts/test-ci-status.py, CONTRIBUTING.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# I16 · CI checks the speed budgets on every PR (Infra)

The main session builds this story. **It holds every workflow edit of the milestone.** `ci-edit-guard.yml` holds the PR until the owner has read the diff and released it.

It comes after the stories that bring the portal under its budgets. Before that, the job would turn every PR red. W36 (#473) made the command; it prints the table and exits 1 when a row is over its limit.

## Outcome
No PR can make the first visit slow without somebody seeing it.

## Acceptance criteria
- [ ] AC1 CI runs `pnpm budgets` on every PR, whatever the PR changes. The table stands in the run summary and in the log.
- [ ] AC2 A row over its limit fails the job, and with it `CI status`.
- [ ] AC3 `scripts/test-ci-status.py` proves that a failed budget job fails `CI status`.
- [ ] AC4 The job has read rights only and stops after 10 minutes.
- [ ] AC5 `CONTRIBUTING.md` names the command.

## Contract
Exit M3-1: "CI prints the budget table on every PR: initial route at 200 KB gzip or less, dashboard LCP at 2.5 s or less, CLS at 0.1 or less on a mobile profile."

## Steps
1. `.github/workflows/ci.yml`: a job after `web`, without `needs` and without `if`, so that no path filter can skip it:
   ```yaml
   budgets:
     name: Speed budgets
     runs-on: ubuntu-latest
     timeout-minutes: 10
     defaults:
       run:
         working-directory: web
     steps:
       - uses: actions/checkout@v4
       - uses: pnpm/action-setup@v4
         with:
           version: 10
       - uses: actions/setup-node@v4
         with:
           node-version: '24'
           cache: pnpm
           cache-dependency-path: web/pnpm-lock.yaml
       - name: Install
         run: pnpm install --frozen-lockfile
       - name: Measure the first visit
         # `shell: bash` turns on pipefail, so a failed budget is not hidden by tee.
         shell: bash
         run: pnpm --silent budgets | tee -a "$GITHUB_STEP_SUMMARY"
   ```
   The runner brings Google Chrome, and `chrome-launcher` finds it.
2. The same file, `ci-status`: add `budgets` to `needs`, to the `echo` line and to the `for r in` list.
3. `scripts/test-ci-status.py`: a test that `budgets="failure"` gives exit code 1. The job never depends on `changes`, so it does not go in `PLATFORMS`.
4. `CONTRIBUTING.md`: a row for `pnpm --dir web budgets` in the table of gates.
5. On the PR, read the table of three runs of the job (`gh run rerun`). When a row passes with less than 10% to spare, say so in the PR, with the numbers. The runner is slower than the planner's machine, which measured 179 KB, 2.0 s and 1.9 s.
6. To see it fail, push one commit with a static import of `IssueMapPage` in `web/src/App.tsx`, read the red job, and push a commit that takes it out. Link that run in the PR.

## Do not
- Do not post the table as a comment on the PR. That needs a token with write rights in a job that runs the PR's own code, and such a token can also set the labels that the guards read.
- Do not raise a limit when CI is slower. Open a `type:bug` issue with the numbers and tell the owner.
- Do not add `continue-on-error`, and do not put a path filter on the job.
- Do not add the `ci-edit-approved` label.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/test-ci-status.py
pnpm --dir web budgets
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
