#!/usr/bin/env python3
"""Tests for scripts/site-facts.py. Run: python3 scripts/test-site-facts.py"""
import importlib.util
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("site_facts", Path(__file__).with_name("site-facts.py"))
site = importlib.util.module_from_spec(spec)
spec.loader.exec_module(site)


def issue(number: int, title: str = "[B1] A title", state: str = "OPEN", reason: str = "", *labels: str) -> dict:
    return {"number": number, "title": title, "state": state, "stateReason": reason, "labels": [{"name": n} for n in labels]}


class SiteFactsTest(unittest.TestCase):
    def test_should_drop_the_story_id_and_name_a_proof_in_words(self):
        self.assertEqual(site.plain("[B16] The backend refuses to start"), "The backend refuses to start")
        self.assertEqual(site.plain("[PROOF-M1-2] Prove exit M1-2: no start without a secret"), "Proof: no start without a secret")

    def test_should_read_how_far_a_piece_is(self):
        self.assertEqual(site.stage(issue(1, "a", "CLOSED", "COMPLETED", "status:ready")), "done")
        self.assertEqual(site.stage(issue(1, "a", "OPEN", "", "status:review")), "building")
        self.assertEqual(site.stage(issue(1, "a", "OPEN", "", "status:ready")), "ready")
        self.assertEqual(site.stage(issue(1, "a", "OPEN", "", "status:triage")), "waiting")

    def test_should_not_count_what_was_closed_as_not_planned(self):
        doc = site.facts([issue(3), issue(2, state="CLOSED", reason="COMPLETED"), issue(1, state="CLOSED", reason="NOT_PLANNED")], "now")
        self.assertEqual((doc["done"], doc["total"], [s["n"] for s in doc["stories"]]), (1, 2, [2, 3]))


if __name__ == "__main__":
    unittest.main()
