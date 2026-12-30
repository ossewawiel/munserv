# API Contract Guide

## Contract

- Base URL: `/api/v1`.
- [`openapi.json`](openapi.json) is the source of truth for routes, parameters and bodies. The backend generates it from the controllers. Never edit it by hand.
- Swagger UI: `http://localhost:8080/swagger-ui.html`.
- Deep link to one operation: `http://localhost:8080/swagger-ui/index.html#/<Tag>/<operationId>`. Write a space in a tag as `%20`.

## Changing the contract

1. Annotate the controller and the DTO.
2. Run `cd backend && ./gradlew test --tests '*OpenApiContractTest*'`. A stale file is rewritten and the test fails.
3. Review the diff of `openapi.json` and commit it.
4. Run the command again. It must pass.

CI fails when the committed file differs from what the code generates.

On a merge conflict in `openapi.json`, take either side and regenerate.

## Naming

Every route has an explicit `@Operation(operationId = ...)`, in lowerCamelCase `<verb><Noun>` with no underscores. Use `list` for a collection and `get` for one item. The noun names the resource.

Every route has at least one tag.

## Pod configuration lists

- Wards come from `GET /pod/wards` (`listPodWards`, pod_admin or higher): `{ items: [{ id, name }] }`, ordered by name; `items` is empty for a pod without wards.
- Sectors come from `GET /sectors` (`listSectors`).
- `GET /pod/status` holds setup progress only.

## Error conventions

401 `UNAUTHENTICATED`: no, expired or invalid token; 403: authenticated but not allowed.

401 `ACCOUNT_DELETED`: the token of a deleted member or administrator, on every route but the logins and the refresh. `POST /auth/refresh` with the refresh token of a deleted member answers 401 with `{ error: "account_deleted", message }`.

403 `ACCOUNT_SUSPENDED`: the token of a suspended member, on the same routes. A new login does not help. `POST /auth/refresh` with the refresh token of a suspended member answers 403 with `{ error: "account_suspended", message }`.

The error bodies differ by area until [#246](https://github.com/ossewawiel/munserv/issues/246) closes:

| Body | Where |
|---|---|
| `{ error: { code, message, details? } }` | The target form |
| `{ code, message }` | Pod Settings, Pod Administrators, Wards, Support Access |
| `{ error, message }` | Authentication |
| `{ messages: string[] }` | Support Access validation |

A revoked or expired grant token gets 401 `UNAUTHENTICATED`. A token with no grant gets 403 `not_support_grant`.

## Sending again

A client may give the id of what it creates, so that it can safely send the request again. The same id returns the first result with `200`.

## Known gaps

The old hand-written contract documented these routes, but they were never built:

- `POST /auth/verify`
- `GET /members/{id}/issues`
- `GET /members/me/notification-settings` and `PATCH /members/me/notification-settings`; mobile calls both

## History

The old hand-written contract: `git show bd32a4b:specs/contracts/api.md`.
