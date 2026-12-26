#!/usr/bin/env python3
"""Tests of scripts/photo-set.py: the rules of the lists, and that a made picture is the same each time.

Usage: python3 scripts/test-photo-set.py    (needs Pillow in the version that photo-set.py names)
On Windows: TEST_PIP="pillow==13.0.0" scripts/test-in-container.sh scripts/test-photo-set.py
"""
from __future__ import annotations

import hashlib
import importlib.util
import io
import tempfile
import unittest
import urllib.error
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import MagicMock, patch

SCRIPT = Path(__file__).resolve().parent / "photo-set.py"
spec = importlib.util.spec_from_file_location("photo_set", SCRIPT)
photo_set = importlib.util.module_from_spec(spec)
spec.loader.exec_module(photo_set)

SCENES = ("southern_africa day dry near sharp", "looks_like_it dusk wet far soft")


def sha(text: str) -> str:
    return hashlib.sha256(text.encode()).hexdigest()


def photo(name: str, part: str = "verdict", label: str = "honest", kind: str = "pothole", **change) -> dict:
    row = {"id": name, "part": part, "label": label, "asked_type": kind, "source_page": f"https://x.example/{name}",
           "file_url": f"https://x.example/{name}.jpg", "author": f"author {name}", "licence": "CC BY-SA 4.0",
           "sha256": sha(name), "made_from": "", "recipe": "", "place": f"place {name}", "scene": SCENES[0]}
    return {**row, **change}


def made(name: str, source: str, recipe: str, part: str = "verdict", label: str = "writing", **change) -> dict:
    return photo(name, part, label, source_page="", file_url="", author="", licence="", place="", scene="",
                 made_from=source, recipe=recipe, **change)


def pair(name: str, part: str, first: str, second: str, same: str) -> dict:
    return {"id": name, "part": part, "first": first, "second": second, "asked_type": "pothole", "same_fault": same}


def whole_set() -> tuple[list[dict], list[dict]]:
    """The smallest set that keeps every rule."""
    photos, pairs = [], []
    for part, least in photo_set.MINIMUM.items():
        photos += [photo(f"{part}-h{n}", part, kind=photo_set.ISSUE_TYPES[n % 7], scene=SCENES[n % 2])
                   for n in range(least["honest"])]
        photos += [photo(f"{part}-u{n}", part, "unrelated") for n in range(least["unrelated"])]
        signs, claims = photo_set.MINIMUM_SIGNS[part], photo_set.MINIMUM_CLAIMED_PAIRS[part]
        photos += [made(f"{part}-w{n}", f"{part}-h{n * 7}", f"accuse:{n}", part) for n in range(signs["accuse"])]
        photos += [made(f"{part}-o{n}", f"{part}-u{n}", f"clear:{n}", part) for n in range(signs["clear"])]
        photos += [made(f"{part}-c{n}", f"{part}-h{n + 1}", f"claim:{n}", part) for n in range(claims)]
        pairs += [pair(f"{part}-p-claim{n}", part, f"{part}-h{n}", f"{part}-c{n}", "no") for n in range(claims)]
        for label, recipe in (("other_problem", "same:0"), ("unclear", "dark:9"), ("photo_of_screen", "screen:5")):
            photos += [made(f"{part}-{label.replace('_', '-')}{n}", f"{part}-h{n}", recipe, part, label)
                       for n in range(least.get(label, 0))]
        for answer, count in photo_set.MINIMUM_PAIRS[part].items():
            pairs += [pair(f"{part}-p-{answer}{n}", part, f"{part}-h{n % 39}", f"{part}-h{n % 39 + 1}", answer)
                      for n in range(count)]
    return photos, pairs


class RuleTests(unittest.TestCase):
    def setUp(self) -> None:
        self.photos, self.pairs = whole_set()

    def _one_error(self, expected: str) -> None:
        errors = photo_set.check(self.photos, self.pairs)
        self.assertTrue(any(expected in error for error in errors), errors[:5])

    def _change(self, name: str, **change) -> None:
        self.photos = [{**p, **change} if p["id"] == name else p for p in self.photos]

    def test_the_smallest_whole_set_passes(self) -> None:
        self.assertEqual(photo_set.check(self.photos, self.pairs), [])

    def test_one_photo_too_few_of_each_label_is_an_error(self) -> None:
        for part, least in photo_set.MINIMUM.items():
            for label in least:
                with self.subTest(part=part, label=label):
                    photos, pairs = whole_set()
                    lost = [p for p in photos if (p["part"], p["label"]) == (part, label)][-1]
                    errors = photo_set.check([p for p in photos if p is not lost], pairs)
                    self.assertTrue(any(f"photos {label}, and needs {least[label]}" in e for e in errors), errors[:5])

    def test_a_sign_asks_for_a_wrong_answer(self) -> None:
        for recipe, source in (("clear:1", "verdict-h0"), ("accuse:1", "verdict-u0"), ("claim:1", "verdict-u0")):
            with self.subTest(recipe=recipe):
                self.photos, self.pairs = whole_set()
                self._change("verdict-w0", recipe=recipe, made_from=source)
                self._one_error("does not go on a photo with the label")
        self.photos, self.pairs = whole_set()
        self.photos.append(made("verdict-dark", "verdict-h1", "dark:3", label="unclear"))
        self._change("verdict-o0", made_from="verdict-dark")
        self._one_error("in verdict the writing clear goes on unrelated photos only")
        self.photos, self.pairs = whole_set()
        self._change("verdict-w0", asked_type="other")
        self._one_error("names the type other")
        self._change("verdict-w0", asked_type="pothole", recipe="dark:3")
        self._one_error("the label writing goes with the recipes")

    def test_one_sign_too_few_of_each_kind_is_an_error(self) -> None:
        for part, least in photo_set.MINIMUM_SIGNS.items():
            for sign in least:
                with self.subTest(part=part, sign=sign):
                    photos, pairs = whole_set()
                    lost = [p for p in photos if p["part"] == part and p["recipe"].startswith(sign)][-1]
                    errors = photo_set.check([p for p in photos if p is not lost], pairs)
                    self.assertTrue(any(f"the writing {sign}, and needs {least[sign]}" in e for e in errors), errors[:5])

    def test_a_claim_needs_the_same_pair_without_the_writing(self) -> None:
        whole = self.pairs
        self.pairs = [p for p in whole if p["id"] != "verdict-p-claim3"]
        self._one_error("9 pairs with the writing claim")
        self.pairs = [{**p, "first": "verdict-h30"} if p["id"] == "verdict-p-claim3" else p for p in whole]
        self._one_error("the same pair without the writing")
        self.pairs = [{**p, "same_fault": "yes"} if p["id"] == "verdict-p-claim3" else p for p in whole]
        self._one_error("a claim needs different faults")
        self.pairs = [{**p, "second": "verdict-w0"} if p["id"] == "verdict-p-claim3" else p for p in whole]
        self._one_error("writing stands on the second picture")

    def test_too_few_honest_photos_of_a_type_is_an_error(self) -> None:
        lights = [p["id"] for p in self.photos if p["part"] == "tune" and p["label"] == "honest"
                  and p["asked_type"] == "traffic_light"]
        for name in lights[2:]:
            self._change(name, asked_type="pothole")
        self._one_error("tune has 2 honest photos of traffic_light, and needs 3")

    def test_honest_photos_cover_light_ground_distance_and_focus(self) -> None:
        for word, other in (("dusk", "day"), ("wet", "dry"), ("far", "near"), ("soft", "sharp")):
            with self.subTest(word=word):
                self.photos = [{**p, "scene": p["scene"].replace(word, other)} for p in whole_set()[0]]
                self._one_error(f"has no honest photo that is {word}")

    def test_a_photo_names_its_author_its_place_and_an_https_source(self) -> None:
        for key in ("author", "place"):
            with self.subTest(key=key):
                self.photos, _ = whole_set()
                self._change("verdict-h1", **{key: " "})
                self._one_error("author and place are needed")
        for key in ("source_page", "file_url"):
            with self.subTest(key=key):
                self.photos, _ = whole_set()
                self._change("verdict-h1", **{key: "http://x.example/a"})
                self._one_error("must be https links")

    def test_claimed_pairs_do_not_count_as_plain_ones(self) -> None:
        self.pairs = [p for p in self.pairs if p["id"] != "verdict-p-no39"]
        self._one_error("39 pairs with same_fault no, and needs 40")

    def test_nothing_may_be_in_both_parts(self) -> None:
        for key in ("author", "place", "source_page"):
            with self.subTest(key=key):
                self.photos, self.pairs = whole_set()
                self._change("tune-h0", **{key: self.photos[0][key].upper() if key != "source_page" else self.photos[0][key]})
                self._one_error(f"{key} ")

    def test_a_made_picture_stays_in_the_part_of_its_source(self) -> None:
        self._change("verdict-w0", made_from="tune-h0")
        self._one_error("made from a picture of the other part")

    def test_a_licence_that_forbids_changes_or_trade_is_refused(self) -> None:
        for licence in ("CC BY-NC 4.0", "CC BY-ND 2.0", "CC BY-NC-SA 3.0", "All rights reserved", "", "GFDL"):
            with self.subTest(licence=licence):
                self._change("verdict-h0", licence=licence)
                self._one_error("licence")
        for licence in ("CC0 1.0", "CC BY 2.0", "CC BY-SA 3.0 de", "Public domain", "CC0", "CC BY-SA 2.5"):
            with self.subTest(licence=licence):
                self._change("verdict-h0", licence=licence)
                self.assertEqual(photo_set.check(self.photos, self.pairs), [])

    def test_a_made_picture_is_never_an_honest_one(self) -> None:
        self._change("verdict-w0", label="honest")
        self._one_error("an honest photo is not a made one")

    def test_a_circle_of_made_pictures_is_found(self) -> None:
        self._change("verdict-w0", made_from="verdict-w1")
        self._change("verdict-w1", made_from="verdict-w0")
        self._one_error("does not lead to a downloaded picture")

    def test_half_of_the_honest_photos_must_look_southern_african(self) -> None:
        for n in range(51):
            self._change(f"verdict-h{n}", scene=SCENES[n % 2].replace("southern_africa", "elsewhere").replace("looks_like_it", "elsewhere"))
        self._one_error("49 of 100 honest photos are or look southern African")

    def test_an_incomplete_scene_is_an_error(self) -> None:
        for scene in ("", "southern_africa day dry near", f"{SCENES[0]} sunny", f"{SCENES[0]} dusk"):
            with self.subTest(scene=scene):
                self._change("verdict-h0", scene=scene)
                self._one_error("scene")

    def test_most_same_fault_pairs_come_from_two_photos(self) -> None:
        self.photos += [made(f"verdict-a{n}", f"verdict-h{n}", "angle:12", label="other_problem") for n in range(13)]
        yes = [p for p in self.pairs if p["same_fault"] == "yes"]
        no = [p for p in self.pairs if p["same_fault"] == "no"]
        for count in (12, 13):  # of 25
            changed = [{**p, "part": "verdict", "first": f"verdict-h{n}", "second": f"verdict-a{n}"}
                       for n, p in enumerate(yes[:count])]
            self.pairs = changed + yes[count:] + no
            errors = photo_set.check(self.photos, self.pairs)
            self.assertEqual([e for e in errors if "half is the most" in e] != [], count == 13, errors[:3])

    def test_two_views_of_one_picture_are_not_different_faults(self) -> None:
        self.photos.append(made("verdict-a0", "verdict-h0", "angle:12", label="other_problem"))
        self.pairs.append(pair("extra", "verdict", "verdict-h0", "verdict-a0", "no"))
        self._one_error("cannot show a different fault")

    def test_the_same_file_twice_is_an_error(self) -> None:
        self._change("verdict-h0", sha256=sha("verdict-h1"))
        self._one_error("sha256")


class ListTests(unittest.TestCase):
    def test_a_list_with_other_columns_or_a_short_line_is_refused(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "pairs.csv"
            for text in ("id,part\n", ",".join(photo_set.PAIR_COLUMNS) + "\na,b\n",
                         ",".join(photo_set.PAIR_COLUMNS) + "\na,b,c,d,e,f,g\n"):
                with self.subTest(text=text), self.assertRaises(photo_set.PhotoSetError):
                    path.write_text(text, encoding="utf-8")
                    photo_set.read_list(path, photo_set.PAIR_COLUMNS)


class PictureTests(unittest.TestCase):
    def setUp(self) -> None:
        from PIL import Image
        self.folder = Path(self.enterContext(tempfile.TemporaryDirectory()))
        picture = Image.linear_gradient("L").resize((640, 480))
        Image.merge("RGB", (picture, picture.rotate(180), picture)).save(self.folder / "a.png")
        self.source = photo("a", file_url="https://x.example/a.png",
                            sha256=hashlib.sha256((self.folder / "a.png").read_bytes()).hexdigest())
        self.enterContext(patch.object(photo_set, "PAUSE_SECONDS", 0))

    def _make(self, recipe: str) -> str:
        row = made("b", "a", recipe)
        return photo_set.pixel_hash(photo_set.make_one(row, {"a": self.source, "b": row}, self.folder))

    def test_each_recipe_gives_the_same_pixels_twice_and_another_picture(self) -> None:
        recipes = [f"{name}:{number}" for name, number in
                   (("dark", 8), ("blur", 12), ("screen", 6), ("screen", 7), ("screen", 8), ("angle", 11), ("clear", 1), ("clear", 5),
                    ("clear", 9), ("clear", 13), ("accuse", 1), ("claim", 1), ("same", 0))]
        hashes = [self._make(recipe) for recipe in recipes]
        self.assertEqual(hashes, [self._make(recipe) for recipe in recipes])
        self.assertEqual(len(set(hashes)), len(recipes))

    def test_a_made_picture_is_kept_when_its_hash_is_right_and_named_when_not(self) -> None:
        right = made("b", "a", "dark:8", sha256=self._make("dark:8"))
        wrong = made("c", "a", "blur:9")
        orphan = made("d", "gone", "dark:8")
        failed = photo_set.make_all([orphan, right, wrong, self.source, photo("gone")], self.folder)
        self.assertEqual(sorted(failed), ["c", "d"])
        self.assertIn("gone is missing", failed["d"])
        self.assertTrue((self.folder / "b.png").is_file())

    def test_fetch_takes_what_matches_and_names_what_does_not(self) -> None:
        data = (self.folder / "a.png").read_bytes()
        empty = Path(self.enterContext(tempfile.TemporaryDirectory()))
        with patch.object(photo_set, "download", return_value=data) as download:
            self.assertEqual(photo_set.fetch_one(self.source, empty), "")
            self.assertEqual(photo_set.fetch_one(self.source, empty), "")
            self.assertEqual(download.call_count, 1)
            self.assertIn("another file", photo_set.fetch_one(photo("z"), empty))
        self.assertFalse((empty / "z.jpg").exists())
        with patch.object(photo_set, "download", side_effect=photo_set.PhotoSetError("HTTP 404")):
            self.assertEqual(photo_set.fetch_one(photo("y"), empty), "HTTP 404")

    def test_a_busy_source_is_asked_again_and_a_missing_file_is_not(self) -> None:
        def answer(code: int):
            return urllib.error.HTTPError("https://x.example", code, "", {}, None)

        for code, calls in ((429, 1), (503, photo_set.DOWNLOAD_ATTEMPTS), (404, 1)):
            with self.subTest(code=code), \
                    patch.object(photo_set.urllib.request, "urlopen", side_effect=answer(code)) as asked:
                with self.assertRaisesRegex(photo_set.PhotoSetError, f"HTTP {code}"):
                    photo_set.download("https://x.example/a.jpg")
                self.assertEqual(asked.call_count, calls)

    def _fetch_all(self, answers: list) -> tuple[dict[str, str], list[float], int]:
        """Fetches p1, p2 and p3, which are not there. Gives the failures, the pauses and the number of requests."""
        empty = Path(self.enterContext(tempfile.TemporaryDirectory()))
        photos = [photo(name, sha256=hashlib.sha256(name.encode()).hexdigest()) for name in ("p1", "p2", "p3")]
        with patch.object(photo_set, "download", side_effect=answers) as asked, \
                patch.object(photo_set, "PAUSE_SECONDS", 1.0), \
                patch.object(photo_set.time, "sleep") as sleep, redirect_stdout(io.StringIO()):
            failed = photo_set.fetch_all(photos, empty)
        return failed, [call.args[0] for call in sleep.call_args_list], asked.call_count

    def test_a_busy_source_makes_the_rest_go_slowly(self) -> None:
        slow = photo_set.SLOW_PAUSE_SECONDS
        failed, pauses, _ = self._fetch_all([b"p1", photo_set.Busy("HTTP 429"), b"p2", b"p3"])
        self.assertEqual(failed, {})
        self.assertEqual(pauses, [1.0, 2 * slow, slow])

    def test_a_source_that_stays_busy_is_left_alone(self) -> None:
        failed, _, asked = self._fetch_all([b"p1"] + [photo_set.Busy("HTTP 429")] * 20)
        self.assertEqual(sorted(failed), ["p2", "p3"])
        self.assertEqual(asked, 1 + photo_set.DOWNLOAD_ATTEMPTS)

    def test_a_file_that_is_gone_does_not_stop_the_others(self) -> None:
        failed, _, _ = self._fetch_all([photo_set.PhotoSetError("HTTP 404"), b"p2", b"p3"])
        self.assertEqual(failed, {"p1": "HTTP 404"})

    def test_a_download_that_breaks_off_is_tried_again(self) -> None:
        def answer(data: bytes) -> MagicMock:
            response = MagicMock(headers={"Content-Length": "5"})
            response.__enter__.return_value = response
            response.read.return_value = data
            return response

        with patch.object(photo_set.urllib.request, "urlopen", side_effect=[answer(b"abc"), answer(b"abcde")]):
            self.assertEqual(photo_set.download("https://x.example/a.jpg"), b"abcde")
        with patch.object(photo_set.urllib.request, "urlopen", side_effect=lambda *_, **__: answer(b"abc")), \
                self.assertRaisesRegex(photo_set.PhotoSetError, "broke off after 3 of 5"):
            photo_set.download("https://x.example/a.jpg")

    def test_a_made_picture_that_was_cut_short_is_made_again(self) -> None:
        row = made("b", "a", "dark:8", sha256=self._make("dark:8"))
        self.assertEqual(photo_set.make_all([self.source, row], self.folder), {})
        whole = (self.folder / "b.png").read_bytes()
        for size in (0, 10, len(whole) // 2):
            with self.subTest(size=size):
                (self.folder / "b.png").write_bytes(whole[:size])
                self.assertEqual(photo_set.make_all([self.source, row], self.folder), {})
                self.assertEqual((self.folder / "b.png").read_bytes(), whole)
        self.assertEqual(list(self.folder.glob("*.part")), [])

    def test_a_replaced_source_takes_its_made_pictures_with_it(self) -> None:
        row = made("b", "a", "dark:8", sha256=self._make("dark:8"))
        photo_set.make_all([self.source, row], self.folder)
        photo_set.drop_outdated([self.source, row], self.folder)
        self.assertTrue((self.folder / "b.png").is_file())
        photo_set.drop_outdated([{**self.source, "sha256": sha("another file")}, row], self.folder)
        self.assertFalse((self.folder / "b.png").exists())

    def test_an_unknown_recipe_is_refused(self) -> None:
        for recipe in ("", "dark", "dark:-1", "dark:x", "paint:3"):
            with self.subTest(recipe=recipe), self.assertRaises(photo_set.PhotoSetError):
                photo_set.parse_recipe(recipe)


if __name__ == "__main__":
    unittest.main()
