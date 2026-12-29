# AI service

The backend can ask Claude a question about pictures (`com.munserv.ai`, `domain/ai-helper.md`). No route asks it a question yet. What leaves the pod: `specs/privacy/processors.md`, the row Anthropic.

| Variable | Purpose | Default |
|---|---|---|
| `AI_KEY_SECRET` | Encrypts the AI keys that pod chiefs save: 32 bytes in Base64. Without it the backend runs, but no key can be saved. Any other value stops the start | unset |
| `AI_BASE_URL` | Where the AI service is. A test run points it at a fake | `https://api.anthropic.com` |
| `ANTHROPIC_LOG` | Must stay unset. It asks Anthropic's libraries and tools to log what is sent, so the backend does not start while it is set | unset |

The API key is not a variable. Each pod has its own, which its pod chief saves (`/api/v1/pod/ai`), and the backend never reads one from the environment. The price of each model and how much it thinks stand under `munserv.ai.models` in `application.yml`.

## The secret for the AI keys
```bash
# Make one
openssl rand -base64 32
```
Keep it with the pod's other secrets, not in the database and not beside its backups. To replace it, set the new one, restart the backend, and have the pod chief save the key again. Until then the account shows the key as `unreadable`.
