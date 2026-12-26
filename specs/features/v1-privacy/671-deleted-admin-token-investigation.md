# Investigation: the token of a deleted administrator still works

Issue: #671 · Investigated 2026-12-26 on `20e929a` · Platform: backend · Fix handoff: `451-B53-deleted-account-tokens-backend.md`, criteria AC5 and AC6

## Problem
A pod chief deletes an administrator. Until the access token of that person expires, 15 minutes at most, it still opens the member list with names, phone numbers and addresses.

## Steps taken
1. Read #451, #498, #379, #658 with their records, and the domain files for administrator, member and personal data.
2. Followed a request through `JwtAuthenticationFilter`, `SecurityConfig`, `RoleAuthorizationAspect` and `SupportGrantActivityFilter`, and a refresh through `AuthService`.
3. Ran a scratch test on Testcontainers: a new sector admin, deleted through `DELETE /pod/administrators/{id}`, called six routes that need a login, one open route and the refresh. Then the same with a trial of the fix. The scratch files are not in this branch.

## Root cause
- `shared/security/JwtAuthenticationFilter.kt:33-56` checks the signature, the time and the kind of the token. It trusts the role in the token and never looks at the account.
- `shared/config/SecurityConfig.kt` guards `/api/v1/admin/**` with `hasRole("ADMIN")`, which the token itself answers. The other routes ask only for a login.

`@RequireRole` is safe: `RoleAuthorizationAspect` reads the row, and finds none that is not deleted. Support grants are safe too: `SupportGrantActivityFilter` looks at the grant on each call. Members have the same gap, which #451 closes.

## Evidence
| Call with the token of a deleted sector admin | Today | With the trial |
|---|---|---|
| `GET /admin/members` | `200`, names, phone numbers, addresses | `401` `ACCOUNT_DELETED` |
| `GET /admin/dashboard`, `GET /admin/reports/heat` | `200` | the same `401` |
| `GET /messages`, `GET /issues` | `200` | the same `401` |
| `GET /admins` | `403`, from `@RequireRole` | the same `401` |
| `POST /auth/refresh` | `401` `invalid_token` | the same as today |
| A login of somebody else, with the old token in the header | `200` | `200` |

The refresh was never open. `AuthService.refreshToken` looks for a member, so it refuses every administrator, deleted or not.

The trial had the filter for members and administrators, and not the refresh of a deleted member. The full suite ran 1428 tests with it, and 67 failed:
- 65 in six classes that mock `AdminRepository` or load only one controller. The handoff names them. With the stubs all of them pass.
- `OpenApiContractTest`, which rewrote its file with Windows line endings and the same content. It passes on the second run.
- `GroundAdminApplicationTest`, one case, which compares two times taken in a row (see the #267 record). It failed again alone, and no code of this trial is near it.

## Where the fix belongs
| | In #451 | A handoff of its own |
|---|---|---|
| Code | One more branch in a filter that #451 makes anyway, and one query | A second filter, or a second change of the same one |
| Reads per call | One | One, or two with two filters |
| Contract, `openapi.json`, `SecurityConfig` | Changed once | Changed twice |
| Order | #451, then #498 | #451, then this, then #498 |

**Chosen: in #451.** It is not built yet, and it is smaller. `depends_on` keeps #498 behind it, so no two stories change the filter at the same time. The filter is called `AccountStatusFilter` from the start, so #498 need not rename it.

The code is `401` `ACCOUNT_DELETED`, as for members. The portal ends the session on every `401`, so web needs no change. The app never logs an administrator in.

## Three traps that the trial showed
1. **The context does not start** when `SecurityConfig` injects the filter directly. The filter needs `JpaAdminRepository`, which needs the `PasswordEncoder`, which `SecurityConfig` makes. `@Lazy` solves it, as for `supportGrantActivityFilter`.
2. **A lazy filter cannot be the anchor of another one.** Spring Security registers the class of the proxy, and `addFilterAfter(…, AccountStatusFilter::class.java)` fails with "does not have a registered order". Both filters are placed after `JwtAuthenticationFilter`.
3. **The logins and the refresh must be left out.** The portal sends its stored token with a login too (`web/src/lib/api-client.ts`). After #658 a deleted administrator can be invited again. The old token in the browser would refuse the new login.

## Other handoffs that this changes
- #498 (B79): the name of the filter, and its AC3.
- #453 (B55): the name of the filter.
- #658: the old token gets `401` in place of `403` once #451 is in. Either may merge first.
- #379: no change. It closes the member routes by area, and refuses a deleted administrator with `403`. The filter answers first. Its own checks stay needed for administrators who are not deleted.
- `spec.md`: a token lives 15 minutes and a refresh token 7 days. The 24 hours and 90 days in `application.yml` are read by no code, as #395 says.

## Order
#451 waits for nothing. Then #498, #499 and #503. #397 and #448 change `SecurityConfig` as well; `touches` keeps them apart.

## Risk
Low to medium. Each call with a login reads one row by its primary key. A fault in the filter would touch every route, so the full suite is the gate.
