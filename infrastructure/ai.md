# AI service

The backend can ask Claude a question about pictures (`com.munserv.ai`, `domain/ai-helper.md`). No route uses it yet. What leaves the pod: `specs/privacy/processors.md`, the row Anthropic.

| Variable | Purpose | Default |
|---|---|---|
| `AI_BASE_URL` | Where the AI service is. A test run points it at a fake | `https://api.anthropic.com` |
| `ANTHROPIC_LOG` | Must stay unset. It asks Anthropic's libraries and tools to log what is sent, so the backend does not start while it is set | unset |

The API key is not a variable. Each pod has its own, and the backend never reads one from the environment. The price of each model and how much it thinks stand under `munserv.ai.models` in `application.yml`.
