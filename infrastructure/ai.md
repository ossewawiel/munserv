# AI service

The backend can ask Claude a question about pictures (`com.munserv.ai`, `domain/ai-helper.md`). Every question goes through `AiCalls`, which holds the pod's daily limit; so far only the test of the key asks one (`POST /api/v1/pod/ai/key/test`). What leaves the pod: `specs/privacy/processors.md`, the row Anthropic.

| Variable | Purpose | Default |
|---|---|---|
| `AI_KEY_SECRET` | Encrypts the AI keys that pod chiefs save: 32 bytes in Base64. Without it the backend runs, but no key can be saved. Any other value stops the start | unset |
| `AI_BASE_URL` | Where the AI service is. A test run points it at a fake | `https://api.anthropic.com` |
| `AI_INVENTED_DATA_ONLY` | `true` only for a pod without real residents, such as the demo: the helpers then run although the privacy notice does not name Anthropic | `false` |
| `ANTHROPIC_LOG` | Must stay unset. It asks Anthropic's libraries and tools to log what is sent, so the backend does not start while it is set | unset |

The API key is not a variable. Each pod has its own, which its pod chief saves (`/api/v1/pod/ai`), and the backend never reads one from the environment. The price of each model and how much it thinks stand under `munserv.ai.models` in `application.yml`.

## The secret for the AI keys
```bash
# Make one
openssl rand -base64 32
```
On the PC, one file holds the secret for every checkout: `~/.config/munserv/ai.env`. The console gives it to the development backend and to the showcase. Without the file both run, but no key can be saved.
```bash
# Make the file once; one that exists stays
python3 scripts/save-ai-key.py --init
```
Keep it with the pod's other secrets, not in the database and not beside its backups. To replace it, set the new one, restart the backend, and have the pod chief save the key again. Until then the account shows the key as `unreadable`.

## Try the helpers without a key
The development backend that the console starts asks `scripts/fake-ai.py` on port 8097, never the real service. `python3 scripts/dev-seed.py` saves a made-up key for it.
```bash
# Every photo is a photo of something else; start it again to change the answer
python3 scripts/fake-ai.py --background --photo-check unrelated
# All the choices
python3 scripts/fake-ai.py --help
# Stop it
python3 scripts/fake-ai.py --stop
```

## The real key of the showcase
The showcase asks the real service, and has no key until the owner saves one:
```bash
# Asks for the key without showing it, saves it and tests it
python3 scripts/save-ai-key.py
```
- Give the key a spend limit at Anthropic first. Everybody who opens the showcase can log in as its pod chief, and so can raise the daily limit or remove the key.
- A reset of the showcase (`scripts/showcase-reset.py`) drops its database, and with it the key and today's cost. Run the command again after a reset.
