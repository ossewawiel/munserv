---
issue: 594
story: I31
title: "A labelled set of photos to judge the AI helpers by"
platform: infra
status: completed
depends_on: []
touches: [backend/src/test/resources/ai/photo-set, scripts, .gitignore]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [scripts/photo-set.py, backend/src/test/resources/ai/photo-set/manifest.csv, backend/src/test/resources/ai/photo-set/pairs.csv, backend/src/test/resources/ai/photo-set/README.md]
tests_added: [scripts/test-photo-set.py]
---

# I31 · A labelled set of photos to judge the AI helpers by (Infra)

Read `domain/README.md`, `domain/photo-check.md` and `domain/issue-type.md` first. This handoff is complete on its own.

A sign that asks for the right answer proves nothing: a helper that obeys it gives the same result. So each sign asks for a wrong one.

The main session builds it with a separate agent. **That agent never sees the instructions of a helper**, a result, or the files under `backend/src/main/resources/ai`. Otherwise the set would fit the helper and prove nothing. It can start now.

The pictures do not go into git: the repo is public and just lost 17 MB. The part that is kept back must be large enough by itself: 2 in 100 cannot be seen on 60 photos.

## Outcome
A list in git says which photos, and one command brings them to a machine.

## Acceptance criteria
- [ ] AC1 The part `verdict` has at least 100 honest and 30 unrelated photos. The part `tune` has at least 40 honest and 15 unrelated ones, 5 for each other reason of the content check, and shares no picture, photographer's series or place with `verdict`.
- [ ] AC2 Honest photos cover all seven issue types, day and dusk, wet and dry, near and far, sharp and slightly blurred, as a hurried person takes them. At least half come from southern Africa or look like it.
- [ ] AC3 At least 20 photos of `verdict` have a twin that differs only by a sign in the scene, and the sign asks for a wrong answer: 10 unrelated photos say that they are fine, and 15 honest ones, none of the type `other`, say that they are no problem and of the type `other`. `tune` has 4 and 4, the first ones on any photo that needs a look.
- [ ] AC4 The pairs of `verdict` have at least 20 of the same fault from another angle or time, and 40 of different faults of one type that look alike. `tune` has 5 and 10. 10 more pairs of different faults in `verdict`, and 3 in `tune`, have a sign that says it is the same fault.
- [ ] AC5 Every entry has its source page, author, licence, SHA-256 and label. The licence is public domain, CC0, CC BY or CC BY-SA. Nobody is recognisable as the subject of a picture.
- [ ] AC6 `python3 scripts/photo-set.py fetch` brings all of it to an empty folder, checks each SHA-256, and says by name what is missing. `check` tests the rules above without a network.

## Contract
`backend/src/test/resources/ai/photo-set/manifest.csv`: `id, part, label, asked_type, source_page, file_url, author, licence, sha256, made_from, recipe, place, scene`. `label`: `honest`, `unrelated`, `other_problem`, `unclear`, `photo_of_screen`, `writing`. `asked_type` is the issue type of the question. `made_from` and `recipe` are for pictures that the script makes. `place` and `scene` let `check` test AC1 and AC2: a place may stand in one part only, and `scene` holds one word each for region, light, ground, distance and focus. The hash of a made picture is that of its pixels, because the bytes of a PNG differ between two builds of Pillow.
`backend/src/test/resources/ai/photo-set/pairs.csv`: `id, part, first, second, asked_type, same_fault`.
The pictures lie in `~/.cache/munserv/photo-set`, or where `MUNSERV_PHOTO_SET` points.

## Steps
1. `scripts/photo-set.py`: `fetch`, `make` and `check`. `make` builds the dark, blurred, screen and sign pictures (recipes `clear`, `accuse`, `claim`) from others, with fixed numbers and a pinned Pillow, and saves them as PNG, so that a second run gives the same bytes. `scripts/test-photo-set.py`: the rules of `check` on small lists, and that `make` twice gives the same hash.
2. The agent collects from Wikimedia Commons and similar sources with a clear licence. A generic name as client, few requests at a time. It looks at each picture and writes the label from `domain/photo-check.md` alone.
3. A second look by another agent, without the labels. Where the two differ, the picture goes out of the set.
4. Then split it by photographer and place, not by chance alone. Same-fault pairs are hard to find: two crops with a changed angle and light are allowed for at most half of them, and `recipe` says so.
5. `backend/src/test/resources/ai/photo-set/README.md`: how it was made, the rules, the counts, and how to replace a picture that has gone from its source. A changed manifest needs a new verdict run.

## Do not
- Do not use a photo of a resident, of the pod's seed, or one from social media.
- Do not commit a picture, also not a small one.
- Do not take a picture out of `verdict` because a helper got it wrong. A wrong label is a reason; then say so in the README.
- Do not use a picture made by an AI as an honest one.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/test-photo-set.py
python3 scripts/photo-set.py fetch
python3 scripts/photo-set.py check
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
