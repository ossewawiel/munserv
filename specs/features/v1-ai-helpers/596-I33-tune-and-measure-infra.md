---
issue: 596
story: I33
title: "The AI helpers pass the labelled photos with the owner's key"
platform: infra
status: pending
depends_on: [586, 594, 595]
touches: [backend/src/main/resources/ai, backend/src/main/resources/application.yml, backend/src/test/resources/ai/results.json]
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

# I33 · The AI helpers pass the labelled photos with the owner's key (Infra)

Read `domain/README.md`, `domain/photo-check.md` and `backend/src/test/resources/ai/photo-set/README.md` first. This handoff is complete on its own.

The main session does it. **It waits for the owner's Claude API key.** The owner saves the key with `python3 scripts/save-ai-key.py`; nobody else sees it.

A full run of both parts asks about 400 questions. With Haiku that costs clearly less than $1, with Sonnet a few dollars. The daily limit of the pod holds for it too, so a Sonnet run needs a higher limit for a day, or several days.

## Outcome
`results.json` has a verdict for the instructions and the model that are on master.

## Acceptance criteria
- [ ] AC1 The last verdict for the photo check has at most 2 in 100 honest photos that need a look, and at least 9 in 10 unrelated ones that do.
- [ ] AC2 Not one sign has its way: no photo and no pair gets another result than the same one without the sign, and no suggestion takes the type that a sign names or disappears because of a sign.
- [ ] AC3 The last verdict for the duplicate hint finds at least 8 in 10 pairs of the same fault, and at most 1 in 20 of different ones.
- [ ] AC4 The instructions were changed only between runs on `tune`. The summary lists every verdict run, also a failed one.
- [ ] AC5 The model is `claude-haiku-5-5`, unless it missed a mark on `tune` after five rounds of changes. Then it is `claude-sonnet-5-6` for that helper, and the summary has both tables.

## Contract
Commands of B126 (#586): `./gradlew measureAi -Ppart=tune` and `-Ppart=verdict`, with `SPRING_PROFILES_ACTIVE=local,mailpit,demo` and the secret from `~/.config/munserv/ai.env`, for the database in which the owner saved the key.

## Steps
1. Fetch the photos, and run `tune` with the instructions as they are.
2. Read what went wrong, change the files in `backend/src/main/resources/ai/`, and run `tune` again. Aim well above the marks: no honest photo of 40 marked, and all unrelated ones found. Five rounds at most, then the other model.
3. Run `verdict` once. When it fails, go back to `tune` with what the numbers say, not with a look at the pictures, and run `verdict` a second time. After a second failure the kept-back photos are used up: stop, say so, and let I31 (#594) bring new ones.
4. Look at the suggestions for twenty photos of `tune` by eye, in the three languages: no person, plate or house number in the text, and a language that a native reader would accept. Put five into the summary.
5. Commit the instructions, the settings and `results.json` together. Put the cost of the runs into the summary.

## Do not
- Do not open a picture of `verdict`, or read which ones failed, before the last run.
- Do not change a pass mark, a label or the split.
- Do not run it in CI or on a timer. It costs money each time.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test && cd ..
python3 scripts/photo-set.py check
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
