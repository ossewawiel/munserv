---
issue: 595
story: I32
title: "The PC plays the AI service, and the showcase is ready for a real key"
platform: infra
status: completed
depends_on: [579]
touches: [scripts, infrastructure/ai.md]
ui: false
user_facing: false
proves: ""
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed: [scripts/fake-ai.py, scripts/save-ai-key.py, scripts/dev-seed.py, scripts/console/services.yaml, scripts/console/showcase.py, scripts/console/showcase_reset.py, infrastructure/ai.md, infrastructure/CLAUDE.md]
tests_added: [scripts/test-fake-ai.py, scripts/test-console.py]
---

# I32 · The PC plays the AI service, and the showcase is ready for a real key (Infra)

Read `domain/README.md`, `domain/ai-helper.md` and `infrastructure/CLAUDE.md` first. This handoff is complete on its own.

The main session builds it. The Eyeball checks of this milestone use it. The development backend talks to the fake service. The showcase talks to the real one, when the owner has saved a key.

`AI_KEY_SECRET` protects the saved key. It lives in one file on the PC, outside every checkout, so that all of them can read the same key.

## Outcome
A tester chooses what the AI service answers, and the owner saves the real key once.

## Acceptance criteria
- [ ] AC1 `python3 scripts/fake-ai.py` answers `POST /v1/messages` on port 8097 in the form of the real service, with token counts. By choice it finds a reason, suggests a type, finds a duplicate, refuses the key, has no credit, is slow or is down.
- [ ] AC2 The development backend that the console starts uses it, with the helpers on, as the pod has invented data. `python3 scripts/dev-seed.py` saves a made-up key when there is none, and leaves a saved one alone.
- [ ] AC3 The showcase uses the real address, has the same secret and the mark for invented data, and no key until the owner saves one.
- [ ] AC4 `python3 scripts/save-ai-key.py` asks for a key without showing it, saves it through the API of the showcase, tests it, and prints the result and the last four characters. The key is in no argument, no history and no file.
- [ ] AC5 Without the secret file, everything starts as before.

## Contract
`fake-ai.py [--background] [--photo-check REASON|none] [--suggest TYPE|none] [--duplicate N|none] [--refuse-key] [--no-credit] [--slow SECONDS] [--down] [--stop]`. A new start with `--background` takes the place of the one before, by its own process id file. Without a choice: no reason, `pothole`, no duplicate.

It knows the helper by the answer schema in `output_config.format`: `reasons` (B122 (#582)), `type` (B123 (#583)), `same_fault_image` (B124 (#584)). Anything else gets the text `yes`.

## Steps
1. `scripts/fake-ai.py` with the standard library, on `127.0.0.1`. `scripts/test-fake-ai.py`: each choice, and that a second start replaces the first. It keeps nothing of a request.
2. `~/.config/munserv/ai.env` with `AI_KEY_SECRET`, mode 600, made once by `scripts/save-ai-key.py --init` with `secrets.token_bytes(32)`; an existing file stays.
3. `scripts/console/services.yaml`: `backend` reads the file when it is there, and gets `AI_BASE_URL=http://localhost:8097` and `AI_INVENTED_DATA_ONLY=true`. The backend of the showcase, which `scripts/console/showcase.py` starts, gets the file and `AI_INVENTED_DATA_ONLY=true` only. `scripts/test-console.py` for both lines.
4. `scripts/dev-seed.py`: the made-up key, through `PUT /pod/ai/key`, only against a backend on `localhost:8080`. `scripts/save-ai-key.py`: `getpass`, port 8090 by default.
5. `infrastructure/ai.md`: the port, the file, and the two commands. A reset of the showcase (I40, #571) drops its database, and with it the key and today's cost: say here that the owner runs `save-ai-key.py` after a reset. When I40 is on master, its last line says so too.

## Do not
- Do not write the secret or a key into the repo, a log or a unit file.
- Do not let the showcase talk to the fake service. The owner would show invented answers without knowing it.
- Do not set `AI_INVENTED_DATA_ONLY` anywhere else. On a pod with residents it would go around the privacy notice.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
python3 scripts/test-fake-ai.py
python3 scripts/test-console.py
python3 scripts/dev-seed.py
python3 scripts/dev-seed.py
```
The database, Mailpit and the backend must run, started by the console. The second run of the seed prints only `already` lines. Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
