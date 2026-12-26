# The look: Signpost

The owner picked Signpost on 26 December 2026, out of the three in `directions/`. Every new or changed screen follows it, on web and mobile. It wins over the screens that exist today. The map background, the theme colours and the logo were never open: they stay as they are.

**The idea.** A screen opens on what waits for you. It uses the letters of road signs, few words and large targets, so that it reads in sunlight and for older eyes.

## Reference screens
Light and dark, in `directions/`. The markup and exact values are in `look.js` (block "A Signpost") and `look.css` (block "Signpost", over the shared part above it). Names and numbers on them are samples, and photos are drawn stand-ins.

| Screen | Files |
|---|---|
| Web, first page | `signpost-web-today-{light,dark}.webp` |
| Web, one issue | `signpost-web-issue-{light,dark}.webp` |
| Phone, home | `signpost-phone-home-{light,dark}.webp` |
| Phone, one step of a report | `signpost-phone-report-{light,dark}.webp` |

They settle the look, not the scope: a part on them that no story asks for is not built.

## Type
| Use | Web | Phone |
|---|---|---|
| Page title, or the one question of a step: Overpass 800 | 32 | 30 |
| Card title: Overpass 800 | 20 | 19 |
| Large figure: Overpass 800 | 60 to 68 | none on the reference screens |
| Name of a row: Atkinson Hyperlegible Next 700 | 16 | 16 |
| Text: Atkinson Hyperlegible Next 400 | 16 | 16 |
| Second line, label, date: 400 to 600 | 14 | 14 |

Nothing is smaller than 14, except the phone's tab labels at 13. Titles have a line height of 1.1, text 1.4. Sentence case everywhere, never all capitals. Both typefaces are free (SIL Open Font License) and ship with the apps.

## Ground and cards
- The map lies behind the page, under a veil of `tertiaryLight` at 72% in light and `background` at 85% in dark. Text never sits on the map: it sits on a solid card.
- A card is `surfaceContainerLowest` in light and `surfaceContainerLow` in dark, radius 12, padding 24 on web and 16 on a phone, with one faint shadow. Cards do not sit in cards. Gaps are 16 on a phone and 24 on web.
- Rows in a card are divided by one line of `outlineVariant`. There are no zebra stripes and no boxes around rows.

## Navigation
- **Web:** a rail of 104 on the left, dark green (`primary` in light, `surfaceContainerLowest` in dark), with the mark on top, an icon above each word, and Settings at the bottom. The open page is a white tile, light green in dark. The bar above the page holds the name of the pod, the search field and the person.
- **Phone:** a dark green head with the place and a greeting on the home screen, and at most four tabs below, each with an icon and a word. A task that takes steps has no tabs: it has a back arrow, a bar that shows the step, and "2 of 4".

## Buttons and targets
- One main button per screen or per card list: `secondaryContainer` with `onSecondaryContainer` text. Every other button is `primaryLight` with `primary` text. A verb names it: "Confirm", "Send for repair". An arrow follows when it leads to another screen.
- Radius 8. At least 48 high. The main button of a phone step is 60 high and as wide as the screen, in its own bar at the bottom. "Report an issue" on the phone's home is the largest thing there, at least 124 high with radius 16.
- Input fields have a border of `outline`, because `outlineVariant` is too faint (1.7 to 1) to show where a field is.

## Showing issues
- **State:** its icon in the state colour, then its name in the text colour. The colour never stands alone, and no text is set in a state colour: orange on white reaches only 2.2 to 1.
- **Type:** its icon on a small square of `tertiaryContainer`, radius 8.
- **The way of one issue:** a road with a stop per state. The stops passed are filled and checked, with the date and who did it. The next one says "Next".
- **Choices** on the phone are tiles, two in a row, with a large icon over a word. The chosen tile gets a dark border and a `primaryLight` ground.

## Figures and charts
- What waits for a person comes first, then figures, then charts.
- A figure is large, with its meaning under it in words. A sentence says what a chart shows.
- Shares of a whole are one bar with a legend that has icon, name and number. A comparison is two bars from the same start, the first in `primaryContainer`, or `primary` in dark, and the other in `outlineVariant`. No pie, no gauge, no legend by colour alone.

## Words
Plain and short, to one person: "4 reports to confirm", "It goes when you have signal". A second line gives the reason to act. Terms come from `domain/README.md`.

## Where the screens are silent
These follow from the rules above. The `design-reviewer` holds a canvas to them too.
- **Table:** one card, column names at 14 in the second text colour, rows of at least 56 with one bold name. On a narrow screen each row becomes a list row, as in "Waiting longest".
- **Dialog:** one card, one question as its title, the main button last. A deletion says what is lost.
- **Empty:** an icon on its square, one sentence on why, and the one action that helps.
- **Loading:** the shape of the card with grey rows, no spinner on a whole page. **Error:** what went wrong and a button to try again, inside the card that failed.
- **Motion:** 150 to 200 ms, only to show where something went. None when the device asks for less motion.
- **Focus:** a ring of 3 in `secondaryContainer`, 2 away from the control.

## Not picked
Two ideas from the other directions were advised with Signpost, and the owner has not chosen them: a map tied to the list on the issues page, and photos of before and after for every fix. Do not draw them until the owner says so.
