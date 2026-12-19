"""Host regression for the real `tools/package.py` entry point."""

from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
ARM64 = "arm64-v8a"
ARM32 = "armeabi-v7a"
SHERPA = "libsherpa-onnx-jni.so"
ORT = ["libonnxruntime.so", "libonnxruntime4j_jni.so"]


def elf(abi):
    """Minimal little-endian ELF header with the requested class and machine."""
    klass, machine, size = (2, 183, 64) if abi == ARM64 else (1, 40, 52)
    head = bytearray(size)
    head[:7] = b"\x7fELF" + bytes([klass, 1, 1])
    struct.pack_into("<HHI", head, 16, 3, machine, 1)
    return bytes(head)


class PackageAbiTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.touch("tools/package.py", (ROOT / "tools/package.py").read_bytes())
        self.touch("tools/package_abis.py", (ROOT / "tools/package_abis.py").read_bytes())
        required = (
            "V2-RESULTS.md", "SDK.md", "ml/README.md", "ml/host-tests.tsv",
            "reports/evaluation.json", "reports/model.json", "reports/training.json",
            "tools/phone-benchmark.sh", "tools/test-clips.sh",
            "app/src/androidTest/java/org/saath/app/OfflineBenchmark.java",
        )
        for file in required:
            self.touch(file, b"fixture")
        self.touch("detector/src/main/assets/intent.onnx", b"fixture")
        self.touch("app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk", b"benchmark")
        self.zip("detector/build/outputs/aar/detector-release.aar", {
            "assets/intent.onnx": b"fixture",
        })
        self.vendor = {f"jni/{abi}/{SHERPA}": elf(abi) for abi in (ARM64, ARM32)}
        self.apk = {"assets/intent.onnx": b"fixture"}
        for abi in (ARM64, ARM32):
            self.apk.update({f"lib/{abi}/{lib}": elf(abi) for lib in [SHERPA, *ORT]})

    def touch(self, filename, contents):
        path = self.root / filename
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(contents)

    def zip(self, filename, files):
        path = self.root / filename
        path.parent.mkdir(parents=True, exist_ok=True)
        with ZipFile(path, "w") as out:
            for entry, content in files.items():
                out.writestr(entry, content)

    def package(self):
        self.zip("app/build/outputs/apk/debug/app-debug.apk", self.apk)
        self.zip("vendor/sherpa.aar", self.vendor)
        return subprocess.run(
            [sys.executable, "tools/package.py"], cwd=self.root, text=True,
            capture_output=True, check=False,
        )

    def verify_explicit_abi(self, abi):
        self.zip("test.apk", self.apk)
        self.zip("vendor/sherpa.aar", self.vendor)
        return subprocess.run(
            [sys.executable, "tools/package_abis.py", "test.apk", "vendor/sherpa.aar", "--only-abi", abi],
            cwd=self.root, text=True, capture_output=True, check=False,
        )

    def test_explicit_abi_accepts_exact_32_bit_archive(self):
        self.apk = {name: data for name, data in self.apk.items() if not name.startswith(f"lib/{ARM64}/")}
        result = self.verify_explicit_abi(ARM32)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f"Verified native runtime libraries for {ARM32}", result.stdout)

    def test_explicit_abi_rejects_other_native_abis(self):
        result = self.verify_explicit_abi(ARM32)
        self.assertNotEqual(result.returncode, 0, result.stdout)
        self.assertIn(f"APK must contain only {ARM32}", result.stderr)

    def test_explicit_abi_rejects_architecture_mislabeled_at_same_path(self):
        self.apk = {name: data for name, data in self.apk.items() if not name.startswith(f"lib/{ARM64}/")}
        self.apk[f"lib/{ARM32}/{SHERPA}"] = elf(ARM64)
        result = self.verify_explicit_abi(ARM32)
        self.assertNotEqual(result.returncode, 0, result.stdout)
        self.assertIn(f"Invalid native library for {ARM32}", result.stderr)

    def assert_failure(self, expected):
        result = self.package()
        self.assertNotEqual(result.returncode, 0, result.stdout)
        self.assertIn(expected, result.stderr)
        self.assertFalse((self.root / "out/saath-test-arm64.apk").exists())
        self.assertFalse((self.root / "out/SHA256SUMS").exists())

    def test_dual_abi_archive_packages_with_legacy_artifact_name(self):
        result = self.package()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(f"Verified native runtime libraries for {ARM32}", result.stdout)
        out = self.root / "out"
        self.assertTrue((out / "saath-test-arm64.apk").is_file())
        self.assertIn("saath-sdk.zip", (out / "SHA256SUMS").read_text())

    def test_missing_32_bit_onnx_jni_rejected_before_export(self):
        del self.apk[f"lib/{ARM32}/libonnxruntime4j_jni.so"]
        self.assert_failure(f"APK is missing {ARM32} native libraries: libonnxruntime4j_jni.so")

    def test_64_bit_library_mislabeled_as_32_bit_rejected(self):
        self.apk[f"lib/{ARM32}/{SHERPA}"] = elf(ARM64)
        self.assert_failure(f"Invalid native library for {ARM32}")

    def test_missing_vendor_jni_rejected(self):
        del self.vendor[f"jni/{ARM32}/{SHERPA}"]
        self.assert_failure(f"Sherpa AAR is missing {ARM32}/{SHERPA}")

    def test_lab_build_still_rejected(self):
        self.apk["assets/saath21.bin"] = b"lab"
        self.assert_failure("Lab build detected")


if __name__ == "__main__":
    unittest.main()
