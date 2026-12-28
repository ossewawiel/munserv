# The demo stack (v1-demo-stack)

Plan step: S31, the demo part of milestone M5 in `specs/requirements/v1.md`. GitHub: [v1-demo-stack](https://github.com/ossewawiel/munserv/milestone/12).

## Goal
The owner shows MunServ to somebody on a phone, anywhere, with invented data, and can put everything back with one command afterwards.

## What there is today (read on master `a273b30`, 2026-12-25)
| What | Where | Settled by |
|---|---|---|
| The showcase runs beside development, with its own database, bucket and ports | `scripts/console/showcase.py` | nothing to do |
| It answers on the home network only, and its links name the machine's changing address | `remote.host()`, `mobile.py` | I41 (#572) |
| Nothing puts it back after a demo | - | I40 (#571) |
| Its mail goes to the Mailpit of development, which only that machine can open | `application-demo.yml`, `docker-compose.yml` | I42 (#573) |

## Decisions
| Question | Choice | Why |
|---|---|---|
| Where it runs | The owner's Windows PC, in Ubuntu under WSL | The owner's choice on 2026-12-28; the laptop is out of use |
| How a phone gets in | A private hostname through Cloudflare Tunnel, with the Cloudflare One Client on the phone | The tunnel was decided on 2026-11-05. A hostname needs no domain and survives a new address |
| Name | `showcase.munserv.internal` | `.internal` is kept for private use, so nobody else can own it |
| How the app gets on a phone | The showcase site serves the APK | No store, no cable, and only people on the VPN reach it |
| Reset | Drop the database, empty the bucket, start, seed through the API | Deleting row by row would miss a new table one day |
| "Invented" | An address in a domain that nobody can own | A check that a machine can make. A name proves nothing |
| Mail | A second Mailpit with a password | The demo shows account mail and no mail of development |

## Who must act
The owner, once and in one sitting: a free Cloudflare account, the commands of `demo-vpn.md` on the PC, and the client on the phone. I43 comes first: until it is done, the guide's commands are those of the laptop. Nothing else in M5's demo part waits for it.

## Left out
The funded part: HTTPS, the host in South Africa, the Play track, the restore drill, alerts and the production mail path.

## Stories
| Story | Issue | Exit |
|---|---|---|
| I40 | #571 | M5-2 |
| I41 | #572 | M5-1, walked by the owner |
| I42 | #573 | M5-3, walked by the owner |
| I43 | #717 | M5-1 and M5-3, on the PC |
| PROOF-M5-2 | #574 | M5-2 |
