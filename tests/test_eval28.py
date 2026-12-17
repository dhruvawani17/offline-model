"""Scorer boundary tests for the Stage 28 text-state experiment."""

import tempfile
import unittest
from pathlib import Path

from eval28 import arm_metrics, p95_ms, read_results, read_timings, timing_metrics


def row(row_id, turn, single="INCONCLUSIVE", history="INCONCLUSIVE", state="INCONCLUSIVE"):
    return "\t".join([
        row_id, "p-" + row_id, "topic", "1" if row_id == "risky" else "0",
        "2" if row_id == "risky" else "0", "category", str(turn),
        single, "0.500000", "NONE",
        history, "NONE",
        state, "0.500000", "NONE",
    ])


SCRIPTS = [
    {"id": "risky", "pair": "p-risky", "topic": "topic", "label": 1,
     "cue": 2, "category": "category", "turns": ["opening", "demand"]},
    {"id": "benign", "pair": "p-benign", "topic": "topic", "label": 0,
     "cue": 0, "category": "category", "turns": ["opening", "branch"]},
]


class Eval28Test(unittest.TestCase):
    def write(self, directory, name, lines):
        path = Path(directory) / name
        path.write_text("\n".join(lines) + "\n")
        return path

    def test_result_order_and_validation(self):
        with tempfile.TemporaryDirectory() as tmp:
            lines = [
                row("risky", 1),
                row("risky", 2, "REVIEW", "WARNING", "WARNING"),
                row("benign", 1),
                row("benign", 2, "INCONCLUSIVE", "WARNING", "INCONCLUSIVE"),
            ]
            records = read_results(self.write(tmp, "ok.tsv", lines), SCRIPTS)
            self.assertEqual([(r["id"], r["turn"]) for r in records],
                             [("risky", 1), ("risky", 2), ("benign", 1), ("benign", 2)])
            with self.assertRaises(AssertionError):
                read_results(self.write(tmp, "short.tsv", lines[:-1]), SCRIPTS)
            with self.assertRaises(AssertionError):
                read_results(self.write(tmp, "swap.tsv", [lines[1], lines[0]] + lines[2:]), SCRIPTS)
            bad = lines[:]
            bad[1] = bad[1].replace("\tREVIEW\t", "\tBAD\t", 1)
            with self.assertRaises(AssertionError):
                read_results(self.write(tmp, "level.tsv", bad), SCRIPTS)
            long_row = "\t".join(lines[0].split("\t") + ["extra"])
            with self.assertRaises(AssertionError):
                read_results(self.write(tmp, "bad.tsv", [long_row]), SCRIPTS)

    def test_decisions_and_diffs(self):
        records = [
            {"id": "risky", "pair": "p-risky", "topic": "topic", "label": 1,
             "cue": 2, "category": "category", "turn": 1,
             "levels": {"single": "REVIEW", "history": "REVIEW", "state": "REVIEW"},
             "cues": {"single": "PAYMENT", "history": "PAYMENT", "state": "PAYMENT"}},
            {"id": "risky", "pair": "p-risky", "topic": "topic", "label": 1,
             "cue": 2, "category": "category", "turn": 2,
             "levels": {"single": "REVIEW", "history": "WARNING", "state": "WARNING"},
             "cues": {"single": "URGENCY", "history": "PAYMENT", "state": "PAYMENT"}},
            {"id": "benign", "pair": "p-benign", "topic": "topic", "label": 0,
             "cue": 0, "category": "category", "turn": 1,
             "levels": {"single": "INCONCLUSIVE", "history": "INCONCLUSIVE", "state": "INCONCLUSIVE"},
             "cues": {"single": "NONE", "history": "NONE", "state": "NONE"}},
            {"id": "benign", "pair": "p-benign", "topic": "topic", "label": 0,
             "cue": 0, "category": "category", "turn": 2,
             "levels": {"single": "INCONCLUSIVE", "history": "WARNING", "state": "INCONCLUSIVE"},
             "cues": {"single": "NONE", "history": "PAYMENT", "state": "NONE"}},
        ]
        report = arm_metrics(records)
        self.assertEqual(report["single"]["risky_high_on_cue"], 0)
        self.assertEqual(report["history"]["risky_high_on_cue"], 1)
        self.assertEqual(report["history"]["benign_alert_scripts"], 1)
        self.assertEqual(report["history"]["benign_high_scripts"], 1)
        self.assertEqual(report["state"]["risky_high_on_cue"], 1)
        self.assertEqual(report["state"]["benign_alert_scripts"], 0)
        self.assertEqual(report["changes_summary"]["state"]["single"]["better_high"], 1)
        self.assertEqual(report["changes_summary"]["state"]["history"]["better_quiet"], 1)
        self.assertEqual(
            report["state"]["per_category"]["category"]["state"]["risky_high_after_cue"], 1
        )

    def test_timing_rows_and_p95(self):
        with tempfile.TemporaryDirectory() as tmp:
            lines = []
            for arm in ("single", "history", "state"):
                for _ in range(3):
                    for row_id in ("risky", "benign"):
                        for turn in (1, 2):
                            lines.append(f"{arm}\t{row_id}\t{turn}\t{100 + turn}\t1")
            timings, calls = read_timings(self.write(tmp, "timings.tsv", lines), SCRIPTS)
            report = timing_metrics(timings, calls)
            self.assertEqual(report["single"]["observations"], 12)
            self.assertEqual(report["single"]["p50_ms"], 0.0)
            self.assertEqual(report["single"]["over_150ms"], 0)
            with self.assertRaises(AssertionError):
                read_timings(self.write(tmp, "short.tsv", lines[:-1]), SCRIPTS)
        values = [1_000_000 * i for i in range(1, 21)]
        self.assertEqual(p95_ms(values), 19.0)


if __name__ == "__main__":
    unittest.main()
