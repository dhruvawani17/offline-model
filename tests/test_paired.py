"""Fictional timestamps only. No competitor measurements."""

import hashlib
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
