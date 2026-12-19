"""Exercise the USB benchmark script without a phone or actual audio data."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


SCRIPT = Path(__file__).with_name("phone-benchmark.sh").resolve()
ADB = """#!/bin/bash
printf '%s\\n' "$*" >> adb.log
case "$*" in
  'get-state') echo device;;
  'shell settings get global airplane_mode_on') printf '%s\\r\\n' "$AIRPLANE";;
  'shell settings get global wifi_on') printf '%s\\r\\n' "$WIFI";;
  'shell am instrument -w '*)
    printf '%s\\r\\n' "$METRICS"
    exit "$INSTRUMENT_EXIT";;
  'shell -T run-as org.saath.app sh -c '*)
    cat > captured.pcm;;
  'shell -T run-as org.saath.app rm -f files/benchmark.pcm')
    if [[ $CLEANUP_FAIL == 1 ]]; then exit 1; fi
    rm -f captured.pcm;;
esac
"""
FFMPEG = """#!/bin/bash
printf '%s\\n' "$*" >> ffmpeg.log
if [[ $FFMPEG_FAIL == 1 ]]; then exit 1; fi
printf fake-pcm
"""


class PhoneBenchmarkTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.cwd = Path(temp.name)
        self.env = dict(os.environ, PATH=f"{temp.name}:{os.environ['PATH']}")
        self.env.update(AIRPLANE="1", WIFI="0", CLEANUP_FAIL="0", FFMPEG_FAIL="0",
                        INSTRUMENT_EXIT="0", METRICS="INSTRUMENTATION_RESULT: windows=30\nINSTRUMENTATION_CODE: -1")
        for name, body in (("adb", ADB), ("ffmpeg", FFMPEG)):
            path = self.cwd / name
            path.write_text(body)
            path.chmod(0o755)
        fixtures = self.cwd / ".local-build/speech"
        fixtures.mkdir(parents=True)
        (fixtures / "en.pcm").write_bytes(b"fixture")
        (fixtures / "hi.pcm").write_bytes(b"fixture")

    def bench(self, *args):
        return subprocess.run(["bash", str(SCRIPT), *args], cwd=self.cwd, env=self.env,
                              capture_output=True, text=True, check=False)

    def test_success_clears_fixture(self):
        result = self.bench()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertFalse((self.cwd / "captured.pcm").exists())
        self.assertIn("windows=30", result.stdout)

    def test_selected_pack_uses_matching_fixture(self):
        self.assertEqual(self.bench("hi").returncode, 0)
        self.assertIn(".local-build/speech/hi.pcm", (self.cwd / "ffmpeg.log").read_text())
        self.assertNotIn("speech/en.pcm", (self.cwd / "ffmpeg.log").read_text())

    def test_missing_pack_fixture_does_not_use_english(self):
        result = self.bench("hi-en")
        self.assertEqual(result.returncode, 2)
        self.assertFalse((self.cwd / "adb.log").exists())

    def test_pack_can_use_an_explicit_fixture(self):
        fixture = self.cwd / "local opt-in test.pcm"
        fixture.write_bytes(b"fixture")
        result = self.bench("hi-en", "30", str(fixture))
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(str(fixture), (self.cwd / "ffmpeg.log").read_text())

    def test_requires_airplane_mode_and_wifi_off_before_install(self):
        for setting, value in (("AIRPLANE", "0"), ("WIFI", "1")):
            with self.subTest(setting=setting):
                self.env.update(AIRPLANE="1", WIFI="0")
                self.env[setting] = value
                self.assertEqual(self.bench().returncode, 2)
                self.assertNotIn("install", (self.cwd / "adb.log").read_text())

    def test_wrong_window_count_or_error_code_fails_and_cleans_up(self):
        for metrics in ("INSTRUMENTATION_RESULT: error_type=IOException\nINSTRUMENTATION_CODE: 0",
                        "INSTRUMENTATION_RESULT: windows=20\nINSTRUMENTATION_CODE: -1",
                        "INSTRUMENTATION_CODE: -1",
                        "INSTRUMENTATION_RESULT: windows=30\nINSTRUMENTATION_ABORTED: crashed\nINSTRUMENTATION_CODE: -1"):
            with self.subTest(metrics=metrics):
                self.env["METRICS"] = metrics
                self.assertEqual(self.bench().returncode, 1)
                self.assertFalse((self.cwd / "captured.pcm").exists())

    def test_adb_transport_failure_cleans_up(self):
        self.env["INSTRUMENT_EXIT"] = "7"
        self.assertEqual(self.bench().returncode, 7)
        self.assertFalse((self.cwd / "captured.pcm").exists())

    def test_failed_converter_cleans_up_and_skips_instrumentation(self):
        self.env["FFMPEG_FAIL"] = "1"
        self.assertEqual(self.bench().returncode, 1)
        self.assertNotIn("am instrument", (self.cwd / "adb.log").read_text())
        self.assertFalse((self.cwd / "captured.pcm").exists())

    def test_cleanup_failure_is_visible(self):
        self.env["CLEANUP_FAIL"] = "1"
        result = self.bench()
        self.assertEqual(result.returncode, 1)
        self.assertIn("Could not remove", result.stderr)

    def test_invalid_loop_counts_are_rejected_before_device_access(self):
        for loops in ("19", "1001", "030", "abc", "99999999999"):
            with self.subTest(loops=loops):
                self.assertEqual(self.bench("auto", loops).returncode, 2)
        self.assertFalse((self.cwd / "adb.log").exists())

    def test_paced_benchmark_requires_duration_and_exact_frames(self):
        self.env["METRICS"] = ("INSTRUMENTATION_RESULT: stream_seconds=8\n"
                               "INSTRUMENTATION_RESULT: stream_frames=400\n"
                               "INSTRUMENTATION_CODE: -1")
        result = self.bench("auto", "30", "", "8")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("-e stream_seconds 8", (self.cwd / "adb.log").read_text())
        self.assertFalse((self.cwd / "captured.pcm").exists())
        for bad in (self.env["METRICS"].replace("frames=400", "frames=399"),
                    self.env["METRICS"].replace("seconds=8", "seconds=9"),
                    self.env["METRICS"].replace("frames=400", "windows=30")):
            with self.subTest(bad=bad):
                self.env["METRICS"] = bad
                self.assertEqual(self.bench("auto", "30", "", "8").returncode, 1)

    def test_bad_paced_duration_does_not_touch_device(self):
        for seconds in ("", "0", "07", "7", "1801", "abc"):
            with self.subTest(seconds=seconds):
                self.assertEqual(self.bench("auto", "30", "", seconds).returncode, 2)
        self.assertFalse((self.cwd / "adb.log").exists())


if __name__ == "__main__":
    unittest.main()
