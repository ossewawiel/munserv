# Wards, sectors and boundaries (v1-wards-sectors)

Plan step: S30. Milestone M4 of `specs/requirements/v1.md`. GitHub: [v1-wards-sectors](https://github.com/ossewawiel/munserv/milestone/6).

## Goal
A new pod can be set up by the people who run it. They draw their pod, wards and sectors on a map, and nobody needs a developer, a seed file or a database client.

## Actors
- **Super user**: creates the first pod chief on an empty pod.
- **Pod chief**: names the pod, draws its outline, creates the administrators.
- **Pod admin**: creates, renames, draws and archives wards and sectors.
- **Ward admin**: acts in the sectors of the ward, and nowhere else.
- **Member**: registers in a sector that somebody drew.
- **The prover**: writes the tests that prove both exits, after the code has merged.

## What the code does today (read on master `ec753e9`, 2026-12-25)
The path of a new pod, and what stops it:
| Step | What happens | Settled by |
|---|---|---|
| Empty database | The migrations fill it with a demo pod, sectors, a member and six administrators with published passwords | B40 |
| Super user logs in | `SUPER_USER_EMAIL` and `SUPER_USER_PASSWORD` are never read, and the demo pod chief makes the pod not eligible | B40 |
| Pod chief is created | Works, when a mail server answers. Without one the call fails and nothing is stored | M5, M8 |
| Pod name | Works, and marks its step | done |
| Outline of the pod | No column, no route, no screen, no mark | B42, W49, TD338B |
| Wards and sectors | Read only. No screen, no mark | B43, B44, W48, TD338B |
| First administrator | Works, and marks nothing | TD338B |
| Setup status | Only a pod chief can read it, and the portal assumes that it is complete | TD338B, TD338W |
| A member registers | Needs a sector, and any administrator above it to approve. The pod chief can | B44 |

- The wards of `usePodSetup` already come from the server: #59 was built and closed (#341, #342). Its handoffs need nothing more. Only the completion is left, in #338.
- After #254 the two demo sectors are outside every ward, so the demo ward admin can do nothing. I20 links Northcliff through the API. A migration would break tests that need a sector without a ward.
- `GET /admin/dashboard` and `GET /admin/reports/heat` check no area. #379 left them to M9 and M10; M4-2 asks for every route, so B47 closes them.
- `application-local.yml` was not read: the project settings deny it.

## Decisions
| Question | Choice | Why |
|---|---|---|
| Form of a boundary | One ring, 3 to 500 corners, at least 1 hectare, no crossing | Enough for a sector. A hole or a second part is a second sector |
| On the wire | A list of latitude and longitude, first corner not repeated | Every other route names its points that way |
| Slack | 99% inside counts as inside, 1% shared is no overlap | People draw by hand along a street |
| Overlap | Refused between active sectors, and between active wards | Two administrators must not both own a street |
| Outside the ward or the pod | Refused, when the outer boundary is drawn | The order of drawing stays free |
| Gaps | Allowed | Ground that nobody manages yet is normal while a pod grows |
| Moving a boundary | Members, issues and administrators stay in their sector | An issue has a history with the people of that sector |
| A report outside the line | Accepted; the sector is the member's (#257) | See the question below |
| Deleting | Never; a ward or sector is archived and can come back | Issues and members point to it |
| Archiving a sector | No new members, reports or administrators. Open work goes on, and nobody loses an account | The table in `domain/sector.md` |
| Pending registrations there | Can be rejected, not approved | A new member could do nothing |
| Archiving a ward | Refused while it has an active sector | The administrator decides per sector |
| Names | Unique in the pod whatever the capitals; an archived one keeps its name | A list with two Northcliffs helps nobody |
| Who draws | The outline of the pod: the pod chief. Wards and sectors: pod admin or higher | Pod settings belong to the pod chief |
| Two saves at once | Each write locks the pod row first | A check without a lock lets two overlapping sectors through |
| `PUT`, not `PATCH` | The whole ward or sector | "No ward" and "ward not mentioned" stay apart |
| Setup steps | Marked once by the action that does it; an old pod gets all four | A step does not open again when a sector is archived |
| `wards_sectors` | One active sector with a boundary. Wards are optional | `domain/ward.md` |
| Demo data | Kept in the local profile and in tests, removed elsewhere by a migration with a placeholder | Old migrations cannot change |
| Drawing library | None; the component stands on `react-leaflet` | A few actions, and our own look and texts |

## The question for the project owner
Should a report whose GPS point lies outside the member's sector be refused? This plan accepts it. A member who drives past a pothole two streets on can still report it, and a sector admin sees it. Refusing it would be a small backend story after B44, and M26 (#419) shows the member the server's reason.

## Stories
| Story | Issue | Platform | Exit |
|---|---|---|---|
| B40 A new database holds an empty pod | #426 | backend | M4-1 |
| B41 A boundary is a checked value, and the database can hold it | #427 | backend | M4-1 |
| B42 The pod boundary can be saved and read | #428 | backend | M4-1 |
| B43 Wards can be created, renamed, drawn and archived | #429 | backend | M4-1 |
| B44 Sectors can be created, renamed, moved, drawn and archived | #430 | backend | M4-1 |
| B45 An archived sector takes no new members and no new reports | #431 | backend | scope only |
| B46 No administrator is created for an archived or unknown ward or sector | #432 | backend | scope only |
| B47 The dashboard and heat report routes refuse a sector outside the caller's area | #433 | backend | M4-2 |
| TD338B Setup steps are marked when they are really done | #338 | backend | M4-1 |
| TD338W The portal shows the real setup status | #338 | web | M4-1 |
| W45 The portal can read and save wards, sectors and boundaries | #434 | web | M4-1 |
| W46 The drawing rules work without a map | #435 | web | M4-1 |
| W47 A map on which a boundary can be drawn | #436 | web, screen | M4-1 |
| W48 Pod admins create, rename and draw wards and sectors in the portal | #437 | web, screen | M4-1 |
| W49 The pod chief draws the pod's outline in Pod Settings | #438 | web, screen | M4-1 |
| W50 Pod admins archive wards and sectors and bring them back | #439 | web, screen | scope only |
| I20 The demo pod has boundaries, and Northcliff lies in Test Ward North | #440 | infra | scope only |
| I21 One command starts an empty pod | #441 | infra | M4-1 |
| PROOF-M4-1 Prove exit M4-1: an empty database reaches setup complete through the portal | #442 | backend and web tests | M4-1 |
| PROOF-M4-2 Prove exit M4-2: a ward admin gets 403 for every sector outside the ward | #443 | backend tests | M4-2 |

"scope only" means that the plan asks for it and no exit names it, so no proof waits for it.

## Contract
New: `GET /pod/boundaries`, `PUT /pod/boundary`, `POST /pod/wards`, `PUT /pod/wards/{id}`, `POST /pod/sectors`, `PUT /pod/sectors/{id}`. Changed: `GET /pod/status` also answers a pod admin; `GET /pod/wards` and `GET /sectors` leave out archived ones; `POST /issues` and the approval of a member can answer `409`; the dashboard and heat report can answer `403`. The shapes stand in the handoffs.

## Domain
New: `domain/boundary.md`. Changed: `ward.md` and `sector.md` (archiving), `pod.md` (when each setup step is done), `issue.md` (the sector of an issue is the member's).

## Design
Four stories change a screen: W47, W48, W49 and W50. They wait for the owner's pick of a look, `design/direction.md`, and an approved canvas in `design/canvases/v1-wards-sectors/`. Everything without a screen can be built before that.

## Known limits
- The app shows no boundaries, and needs no change. `GET /sectors/{id}` still answers for an archived sector, so its members can log in.
- A pod admin sees only the setup step that a pod admin can do.
- A support grant still gets `401` on `/pod/*`, because it names no administrator (#390).

## Out of scope
- Mail without a server, and a welcome mail for administrators: M5 and M8.
- Choosing a sector on the map while registering, and moving a member to another sector.
- Importing a boundary from a file.
