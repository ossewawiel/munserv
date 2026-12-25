---
issue: 423
story: PROOF-M2-5
title: "Prove exit M2-5: thumbnails are real files and links use the configured address"
platform: backend
status: pending
depends_on: [105, 398, 408, 409]
touches: [specs/requirements/exits.yaml, backend/src/test/kotlin/com/munserv/photos]
ui: false
user_facing: false
proves: "M2-5"
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: []
tests_added: []
---

# PROOF-M2-5 · Thumbnails are real files and links use the configured address (Backend)

Read `domain/README.md` and `domain/photo.md` first. Written for the `prover` agent, after the code has merged. You did not build this, and you do not fix it. It needs PR #393 on master: `specs/requirements/exits.yaml` and `scripts/check-exits.py`. If they are missing, end with `BLOCKED: #393 is not on master`.

## Outcome
Exit M2-5 is proven on master: "Thumbnails are real files (#105), and photo URLs come from a configured base URL."

## Acceptance criteria
- [ ] AC1 The `thumbnailUrl` of an uploaded photo gives a real JPEG that is smaller than the photo.
- [ ] AC2 Every photo link in the API starts with the configured address, for a photo from before the setting too.
- [ ] AC3 `python3 scripts/check-exits.py --prove M2-5` says `proven`.

## Contract
None changes. The setting is `PUBLIC_BASE_URL` (`munserv.public-address.base-url`).

## Steps
What the tests must show; how is yours to decide.
1. Through the real HTTP layer, database and photo store: upload a photo of 1600 by 1200, then get the path of its `thumbnailUrl`. The answer is `200` and `image/jpeg`. Decode it: its longest edge is 320, its shape is that of the photo, and it has fewer bytes than the photo.
2. Set the public address to one that no code holds, such as `https://photos.test.example`. Every link starts with it: in `POST` and `GET /issues/{issueId}/photos`, in `GET /issues`, `GET /issues/mine` and `GET /issues/{id}`, for the new photo and for the seed photos.
3. **Faults**, at least one per test, each a mistake a person could make. For example: the thumbnail link points at the photo, the thumbnail is never written, one of the links is built from `localhost`.
4. In the row `M2-5`, name the tests and faults and remove `missing`. The row waits on #105: PR #371 fixed it, but the issue is open. When it is still open, say so at the end.

## Do not
- Do not change app code. CI refuses a branch that changes the app and a proof together.
- Do not weaken a test that fails. A failure shows that the exit is not true: open a `type:bug` issue, put its number in `waits_on`, and say so.
- Do not name a test in the row that a building story wrote. Write your own, even where theirs looks the same.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintCheck test
cd .. && python3 scripts/check-exits.py --lint
python3 scripts/check-exits.py --separate origin/master
python3 scripts/check-exits.py --prove M2-5
```
The last command must print `M2-5: proven`. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
