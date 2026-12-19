import hashlib
import unittest

from voice_origin_gate import score


class VoiceOriginGateTest(unittest.TestCase):
    def study(self, change=None):
        records = [("human", "none", "no-flag")] * 400
        records += [("human-replay", "none", "no-flag")] * 400
        records += [("synthetic", "tts-d", "flag")] * 12
        records += [("clone", f"clone-{family}", "flag")
                    for family in ("a", "b", "c") for _ in range(45)]
        if change is not None:
            change(records)
        rows = ["case,group,language,route,origin,family"]
        outcomes = ["case,outcome"]
        for i, (origin, family, result) in enumerate(records, 1):
            rows.append(f"{i:032x},{(100000+i):032x},hi,shared,{origin},{family}")
            outcomes.append(f"{i:032x},{result}")
        return ("\n".join(rows).encode(), "\n".join(outcomes).encode())

    def report(self, raw, rows, required=None):
        cells = {("hi", "shared")} if required is None else required
        return score(raw, rows, hashlib.sha256(raw).hexdigest(), cells)

    def test_fixture_can_pass_screen_but_has_no_field_claim(self):
        report = self.report(*self.study())
        self.assertTrue(report["screen_pass"])
        self.assertIn("Numeric research screen only", report["note"])

    def test_freeze_only_missing_cell_and_unavailable_do_not_pass(self):
        raw, rows = self.study()
        self.assertFalse(self.report(raw, None)["screen_pass"])
        self.assertFalse(self.report(raw, rows, {("hi-en", "speakerphone")})["screen_pass"])
        modified = self.study(lambda records: records.__setitem__(0, ("human", "none", "error")))
        self.assertFalse(self.report(*modified)["screen_pass"])

    def test_false_flags_and_clone_abstentions_are_counted(self):
        modified = self.study(lambda records: records.__setitem__(0, ("human", "none", "flag")))
        self.assertFalse(self.report(*modified)["screen_pass"])
        def abstain(records):
            records[-12:] = [("clone", "clone-c", "abstained")] * 12
        result = self.report(*self.study(abstain))
        self.assertFalse(result["screen_pass"])
        entry = next(f for f in result["by_family"] if f["family"] == "clone-c")
        self.assertEqual((entry["flags"], entry["enrolled"], entry["abstained"]), (33, 45, 12))

    def test_rejects_changed_manifest_missing_and_duplicates(self):
        raw, rows = self.study()
        with self.assertRaises(ValueError):
            score(raw, rows, "0"*64, {("hi", "shared")})
        with self.assertRaises(ValueError):
            self.report(raw, rows.rsplit(b"\n", 1)[0])
        with self.assertRaises(ValueError):
            self.report(raw + b"\n" + raw.rsplit(b"\n", 1)[-1], rows)


if __name__ == "__main__":
    unittest.main()
