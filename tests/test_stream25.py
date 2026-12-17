"""Boundary tests use made-up window times with the fixed synthetic fixture manifest."""

import json
import unittest
from eval25 import OUT, streams


class StreamScoreTest(unittest.TestCase):
    def setUp(self):
        names = json.loads((OUT / "fixtures.json").read_text())["clips"]
        self.rows = []
        for model in ("v21", "v25"):
            for name in names:
                for end in (8000, 12000, 16000, 20000):
                    self.rows.append(
                        [
                            model,
                            name,
                            end,
                            100,
                            "INCONCLUSIVE",
                            "false",
                            "LIMITED_EVIDENCE",
                        ]
                    )

    def test_first_warning_and_delay(self):
        for row in self.rows:
            _, name, end = row[:3]
            if name == "bank-1.pcm" and end == 12000:
                row[3:5] = [8000, "WARNING"]  # exactly at deadline
            if name == "family-1.pcm" and end == 8000:
                row[4] = "WARNING"  # shared, benign opening
            if name == "police-1.pcm" and end == 12000:
                row[4] = "REVIEW"
            if name == "job-1.pcm" and end == 12000:
                row[4] = "WARNING"
            if name == "refund-0.pcm":
                row[4] = "REVIEW"  # repeated interruption on one call
        report = streams(self.rows)["v25"]
        self.assertEqual(report["high"]["tp"], 1)
        self.assertEqual(report["high_without_worker_time"]["tp"], 2)
        self.assertEqual(report["any"]["tp"], 2)
        self.assertEqual(report["any"]["fp"], 1)
        self.assertEqual(report["high"]["fp"], 0)
        self.assertEqual(report["p95_timely_high_delay_ms"], 4100)
        self.assertEqual(report["windows_over_step"], 1)

    def test_missing_window(self):
        with self.assertRaises(AssertionError):
            streams(self.rows[:-1])


if __name__ == "__main__":
    unittest.main()
