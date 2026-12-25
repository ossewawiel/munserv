# Infrastructure Requirements

Stories for scripts, the factory console and CI. Ids are `I*`, labels `platform:infra`. The
factory has no infra implementer: the main session implements these stories directly.

## Quick Login Stories

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I1 | As a developer, I can generate the quick-login build input from `scripts/console/accounts.yaml` so that demo builds list the real dev accounts with nothing copied by hand | `domain/demo-account.md` and a `language.yaml` entry; domain validation passes ǀ Quick-login accounts carry `group`; `super_user` has none; John gains `first_name` ǀ `scripts/demo_accounts.py web` prints the web accounts as JSON ǀ `scripts/demo_accounts.py mobile --out <file>` writes `{"DEMO_ACCOUNTS": "<json array>"}` ǀ Entries `{group, name, email, password}` ordered by group then name ǀ Output file name gitignored ǀ Unit tests in CI's guardrails job | 🟢 Done | [#205](https://github.com/ossewawiel/munserv/issues/205) |
| I2 | As a tester, I get quick login on the showcase and eyeball stacks without setting anything, so that I can switch roles in one pick | Showcase build passes the web input to `pnpm build`; :4000 shows the dropdown ǀ Eyeball web on :3000 starts `pnpm dev` with the web input ǀ Phone installs (`i`, `s`) and `flutter run` pass `--dart-define-from-file` with a fresh file ǀ Hand-run builds without the input show no dropdown ǀ `git status` clean after a build ǀ Console tests cover the env and build commands | 🟢 Done | [#207](https://github.com/ossewawiel/munserv/issues/207) |
| I3 | As the project, CI fails when a production build contains a demo account, so that dev credentials never ship | `scripts/check-no-demo-accounts.py <path>` exits non-zero naming file and account, APKs included ǀ Web job scans `web/dist`, mobile job scans the debug APK ǀ Test: planted bundle fails, clean passes ǀ CI green on the PR | 🟢 Done | [#206](https://github.com/ossewawiel/munserv/issues/206) |
| I4 | As an operator, the showcase build refuses to run while the showcase worktree is behind origin/master, so that the showcase never builds stale code by mistake | `POST /api/showcase/build` fetches, then answers 409 "Update the showcase first: it is behind origin/master" when HEAD is not origin/master ǀ Current HEAD or no worktree yet: build starts as today ǀ Failed fetch: 409 with the git error ǀ A running build job is returned without a fetch ǀ TUI `b` shows the refusal; a TUI test proves it ǀ Console tests cover behind, current, missing; console and TUI tests pass | 🟢 Done | [#224](https://github.com/ossewawiel/munserv/issues/224) |

## Photos That Survive Stories (v1 milestone M2)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I15 | As a developer, I can start a photo store with the other services, so that the backend keeps photos the same way here as on a real host | `docker compose up -d` in `infrastructure/docker` starts `photo-store` on `127.0.0.1:9010`, and Docker reports it healthy ǀ The buckets `munserv-dev` and `munserv-demo` each hold the 12 seed photos that migration V009 names. Photos are still there after `docker compose down` and `up` ǀ The console starts the photo store before the backend, also when the database already runs. The showcase refuses to start its backend while the store is down, and says which service to start ǀ The console starts the backend with `PUBLIC_BASE_URL` set to the address a tester's browser uses, on port 8080, and the showcase does the same on its own port ǀ The infrastructure card lists the service, its port, `PUBLIC_BASE_URL` and the `S3_*` variables, and no longer lists `R2_*` | 🟢 Done | [#407](https://github.com/ossewawiel/munserv/issues/407) |

## Fast First Visit Stories (v1 milestone M3)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I17 | As a visitor, I see the same street map behind the portal and the app without waiting for a 17.8 MB picture, so that the first visit is quick | The background looks the same in the portal and in the app: the same map, the same part of it and the same tint ǀ Each map file is 150 KB or less, and a browser or a phone loads one of them ǀ The portal shows the map in a browser that does not know AVIF ǀ The two 17.8 MB files and the unused screenshot in `mobile/assets` are gone ǀ The PR shows pictures from before and after with the difference in numbers. No visual or golden baseline changes, or the project owner approves the ones that do | 🔴 Pending | [#476](https://github.com/ossewawiel/munserv/issues/476) |
| I16 | As the project, CI fails a change that makes the first visit too slow, so that the budgets hold after this milestone | CI runs `pnpm budgets` on every PR, whatever the PR changes. The table stands in the run summary and in the log ǀ A row over its limit fails the job, and with it `CI status` ǀ `scripts/test-ci-status.py` proves that a failed budget job fails `CI status` ǀ The job has read rights only and stops after 10 minutes ǀ `CONTRIBUTING.md` names the command | 🔴 Pending | [#477](https://github.com/ossewawiel/munserv/issues/477) |

## Wards, Sectors and Boundaries Stories (v1 milestone M4)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I20 | As a tester, I have demo sectors with boundaries and one inside a ward, so that ward accounts have an area to work in after #254 | After `scripts/dev-seed.py`, the pod, Test Ward North and both demo sectors have a boundary ǀ `Ward 42 - Northcliff` lies in Test Ward North, and `Ward 43 - Fairlands` in no ward ǀ The demo ward admin can open an issue of Northcliff and change its state, and gets `403` for one of Fairlands ǀ A second run changes nothing, and a boundary that a person changed stays | 🔴 Pending | [#440](https://github.com/ossewawiel/munserv/issues/440) |
| I21 | As a tester, I can start the portal on an empty database with one command, so that I can walk through the setup of a new pod myself | `scripts/fresh-pod.sh up` starts a new empty database and a backend on port 8080 without the local profile, and prints the super user's login ǀ The mails of that pod arrive in Mailpit, and the portal of the development stack works with it ǀ `scripts/fresh-pod.sh down` stops both and removes the database. The development database is never touched ǀ When port 8080 is in use, `up` stops and says so | 🔴 Pending | [#441](https://github.com/ossewawiel/munserv/issues/441) |

## Privacy Pack (POPIA) Stories (v1 milestone M6)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I23 | As the responsible party of a pod, I can see every company that gets our members' data, so that the lawyer can judge each one | `specs/privacy/processors.md` has one table with a row for the host, the mail provider, Google Play's tester lists, FCM, OpenStreetMap tiles, Nominatim, Google Fonts and Anthropic. ǀ It has a row for each further processor that the code or the plan uses: the photo store, the backup storage, location services on the phone and in the browser, Google's Android backup, Cloudflare, the alert and uptime service, and GitHub. ǀ Each row has a status and an s72 ground. Each ground is `open`. ǀ Every outside host that the portal and the app call stands in the table, word for word. ǀ Each point that needs a lawyer is marked `LAWYER`, and the page makes no claim about what the law allows. | 🔴 Pending | [#465](https://github.com/ossewawiel/munserv/issues/465) |
| I24 | As the operator of a pod, I can follow written steps when data leaks or a backup is restored, so that members hear about it in time and erased people stay erased | `specs/privacy/breach-procedure.md` says what to do in order: stop the leak, keep the evidence, find out what and who, decide, tell the regulator, tell the members, write down what happened. ǀ It names section 22, the Information Regulator's eServices portal for the notice to the regulator, and an email to each member's address for the notice to the members. ǀ It gives the exact commands for the list of email addresses, for all members and for one sector, and says how the list is protected and deleted. ǀ It has a draft of both notices with open fields, in English, marked as a draft. ǀ `specs/privacy/restore-procedure.md` says how to erase again, after a restore, everybody who was erased since that backup. ǀ Each point that needs a lawyer or the responsible party is marked `LAWYER` or `RESPONSIBLE PARTY`. | 🔴 Pending | [#466](https://github.com/ossewawiel/munserv/issues/466) |

## Messages by Push and Account Email Stories (v1 milestone M8)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I26 | As the owner of a pod, I can follow written steps that give the pod its push account, so that no key ever lands in git | `infrastructure/docs/push.md` gives the owner every step in order: what to click in the browser of another machine, and the exact commands for the terminal of the laptop. ǀ The key of the service account lies in `~/.config/munserv/firebase-service-account.json`, readable only for the owner's user. `google-services.json` lies in `mobile/android/app/`. Git ignores both names everywhere in the repository. ǀ The development backend and the showcase backend both get the path of the key. Without the file they start as before. ǀ A build of the app from a worktree of the console or of the showcase finds `google-services.json` when the main checkout has it, and works without it when not. ǀ The page says how to check that push works, how to replace the key and how to turn push off. | 🔴 Pending | [#514](https://github.com/ossewawiel/munserv/issues/514) |

## Ward and Sector Dashboards Stories (v1 milestone M9)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I30 | As a tester, I can open every dashboard with data in each panel, so that I judge the page and not an empty box | After `scripts/dev-seed.py`, `GET /admin/dashboard` for the pod, for Test Ward North and for Northcliff has a number above 0 at fixed this month and an average days to fix, and no empty list. ǀ Northcliff has at least one member who waits for approval, one issue that waits for a verification, and one active ground admin against a minimum of 2. ǀ Thandi has reported the pothole at 45 Beyers Naude Drive a second time, a few metres away, so that a tester can merge it. ǀ A second run changes nothing. A run in a new month adds one fixed issue for that month. A run after the tester has merged the duplicate makes no new one. | 🔴 Pending | [#543](https://github.com/ossewawiel/munserv/issues/543) |

## Demo Stack Stories (v1 milestone M5)

| ID | Story | Acceptance Criteria | Status | Issue |
|----|-------|---------------------|--------|-------|
| I40 | As the project owner, I can put the showcase back to invented data with one command, so that a demo leaves nobody's data behind | `scripts/showcase-reset.py` empties the showcase's database and photos, starts it and seeds it ǀ It fails when an address outside the invented domains is left ǀ Development's data is never touched | 🔴 Pending | [#571](https://github.com/ossewawiel/munserv/issues/571) |
| I41 | As the project owner, I can open the showcase on a phone anywhere, so that I can show it outside my home | Every link of the showcase uses one private name ǀ The showcase site serves an app built for that name ǀ `infrastructure/docs/demo-vpn.md` gives every step | 🔴 Pending | [#572](https://github.com/ossewawiel/munserv/issues/572) |
| I42 | As the project owner, I can read the showcase's account email on my phone, so that I can show a registration from start to end | The showcase has its own mail catcher with a password ǀ The page opens on a phone ǀ A reset empties it | 🔴 Pending | [#573](https://github.com/ossewawiel/munserv/issues/573) |

## Status Legend
- 🟢 Done
- 🟡 In Progress
- 🔴 Pending
