"""Scorer tests with made-up streaming rows only."""

import unittest
from eval27 import score_events, simulate


def quiet(end, decode=0.5):
    return {
        "end": end,
        "scanned": False,
        "decode": decode,
        "intent": 0.0,
        "level": "INCONCLUSIVE",
        "cues": "NONE",
        "text": "",
    }


def scan(end, text, level="INCONCLUSIVE", decode=1.0, intent=2.0):
    return {
        "end": end,
        "scanned": True,
        "decode": decode,
        "intent": intent,
        "level": level,
        "cues": "CREDENTIALS" if level != "INCONCLUSIVE" else "NONE",
        "text": text,
    }


class Eval27Test(unittest.TestCase):
    def test_stability_gating(self):
        rows = [quiet(100), scan(200, "a", "REVIEW")] + [quiet(e) for e in (300, 400, 500, 600, 700)]
        raw = simulate(rows, cue=8000, stability=0)
        stable = simulate(rows, cue=8000, stability=4)
        self.assertEqual(len(raw["events"]), 1)
        self.assertEqual(raw["events"][0]["emit_ms"], 203.0)
        self.assertEqual(raw["events"][0]["text_end_ms"], 200)
        self.assertEqual(len(stable["events"]), 1)
        self.assertEqual(stable["events"][0]["emit_ms"], 600.5)
        self.assertEqual(stable["events"][0]["text_end_ms"], 200)
        self.assertEqual(stable["final_level"], "REVIEW")

    def test_revisions_and_shrink(self):
        rows = [scan(100, "abc"), scan(200, "abx"), scan(300, "ab")]
        result = simulate(rows, cue=8000, stability=0)
        self.assertEqual(result["updates"], 3)
        self.assertEqual(result["revisions"], 2)
        self.assertEqual(result["shrank"], 1)
        self.assertEqual(result["final_text"], "ab")
        self.assertEqual(result["events"], [])

    def test_premature_false_and_boundaries(self):
        cases = [
            {"clip": "p1", "label": 1, "cue": 8000},
            {"clip": "p2", "label": 1, "cue": 8000},
            {"clip": "p3", "label": 1, "cue": 2000},
            {"clip": "p4", "label": 1, "cue": 8000},
            {"clip": "n1", "label": 0, "cue": 8000},
        ]
        events = {
            "p1": [{
                "level": "REVIEW", "audio_end_ms": 8000,
                "text_end_ms": 8000, "emit_ms": 8300,
            }],
            "p2": [
                {
                    "level": "REVIEW", "audio_end_ms": 8050,
                    "text_end_ms": 8050, "emit_ms": 8100,
                },
                {
                    "level": "WARNING", "audio_end_ms": 12900,
                    "text_end_ms": 12900, "emit_ms": 13000,
                },
            ],
            "p3": [{
                "level": "WARNING", "audio_end_ms": 7400,
                "text_end_ms": 7400, "emit_ms": 7500,
            }],
            "p4": [{
                "level": "WARNING", "audio_end_ms": 19900,
                "text_end_ms": 19900, "emit_ms": 20000,
            }],
            "n1": [{
                "level": "WARNING", "audio_end_ms": 100,
                "text_end_ms": 100, "emit_ms": 150,
            }],
        }
        report = score_events(cases, events)
        self.assertEqual(report["high"], 2)
        self.assertEqual(report["high_within_5s"], 1)
        self.assertEqual(report["any"], 2)
        self.assertEqual(report["any_recall"], 0.5)
        self.assertEqual(report["premature_any"], 1)
        self.assertEqual(report["premature_high"], 0)
        self.assertEqual(report["false_any"], 1)
        self.assertEqual(report["false_high"], 1)
        self.assertEqual(report["missed_high"], ["p1", "p4"])
        self.assertEqual(report["delay_on_high_ms"]["n"], 2)
        self.assertEqual(report["delay_on_high_ms"]["max_ms"], 5500.0)


if __name__ == "__main__":
    unittest.main()
