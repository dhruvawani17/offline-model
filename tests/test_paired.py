"""Fictional timestamps only. No competitor measurements."""

import hashlib
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from paired import HEADER, OBS, compare, score


def table(header, rows):
    return (
        header + "\n" + "".join(f"{i:032x}\t{r}\n" for i, r in enumerate(rows))
    ).encode()


class PairedTest(unittest.TestCase):
    def setUp(self):
        self.manifest = table(
            HEADER,
            [
                "hi-en\t1\t100\t200\t300\t1\t1",
                "hi\t1\t100\t200\t300\t1\t1",
                "hi-en\t0\t0\t0\t300\t1\t1",
                "hi-en\t0\t0\t0\t300\t1\t1",
                "mr\t1\t100\t200\t300\t1\t0",
                "en-IN\t0\t0\t0\t300\t0\t0",
            ],
        )
        self.obs = [
            "none\t100\t200",
            "150\tnone\t99",
            "2\t3\tnone",
            "none\tnone\t100",
            "none\t150\tNA",
            "NA\tNA\tNA",
        ]
        self.sha = hashlib.sha256(self.manifest).hexdigest()

    def test_time_and_eligibility(self):
        report = score(self.manifest, table(OBS, self.obs), self.sha)
        self.assertEqual(report["paired"], 4)
        self.assertEqual(
            report["excluded"], {"both_unavailable": 1, "google_unavailable": 1}
        )
        pool = report["pooled"]
        self.assertEqual(pool["counts"]["google_premature"], 1)
        self.assertEqual(pool["counts"]["google_late"], 1)
        self.assertEqual(pool["timely_high"]["saath"], 1)
        self.assertEqual(pool["counts"]["saath_timely_any"], 2)
        self.assertEqual(pool["false_any"]["saath"], 1)
        self.assertEqual(pool["false_any"]["google"], 1)
        self.assertIsNone(report["by_language"]["hi"]["false_any"])
        self.assertIsNone(pool["google_p95_timely_ms"])
        self.assertEqual(pool["jointly_timely_latency"]["n"], 0)
        self.assertIsNone(pool["jointly_timely_latency"]["median_saath_minus_google_ms"])
        unavailable = report["enrollment_by_language_and_label"]
        self.assertIn({
            "language": "mr", "label": "risky", "enrolled": 1, "paired": 0,
            "saath_unavailable": 0, "google_unavailable": 1, "both_unavailable": 0,
        }, unavailable)
        self.assertIn({
            "language": "en-IN", "label": "legitimate", "enrolled": 1, "paired": 0,
            "saath_unavailable": 0, "google_unavailable": 0, "both_unavailable": 1,
        }, unavailable)

    def test_matched_latency_and_all_paired_risky_five_second_denominator(self):
        manifest = table(HEADER, ["hi\t1\t100\t7100\t8000\t1\t1"] * 6)
        obs = table(OBS, [
            "none\t2100\t3100",    # Both within five seconds.
            "none\t5100\t5101",    # Equality counts for five seconds, not the deadline.
            "none\t200\tnone",     # Saath-only; missing comparator alert.
            "150\t7100\t300",      # Google-only; Saath warning at harm deadline is late.
            "none\t99\tnone",      # Premature warning never counts.
            "none\tnone\t7000",    # Timely before harm, but slower than five seconds.
        ])
        pool = score(manifest, obs, hashlib.sha256(manifest).hexdigest())["pooled"]
        self.assertEqual(pool["timely_high"]["saath"], 3)
        self.assertEqual(pool["timely_high"]["google"], 4)
        self.assertEqual(pool["timely_high_within_5s"]["saath"]["estimate"], 3 / 6)
        self.assertEqual(pool["timely_high_within_5s"]["google"]["estimate"], 2 / 6)
        self.assertEqual(pool["saath_timely_latency_samples"], 3)
        self.assertEqual(pool["google_timely_latency_samples"], 4)
        self.assertEqual(pool["google_p95_timely_ms"], 6900)
        self.assertEqual(pool["jointly_timely_latency"], {
            "n": 2,
            "saath_p50_ms": 3500.0, "google_p50_ms": 4000.5,
            "saath_p95_ms": 5000, "google_p95_ms": 5001,
            "median_saath_minus_google_ms": -500.5,
        })

    def test_cli_pre_registered_digest_and_private_case_ids(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            manifest, observations = root / "cohort.tsv", root / "obs.tsv"
            manifest.write_bytes(self.manifest)
            observations.write_bytes(table(OBS, self.obs))
            cmd = [sys.executable, str(Path(__file__).resolve().parents[1] / "ml/paired.py"),
                   str(manifest)]
            digest = subprocess.check_output(cmd, text=True).strip()
            cmd += [str(observations), "--sha256", digest]
            result = subprocess.check_output(cmd, text=True)
            self.assertEqual(json.loads(result)["paired"], 4)
            self.assertNotIn("0" * 32, result)
            manifest.write_bytes(self.manifest.replace(b"hi-en", b"mr", 1))
            denied = subprocess.run(cmd, capture_output=True, text=True)
            self.assertEqual(denied.returncode, 2)
            self.assertEqual(denied.stdout, "")

    def test_reject_missing_duplicate_or_changed_input(self):
        obs = table(OBS, self.obs)
        for bad in [
            table(OBS, self.obs[:-1]),
            obs + obs.splitlines()[1] + b"\n",
            obs.replace(b"\t100\t", b"\t301\t"),
            obs.replace(b"\t100\t", b"\tNA\t"),
            obs.replace(b"none", b""),
        ]:
            with self.assertRaises(ValueError):
                score(self.manifest, bad, self.sha)
        with self.assertRaises(ValueError):
            score(self.manifest.replace(b"hi-en", b"mr"), obs, self.sha)

    def test_no_measurement_is_no_result(self):
        manifest = table(HEADER, ["hi\t1\t100\t200\t300\t0\t0"] * 6)
        report = score(
            manifest,
            table(OBS, ["NA\tNA\tNA"] * 6),
            hashlib.sha256(manifest).hexdigest(),
        )
        self.assertEqual(report["paired"], 0)
        self.assertIsNone(report["pooled"]["timely_high"])

    def test_no_post_hoc_exclusions(self):
        self.obs[0] = "NA\tNA\tNA"
        with self.assertRaises(ValueError):
            score(self.manifest, table(OBS, self.obs), self.sha)

    def test_uncertainty(self):
        self.assertLess(compare([(True, False)], True)["lower"], 0)
        self.assertGreater(compare([(True, False)] * 100, True)["lower"], 0)
        self.assertGreater(compare([(False, False)] * 300, False)["upper"], 0.0025)
        self.assertLess(compare([(False, False)] * 5000, False)["upper"], 0.0025)


if __name__ == "__main__":
    unittest.main()
