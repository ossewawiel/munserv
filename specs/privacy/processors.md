# Processors

This page names every company or service outside the pod that gets personal data of members or administrators while MunServ runs, as [`domain/processor.md`](../../domain/processor.md) defines it. A developer reads it to know where data leaves the pod. A lawyer reads it to fill in the last column. The page says what the software does. It makes no claim about what the law allows.

Read from the code and the plan on 2026-12-25.

| Processor | What it gets | When | Hosts the code calls | Status | s72 ground |
|---|---|---|---|---|---|
| Host | Everything a pod stores: accounts, reports, photos, places, messages and logs | Always. Not chosen yet (M5). Today the pod runs on the project owner's PC, with invented data only | none | planned | open |
| Mail provider | Name, email address, and the text of each account email, which can hold a temporary password | When an account is made or approved, and later for the other account emails of M8. The production path is not chosen (M5). On that PC, Mailpit keeps every email | none | planned | open |
| Google Play tester lists | Email addresses of testers | When the app goes to a closed track (M5) | none | planned | open |
| FCM | The installation id of the phone, its IP address, and at most the id and the state of an issue. No text, name or place | When the server sends a push (M8). The app then writes the text itself | none | planned | open |
| OSM tiles | The IP address, and which part of the map somebody looks at | Each time a map is on the screen, in the portal and in the app | `tile.openstreetmap.org`, `{s}.tile.openstreetmap.org` | in use | open |
| Nominatim | The place a person picks as home, and the IP address | While somebody registers in the browser and picks a place on the map | `nominatim.openstreetmap.org` | in use | open |
| Google Fonts | The IP address of the phone | When the app first needs a font. The package `google_fonts` makes the call, not a line of ours. The portal loads no fonts from outside | none | in use | open |
| Anthropic | A small copy of a photo without hidden data, and the issue type. No name, address, place or text of a member. The picture itself can show a person, a number plate or a house | When an AI helper is on (M11). The backend can ask the service, and no helper asks yet | `api.anthropic.com` | off | open |
| Photo store | The photos of issues and of fixes. Until M2 is built, a photo keeps what the camera hid in the file, such as the place | With each photo. The same company as the host, or another one. On that PC it runs beside the database | none | planned | open |
| Backup storage | A copy of the database and the photos | With each backup (M5) | none | planned | open |
| Location services | On the phone, Google Play services works out the place. In the browser, its maker may do so | When a member reports an issue or opens the map in the app, and when somebody asks for their own place on the map while registering in the browser | none | in use | open |
| Google Android backup | Files of the app, among them the profile and reports that wait to be sent | When the phone makes its own backup. Story M37 (#461) turns this off | none | in use | open |
| Cloudflare Tunnel | All traffic between a visitor and the demo, opened on Cloudflare's servers | While the demo is on (M5). Invented data only | none | planned | open |
| Cloudflare R2 | Photos | Never. The code names it as a choice for photos, but holds nothing that can store them there. Story B27 (#409) removes the name | none | off | open |
| Alert and uptime service | Whatever stands in an error report | When something breaks. Not chosen yet (M5) | none | planned | open |
| GitHub | Nothing, as long as this rule holds: no data of a member goes into an issue, a pull request, a CI log or a screenshot | While MunServ is built, not while it runs | none | in use | open |

"Hosts the code calls" holds the outside hosts that stand in the code of the portal, the app or the server. `{s}` stands for `a`, `b` or `c`. Where it says `none`, a setting names the host, a package or the phone makes the call, or nothing is built yet. `www.openstreetmap.org` also stands in the code, as a link to the map's licence. Nothing goes there until a person clicks it.

## For the lawyer
- `LAWYER` The s72 ground of each row, for data that crosses the border.
- `LAWYER` Whether each row needs a written contract under s21.
- `LAWYER` Whether an IP address and a map view (OSM tiles), or the place of a home (Nominatim), need more than a line in the privacy notice.
- `LAWYER` What an AI helper may send to Anthropic: a photo can show a face, a number plate or a house.
- `LAWYER` Whether location services and the phone's own backup are processors of the pod, or a matter between a person and the maker of their phone.

## Adding a processor
Add the row in the pull request that brings the code, the package or the setting. Use the columns as they are. Set the status to `in use`, `planned` or `off`, and the ground to `open`; only the lawyer changes a ground. Write a host exactly as it stands in the code, because a test compares the two.
