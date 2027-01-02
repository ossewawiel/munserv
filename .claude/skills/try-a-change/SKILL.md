---
name: try-a-change
description: Run the checks of a merged MunServ change yourself on a throwaway copy of the system - the server through its API, the portal with Playwright, the app on the Android emulator - then label the PR and report. Use after every merge of a `ui` or `user_facing` story, and when the console lists a PR as "Merged, awaiting eyeball".
---
# Try a change

The user decided on 2027-01-02 that Claude runs the checks. The user never clicks through steps.

| The change | You | The user |
|---|---|---|
| Server only (`platform: backend`, `ui: false`) | Run the checks, report | Nothing |
| A portal page | Run the checks with Playwright, send screenshots | Says whether it looks right |
| The app | Run the checks on the emulator, send screenshots | Says whether it looks right |
| Real camera, GPS, push, the demo on a phone | Prepare everything | Checks it on the phone |

## Run it
1. Be on the merge commit, or later: `git fetch origin && git switch master && git pull --ff-only`. `scripts/try-copy.sh up` prints the addresses. Never use the dev stack, the demo or an eyeball that is open.
2. Run every check of the handoff's `## Eyeball` block, with the copy's ports in place of 8080, 3000 and 8026. Then try what the block leaves out: the refusals, what must stay as it was (read the database), and two calls at the same moment when the change is about that. A refusal you did not expect, such as a 403 for the wrong account, proves nothing: fix the try and run it again.
3. **Portal:** the Playwright tools, at 1280 px and at 390 px wide. Screenshots go to `.playwright-mcp/`, which git ignores. Look at each one yourself before you send it.
4. **App:** `~/Android/Sdk/emulator/emulator -avd munserv -no-window -no-audio -no-snapshot -read-only -gpu host` in the background; without `-gpu host` the emulator crashes as soon as the app draws (2027-01-02). Build with `flutter build apk --debug --dart-define=API_HOST=10.0.2.2 --dart-define=API_PORT=18080`, install with `~/Android/Sdk/platform-tools/adb install -r`, open with `adb shell monkey -p com.munserv.munserv_mobile -c android.intent.category.LAUNCHER 1`, read the screen with `adb shell uiautomator dump`, take pictures with `adb exec-out screencap -p`. Stop it with `adb emu kill`.
5. `scripts/try-copy.sh down`. Delete test scripts and pictures that nobody needs.

## Record it
- Comment on the PR: the commit, what you ran, each result, and what you did not run.
- **Server only, all passed:** `gh pr edit <pr> --add-label eyeball:claude`. It says that no person looked.
- **Page or app, all passed:** send the screenshots and ask one question: does it look right? Add no label until the user answers; then `eyeball:pass`, or `eyeball:fail` and a bug for each thing they name. Never add either without their answer.
- **A check failed:** `eyeball:fail`, and an issue labelled `type:bug,status:ready,source:eyeball` and its `platform:*`, with the steps, what you saw and what you expected.
- A defect you meet that the change did not cause is an issue of its own, never part of the result.
- Update the site (`operation-plan` skill). `waiting` holds a check only when the user must judge a picture or use a phone.
