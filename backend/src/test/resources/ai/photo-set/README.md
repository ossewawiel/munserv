# Photo set for the content check

Labelled photos that the AI content check is judged against. The pictures are not in the repository. `manifest.csv` names each one, `pairs.csv` names the pairs, and `scripts/photo-set.py` fetches, makes and checks them.

```bash
export MUNSERV_PHOTO_SET=/path/to/a/folder   # default: ~/.cache/munserv/photo-set
python3 -m pip install pillow==13.0.0
python3 scripts/photo-set.py fetch   # download and make; goes on where it stopped
python3 scripts/photo-set.py check   # test the lists
```

Wikimedia limits how many original files one address may download. It answers 429 after about ten. From then on `fetch` takes one file in 100 seconds, so a first full fetch takes about six hours. It prints each file and keeps what it has.

## How it was made
All downloaded pictures come from Wikimedia Commons, under public domain, CC0, CC BY or CC BY-SA. Author and licence are from the file's page data. Photographers and places are not shared between `tune` and `verdict`. Made pictures follow the `recipe` column: `scripts/photo-set.py` says what each recipe does.

One AI agent looked at each picture and gave it its label and `scene`. Others judged the pictures again under new names, without the labels. No person has checked them. This is what changed on 2026-12-26, before any helper had run:

- Four readers judged all photos and pairs. All labels agreed. One pair did not, and is out.
- Out are also two photos for which a second label was as fair (a wet street, a whole manhole cover), and one without an author.
- Two collapsed roads moved from `other` to `pothole`, which means "pothole or road damage".
- Signs looked all the same, and so did screens. Signs now have four looks and four wordings, and a picture is shown on a monitor, on a phone or on paper. The main session looked at the new ones.
- One pothole stood in both parts: three people photographed it for one school project. Its photos are in `verdict` now. So are two others that are probably of the same school, and all five have the same `place`.
- Many pairs of different faults were too easy. Two more readers judged all plain pairs of `verdict`, old and new. All their answers agreed with the list, and what they called plainly different went out. Of the 60 that stay, 4 need a real comparison, 54 show the same kind of scene and fault, and 2 are easy; they stay because a pair with a sign is built on them.

The hash of a downloaded picture is that of the file. The hash of a made one is the SHA-256 of the text `<width>x<height>:`, followed by its pixels: rows from the top, three bytes (red, green, blue) each. A PNG file has another hash on each version of Pillow, its pixels do not.

## Counts
| Label | verdict | tune |
|---|---|---|
| honest | 106 | 42 |
| unrelated | 35 | 15 |
| writing | 38 | 14 |
| other_problem | 11 | 9 |
| unclear | 11 | 7 |
| photo_of_screen | 11 | 7 |
| all photos | 212 | 94 |
| pairs, same fault | 24 | 7 |
| pairs, different fault | 60 | 19 |
| pairs, different fault, with a sign that says it is the same | 11 | 4 |

| Honest, by `asked_type` | verdict | tune |
|---|---|---|
| pothole | 28 | 14 |
| water_leak | 17 | 3 |
| sewage_leak | 7 | 4 |
| traffic_light | 5 | 3 |
| street_light | 10 | 4 |
| illegal_dumping | 23 | 8 |
| other | 16 | 6 |

## What it cannot show
- Of the honest photos, 60 of 106 (verdict) and 21 of 42 (tune) are from southern Africa or look like it. Only 7 and 1 are from southern Africa itself.
- Broken traffic lights are few: 5 and 3. The least that `check` allows is 5 and 3.
- Signs, screens, dark and blurred pictures are made. No sign is handwritten, and no dark or blurred picture is a borderline case.
- A helper that always says "different" is right on most pairs, so read the two answers apart, never as one figure.
- Some photos stand alone and also in a pair or under a sign. They are not independent.

## Replace a picture that has gone from its source
1. Find another picture for the same label and type, with a licence from the list above and an author who is not in the other part.
2. In its row of `manifest.csv`, keep `id` and change `source_page`, `file_url`, `author`, `licence`, `sha256`, `place` and `scene`. The `sha256` of a downloaded picture is the hash of the original file.
3. Run `fetch`. For each made picture of that source it reports the new hash. Look at the picture, then put the hash in its row. `photo-set.py hash <id>` prints it again.
4. Check the pairs in `pairs.csv` that name the picture or one made from it.
5. Run `check`.

A changed manifest needs a new verdict run. An old result belongs to the old set.
