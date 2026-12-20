"""Fictional labels and timings verify accounting, not model accuracy."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

from field_quality import MANIFEST, OBSERVATIONS, score


def key(i):
    return f"{i:032x}"


def csv_bytes(header, rows):
    return (header + "\n" + "\n".join(rows) + "\n").encode()


class FieldQualityTest(unittest.TestCase):
    def setUp(self):
        self.manifest_rows = [
            f"{key(1)},{key(11)},field-call,hi-en,arm32,host,risky,100,500,1000",
            f"{key(2)},{key(12)},field-call,hi-en,arm32,host,risky,200,500,1000",
            f"{key(3)},{key(13)},field-call,hi,arm64,host,risky,100,500,1000",
            f"{key(4)},{key(14)},field-call,hi-en,arm32,host,benign,,,3600000",
            f"{key(5)},{key(15)},field-call,hi-en,arm32,host,benign,,,3600000",
            f"{key(6)},{key(16)},field-call,hi-en,arm32,host,benign,,,3600000",
            f"{key(7)},{key(17)},speech-control,hi-en,arm32,file,benign,,,1000",
            f"{key(8)},{key(18)},scripted-call,hi,arm64,host,risky,100,500,1000",
        ]
        self.outcome_rows = [
            f"{key(1)},scored,,100,scored,,130",
            f"{key(2)},scored,250,500,scored,,201",
            f"{key(3)},unsupported,,,scored,,99",
            f"{key(4)},scored,110,,not-run,,",
            f"{key(5)},abstained,,,not-run,,",
            f"{key(6)},error,,,not-run,,",
            f"{key(7)},scored,,,not-run,,",
            f"{key(8)},scored,,120,scored,,130",
        ]

    def evaluate(self):
        manifest = csv_bytes(MANIFEST, self.manifest_rows)
        return score(manifest, csv_bytes(OBSERVATIONS, self.outcome_rows), hashlib.sha256(manifest).hexdigest())

    def test_coverage_latency_abstention_and_cohort_separation(self):
        report = self.evaluate()
        trial = report["cohorts"]["field-call"]
        overall = trial["overall"]
        asr = overall["asr"]
        self.assertEqual(overall["trials"], 6)
        self.assertEqual(asr["coverage"]["events"], 4)
        self.assertEqual(asr["abstention"]["events"], 1)
        self.assertEqual(asr["timely_warning_recall_all_risky"]["estimate"], 1 / 3)
        self.assertEqual(asr["timely_any_recall_all_risky"]["estimate"], 2 / 3)
        self.assertEqual(asr["counts"]["risky_late_warning"], 1)
        self.assertEqual(asr["counts"]["risky_no_warning"], 1)
        self.assertEqual(overall["gold"]["counts"]["risky_premature_warning"], 1)
        self.assertEqual(asr["timely_warning_median_ms"], 0)
        self.assertEqual(asr["timely_warning_p95_ms"], 0)
        self.assertEqual(asr["benign_any_alert_measured"]["estimate"], 0.5)
        self.assertEqual(asr["benign_warning_measured"]["events"], 0)
        self.assertGreater(asr["benign_warning_measured"]["wilson_95"][1], 0)
        self.assertEqual(asr["interrupted_benign_trials_per_measured_hour"], 0.5)
        self.assertEqual(overall["timely_warning_matched_risky"], {
            "total": 2, "both": 1, "asr_only": 0, "gold_only": 1, "neither": 0
        })
        self.assertEqual(len(trial["by_language_device_route"]), 2)
        self.assertIsNone(report["cohorts"]["speech-control"]["overall"]["asr"]["timely_warning_recall_all_risky"])
        self.assertNotIn(key(2), json.dumps(report))

    def test_missing_outcome_and_impossible_state(self):
        original = self.outcome_rows[:]
        for rows in (
            original[:-1], original + [original[0]],
            original[:2] + [f"{key(3)},unsupported,,99,scored,,100"] + original[3:],
            original[:2] + [f"{key(3)},scored,,1001,scored,,100"] + original[3:],
        ):
            self.outcome_rows = rows
            with self.assertRaises(ValueError):
                self.evaluate()

    def test_label_coverage_and_worst_case_benign_bounds(self):
        report = self.evaluate()
        asr = report["cohorts"]["field-call"]["overall"]["asr"]
        self.assertEqual(asr["benign_warning_measured"]["estimate"], 0)
        self.assertEqual(asr["benign_warning_missing_outcome_bounds"], {
            "observed_events": 0, "missing_outcomes": 1, "enrolled": 3,
            "lower": 0.0, "upper": 1 / 3,
        })
        self.assertEqual(asr["benign_any_alert_missing_outcome_bounds"]["lower"], 1 / 3)
        self.assertEqual(asr["benign_any_alert_missing_outcome_bounds"]["upper"], 2 / 3)
        benign = asr["coverage_by_label"]["benign"]
        self.assertEqual(benign["measurement_coverage"]["estimate"], 2 / 3)
        self.assertEqual(benign["scored_coverage"]["estimate"], 1 / 3)
        self.assertEqual(asr["coverage_by_label"]["risky"]["states"]["unsupported"], 1)
        self.assertEqual(asr["timely_warning_latency_samples"], 1)
        self.assertEqual(report["field_observation_screen"], {
            "status": "incomplete_field_observations", "strata": 2, "incomplete_strata": 2,
        })

    def test_unrun_gold_is_not_zero_recall(self):
        self.outcome_rows = [",".join(row.split(",")[:4]) + ",not-run,," for row in self.outcome_rows]
        arm = self.evaluate()["cohorts"]["field-call"]["overall"]["gold"]
        self.assertIsNone(arm["timely_warning_recall_all_risky"])
        self.assertEqual(arm["coverage"]["events"], 0)
        self.assertEqual(arm["benign_warning_missing_outcome_bounds"]["upper"], 1.0)

    def test_field_screen_never_claims_readiness(self):
        original_manifest, original_outcomes = self.manifest_rows[:], self.outcome_rows[:]
        self.manifest_rows = original_manifest[6:]
        self.outcome_rows = original_outcomes[6:]
        self.assertEqual(self.evaluate()["field_observation_screen"]["status"],
                         "no_field_calls_enrolled")
        self.manifest_rows = [original_manifest[0], original_manifest[3]]
        self.outcome_rows = [original_outcomes[0], original_outcomes[3]]
        self.assertEqual(self.evaluate()["field_observation_screen"]["status"],
                         "field_observations_require_study_review")
        self.outcome_rows[1] = f"{key(4)},abstained,,,not-run,,"
        self.assertEqual(self.evaluate()["field_observation_screen"]["status"],
                         "incomplete_field_observations")

    def test_manifest_rejects_reused_groups_and_wrong_cue(self):
        original = self.manifest_rows[:]
        for row in (
            original[1].replace(key(12), key(11)),
            original[1].replace(",200,500,", ",500,500,"),
            original[1].replace("field-call", "speech-control"),
        ):
            self.manifest_rows = [original[0], row] + original[2:]
            with self.assertRaises(ValueError):
                self.evaluate()

    def test_five_second_boundary(self):
        self.manifest_rows = [
            f"{key(i)},{key(i+10)},scripted-call,hi-en,arm32,host,risky,1000,{d},10000"
            for i, d in enumerate((9000, 6000, 9000, 9000, 9000), 1)
        ]
        self.outcome_rows = [
            f"{key(1)},scored,,6000,not-run,,",
            f"{key(2)},scored,6000,6000,not-run,,",
            f"{key(3)},scored,6000,6001,not-run,,",
            f"{key(4)},abstained,,,not-run,,",
            f"{key(5)},scored,,999,not-run,,",
        ]
        manifest = csv_bytes(MANIFEST, self.manifest_rows)
        report = score(manifest, csv_bytes(OBSERVATIONS, self.outcome_rows),
                       hashlib.sha256(manifest).hexdigest(), harm_deadlines=True)
        arm = report["cohorts"]["scripted-call"]["overall"]["asr"]
        self.assertEqual(arm["timely_warning_recall_all_risky"]["events"], 2)
        self.assertEqual(arm["five_second_warning_recall_all_risky"]["estimate"], 1 / 5)
        self.assertEqual(arm["five_second_any_recall_all_risky"]["estimate"], 2 / 5)
        self.assertNotIn("five_second_warning_recall_all_risky",
                         self.evaluate()["cohorts"]["scripted-call"]["overall"]["asr"])

    def test_cli_hash_flow(self):
        with TemporaryDirectory() as tmp:
            directory = Path(tmp)
            manifest = directory / "manifest.csv"
            outcomes = directory / "outcomes.csv"
            manifest.write_bytes(csv_bytes(MANIFEST, self.manifest_rows))
            outcomes.write_bytes(csv_bytes(OBSERVATIONS, self.outcome_rows))
            command = [sys.executable, str(Path(__file__).with_name("field_quality.py")), str(manifest)]
            freeze = subprocess.check_output(command, text=True).strip()
            self.assertEqual(freeze, hashlib.sha256(manifest.read_bytes()).hexdigest())
            score_cmd = command + [str(outcomes), "--sha256", freeze]
            output = json.loads(subprocess.check_output(score_cmd, text=True))
            self.assertEqual(output, self.evaluate())
            opted_in = json.loads(subprocess.check_output(score_cmd + ["--harm-deadlines"], text=True))
            self.assertEqual(opted_in["cohorts"]["field-call"]["overall"]["asr"]
                             ["five_second_warning_recall_all_risky"]["events"], 1)
            manifest.write_bytes(manifest.read_bytes().replace(b"arm32", b"arm99", 1))
            check = subprocess.run(score_cmd, capture_output=True, text=True)
            self.assertEqual(check.returncode, 2)
            self.assertIn("Manifest SHA-256 mismatch", check.stderr)
            self.assertNotIn("arm99", check.stderr)


if __name__ == "__main__":
    unittest.main()
