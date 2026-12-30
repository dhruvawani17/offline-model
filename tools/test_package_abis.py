"""Host regression for the real `tools/package.py` entry point."""

from pathlib import Path
import os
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
        from package_assets import CORE, LID
        self.touch("tools/package_assets.py", (ROOT / "tools/package_assets.py").read_bytes())
        self.tool = self.root/'build-tools/35.0.0/aapt2'
        from test_benchmark_manifest import STANDARD
        stub = """#!/bin/sh
case "$3" in
  */app-debug.apk) echo '  E: manifest (line=2)'
    echo '    A: package="org.saath.app"'
    exit 0 ;;
esac
cat <<'EOF'
""" + STANDARD + "EOF\n"
        self.touch('build-tools/35.0.0/aapt2', stub.encode())
        self.tool.chmod(0o700)
        self.signer = self.tool.with_name('apksigner')
        self.signer.write_text("#!/bin/sh\necho 'Signer #1 certificate SHA-256 digest: " + "a"*64 + "'\n")
        self.signer.chmod(0o700)
        required = (
            "V2-RESULTS.md", "SDK.md", "ml/README.md", "ml/host-tests.tsv",
            "reports/evaluation.json", "reports/model.json", "reports/training.json",
            "tools/phone-benchmark.sh", "tools/test-clips.sh",
            "app/src/androidTest/java/org/saath/app/OfflineBenchmark.java",
        )
        for file in required:
            self.touch(file, b"fixture")
        for name in CORE.split():
            self.touch("detector/src/main/assets/"+name, b"fixture")
        for name in LID.split():
            self.touch("app/src/main/assets/"+name, b"fixture")
        self.test_apk = "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
        self.zip(self.test_apk, {"AndroidManifest.xml": b"fixture", "classes.dex": b"fixture"})
        self.zip("detector/build/outputs/aar/detector-release.aar", {
            "assets/"+name: b"fixture" for name in CORE.split()
        })
        self.vendor = {f"jni/{abi}/{SHERPA}": elf(abi) for abi in (ARM64, ARM32)}
        self.apk = {"assets/"+name: b"fixture" for name in CORE.split()+LID.split()}
        self.apk["AndroidManifest.xml"] = b"fixture"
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
            [sys.executable, "tools/package.py"], cwd=self.root, text=True, env=dict(os.environ, ANDROID_HOME=str(self.root)),
            capture_output=True, check=False,
        )

    def verify_explicit_abi(self, abi):
        self.zip("test.apk", self.apk)
        self.zip("vendor/sherpa.aar", self.vendor)
        return subprocess.run(
            [sys.executable, "tools/package_abis.py", "test.apk", "vendor/sherpa.aar", "--only-abi", abi],
            cwd=self.root, text=True, env=dict(os.environ, ANDROID_HOME=str(self.root)), capture_output=True, check=False,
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

    def test_benchmark_payload_rejected_before_export(self):
        for entry in ("assets/controls30/a.pcm", "base/assets/test", "other.wav", "notes.txt"):
            with self.subTest(entry=entry):
                self.zip(self.test_apk, {"AndroidManifest.xml": b"x", "classes.dex": b"x", entry: b"x"})
                self.assert_failure("Unexpected benchmark APK contents")
                self.assertFalse((self.root / "out/saath-benchmark.apk").exists())

    def test_signer_mismatch_before_export(self):
        self.signer.write_text("""#!/bin/sh
case "$3" in
  *androidTest.apk) digest=%s ;;
  *) digest=%s ;;
esac
echo "Signer #1 certificate SHA-256 digest: $digest"
""" % ('a'*64, 'b'*64))
        self.assert_failure("signing certificates differ")
        self.assertFalse((self.root / "out/saath-benchmark.apk").exists())

    def test_invalid_verification_before_export(self):
        valid = self.signer.read_text()
        for stub, error in [(valid+'exit 1\n','CalledProcessError'),
                            (valid+valid,'exactly one'), ('#!/bin/sh\n','exactly one'),
                            (valid.replace('a'*64, 'abc'), 'Invalid debug APK certificate'),
                            (valid.replace('certificate', 'public key'), 'exactly one')]:
            with self.subTest(error=error):
                self.signer.write_text(stub)
                self.assert_failure(error)
                self.assertFalse((self.root / "out/saath-benchmark.apk").exists())

    def test_wrong_target_before_copy(self):
        self.tool.write_text(self.tool.read_text().replace(')="org.saath.app"', ')="org.saath.app.lab"'))
        self.assert_failure("Unexpected benchmark manifest attribute")
        self.assertFalse((self.root / "out/saath-benchmark.apk").exists())

    def test_wrong_app_before_copy(self):
        self.tool.write_text(self.tool.read_text().replace('org.saath.app"', 'org.saath.app.lab"',1))
        self.assert_failure("Unexpected benchmark manifest attribute")
        self.assertFalse((self.root / "out/saath-benchmark.apk").exists())

    def test_missing_application_manifest(self):
        del self.apk["AndroidManifest.xml"]
        self.assert_failure("Missing or duplicate app manifest")

    def test_lab_build_still_rejected(self):
        self.apk["assets/saath21.bin"] = b"lab"
        self.assert_failure("Lab build detected")


if __name__ == "__main__":
    unittest.main()
