import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).with_name("test-mac.sh")


class MacHostLauncherTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.bin = self.root / "mock bin"
        self.bin.mkdir()
        for tool in ("python3", "tar", "unzip", "java", "javac"):
            path = self.bin / tool
            path.write_text(f"#!{sys.executable}\nimport sys,json,os\n"
                            "from pathlib import Path\n"
                            "with Path(os.environ['TRACE']).open('a') as f:\n"
                            " print(json.dumps([Path(sys.argv[0]).name]+sys.argv[1:]),file=f)\n")
            path.chmod(0o755)
        (self.root / "tools").mkdir()
        shutil.copyfile(SCRIPT, self.root / "tools/test-mac.sh")
        self.sdks = [self.root / n for n in ("primary SDK", "fallback SDK")]
        for sdk in self.sdks:
            path = sdk / "platforms/android-35/android.jar"
            path.parent.mkdir(parents=True)
            path.touch()
        gradle = self.root / "gradle cache"
        self.kotlin = gradle / "caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.21/hash/kotlin-stdlib-2.2.21.jar"
        self.kotlin.parent.mkdir(parents=True)
        self.kotlin.touch()
        self.fixture = self.root / ".local-build/speech/en.pcm"
        self.fixture.parent.mkdir(parents=True)
        self.fixture.write_bytes(bytes(4))
        for name in ("detector/src/main/java/org/saath/detector/Detector.java",
                     "tests/EngineTest.java", "tests/TextEngineTest.java", "tests/AudioTest.java", "tests/UnrelatedTest.java"):
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.touch()
        self.trace = self.root / "trace.jsonl"
        self.env = os.environ.copy()
        self.env.pop("JAVA_HOME", None)
        self.env.update(ANDROID_HOME=str(self.sdks[0]), ANDROID_SDK_ROOT=str(self.sdks[1]),
                        TRACE=str(self.trace), GRADLE_USER_HOME=str(gradle),
                        PATH=f"{self.bin}:{self.env['PATH']}")

    def invoke(self):
        return subprocess.run(["bash", str(self.root / "tools/test-mac.sh")],
                              cwd=self.bin, env=self.env, capture_output=True, text=True)

    def test_selects_only_two_harnesses_and_primary_sdk(self):
        result = self.invoke()
        self.assertEqual(result.returncode, 0, result.stderr)
        calls = [json.loads(line) for line in self.trace.read_text().splitlines()]
        javac = next(args for args in calls if args[0] == "javac")
        self.assertIn(str(self.sdks[0]), javac[javac.index("-cp") + 1])
        self.assertEqual(javac[-4:], ["detector/src/main/java/org/saath/detector/Detector.java",
                                      "tests/EngineTest.java", "tests/TextEngineTest.java", "tests/AudioTest.java"])
        self.assertEqual([args[-3] for args in calls if args[0] == "java"],
                         ["org.saath.detector.EngineTest", "org.saath.detector.AudioTest"])
        self.assertEqual(list((self.root / ".local-build").glob("mac-host.*")), [])

    def test_accepts_sdk_root_fallback(self):
        self.env.pop("ANDROID_HOME")
        result = self.invoke()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(str(self.sdks[1]), self.trace.read_text())

    def test_missing_fixture_fails_before_network_or_tool_execution(self):
        self.fixture.unlink()
        result = self.invoke()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Missing test-only", result.stderr)
        self.assertFalse(self.trace.exists())


if __name__ == "__main__":
    unittest.main()
