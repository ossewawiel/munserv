---
issue: 514
story: I26
title: "The laptop can send push once the owner has made a Firebase project"
platform: infra
status: completed
depends_on: []
touches: [infrastructure/docs, infrastructure/CLAUDE.md, scripts/console/services.yaml, scripts/console/project.yaml, scripts/console/showcase.py, .gitignore, specs/privacy]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [infrastructure/docs/push.md, infrastructure/CLAUDE.md, .gitignore, scripts/console/services.yaml, scripts/console/showcase.py, scripts/console/config.py]
tests_added: [scripts/test-console.py]
---

# I26 · The laptop can send push once the owner has made a Firebase project (Infra)

Read `domain/README.md`, `domain/message.md` (Push) and `domain/processor.md` first. This handoff is complete on its own.

Infra: the main session does this; there is no infra implementer. It comes first, because only the owner can make the project. B83 (#502) and M46 (#509) read what is set up here, and work without it.

## Outcome
The owner can do their part in one sitting, and nothing else has to change afterwards.

## Acceptance criteria
- [x] AC1 `infrastructure/docs/push.md` gives the owner every step in order: what to click in the browser of another machine, and the exact commands for the terminal of the laptop.
- [ ] AC2 (the owner's part is open) The key of the service account lies in `~/.config/munserv/firebase-service-account.json`, readable only for the owner's user. `google-services.json` lies in `mobile/android/app/`. Git ignores both names everywhere in the repository.
- [x] AC3 The development backend and the showcase backend both get the path of the key. Without the file they start as before.
- [x] AC4 A build of the app from a worktree of the console or of the showcase finds `google-services.json` when the main checkout has it, and works without it when not.
- [x] AC5 The page says how to check that push works, how to replace the key and how to turn push off.

## Contract
The server reads `FCM_SERVICE_ACCOUNT_FILE`, a path. Empty, or a file that is not there: push is off. The app reads `mobile/android/app/google-services.json` at build time.

The app's id is `com.munserv.munserv_mobile`. Firebase fixes it with the registration, so a new id means a new registration.

## Steps
1. `infrastructure/docs/push.md` (new), in this order:
   1. In a browser, at `https://console.firebase.google.com`: make a project, and turn Google Analytics off when it asks.
   2. Add an Android app with the package name `com.munserv.munserv_mobile`. Download `google-services.json`. Skip the steps on Gradle; the code has them.
   3. Project settings, Service accounts, Generate new private key. The file that comes is a password: it can send push to every phone of the pod.
   4. Copy both files to the home folder of the laptop with `scp`, and delete them on the other machine.
   5. On the laptop, one `bash` block: make `~/.config/munserv` with mode 700, move the key there under its name with mode 600, move the other file to `mobile/android/app/`.
   6. Start the backend again, and look for the line `Push is on` or `Push is off`. Install the app again; a build from before has no Firebase.
   7. A second list: a new key (make one, replace the file, restart, delete the old key in the console), and off (move the file away, restart).
   Check each name of a menu against Google's current pages while you write, and put the date on the page.
2. `.gitignore`: `google-services.json` and `*service-account*.json`, without a path. Prove it with `git check-ignore`.
3. `scripts/console/services.yaml`, `backend`: `FCM_SERVICE_ACCOUNT_FILE="$HOME/.config/munserv/firebase-service-account.json"` in `start`. `scripts/console/showcase.py`, `backend_command`: the same. Tests: `scripts/test-console.py` looks for it in both commands.
4. `scripts/console/project.yaml`: `local_files` with today's default list from `config.py` and `mobile/android/app/google-services.json`. The console copies it to a checkout that lacks it; see that the showcase's worktree gets it too, or copy it in `start_build`. Test: `scripts/test-console.py`.
5. `infrastructure/CLAUDE.md`: a row for `FCM_SERVICE_ACCOUNT_FILE` and a link to the page. The card holds at most 80 lines and has 80, so put two rows together.
6. `specs/privacy/processors.md`, when I23 (#465) has written it: the row FCM gets an installation id, and the id and state of an issue, and no text; the host `fcm.googleapis.com` and `oauth2.googleapis.com`. When it is not there, write this into #465 as a comment.

## Do not
- Do not put the project id, a key, a sample key or a screenshot with either in the repository.
- Do not put the key in an environment variable or in `application-local.yml`. A path is enough, and a file has rights.
- Do not send the owner to a page on the laptop. They have a terminal there and no browser.
- Do not set up a second project for tests. The tests make their own key and call nobody.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/lint-handoffs.py --cards
scripts/test-in-container.sh scripts/test-console.py
git check-ignore mobile/android/app/google-services.json firebase-service-account.json
python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
