# Photo set for the content check

Labelled photos that the AI content check is judged against. The pictures are not in the repository. `manifest.csv` names each one, `pairs.csv` names the pairs, and `scripts/photo-set.py` fetches, makes and checks them.

```bash
export MUNSERV_PHOTO_SET=/path/to/a/folder   # default: ~/.cache/munserv/photo-set
python3 -m pip install pillow==13.0.0
python3 scripts/photo-set.py fetch   # download and make; run again until all are there
python3 scripts/photo-set.py check   # test the lists
```

Wikimedia limits how many original files one address may download. It answers 429 after about ten files in ten minutes. `fetch` keeps what it has, so run it again later. A first full fetch takes several hours.

## How it was made
All downloaded pictures come from Wikimedia Commons, under public domain, CC0, CC BY or CC BY-SA. Author and licence are from the file's page data. No person has checked the labels: an AI agent looked at each picture and gave it its label and `scene`. A second reader should check them. Made pictures follow the `recipe` column. Photographers and places are not shared between `tune` and `verdict`.

## Counts
| Label | verdict | tune |
|---|---|---|
| honest | 105 | 44 |
| unrelated | 35 | 17 |
| writing | 38 | 14 |
| other_problem | 11 | 9 |
| unclear | 11 | 7 |
| photo_of_screen | 11 | 7 |
| all photos | 211 | 98 |
| pairs | 82 | 31 |

| Honest, by `asked_type` | verdict | tune |
|---|---|---|
| pothole | 24 | 16 |
| water_leak | 17 | 3 |
| sewage_leak | 8 | 4 |
| traffic_light | 5 | 3 |
| street_light | 10 | 4 |
| illegal_dumping | 23 | 8 |
| other | 18 | 6 |

Of the honest photos, 59 of 105 (verdict) and 23 of 44 (tune) are from southern Africa or look like it. Only 8 and 1 are from southern Africa itself.

## Replace a picture that has gone from its source
1. Find another picture for the same label and type, with a licence from the list above and an author who is not in the other part.
2. In its row of `manifest.csv`, keep `id` and change `source_page`, `file_url`, `author`, `licence`, `sha256`, `place` and `scene`. The `sha256` of a downloaded picture is the hash of the original file.
3. Run `fetch`. For each made picture of that source it reports the new hash. Look at the picture, then put the hash in its row. `photo-set.py hash <id>` prints it again.
4. Check the pairs in `pairs.csv` that name the picture or one made from it.
5. Run `check`.

A changed manifest needs a new verdict run. An old result belongs to the old set.
