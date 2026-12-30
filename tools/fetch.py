"""Fetch pinned public build inputs. Never runs on the Android device."""
from pathlib import Path
import hashlib
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
def ensure(dest, url, sha):
    target = root / dest
    target.parent.mkdir(parents=True, exist_ok=True)
    def digest(path):
        with path.open('rb') as f:
            h = hashlib.sha256()
            for chunk in iter(lambda: f.read(1048576), b''):
                h.update(chunk)
            return h.hexdigest()
    if target.exists():
        if digest(target) != sha:
            sys.exit(f'Unexpected local contents in {dest}. Refusing to replace.')
        print('Verified', dest)
        return
    part = target.with_suffix(target.suffix + '.part')
    subprocess.run(['curl', '-fsSL', '--proto', '=https', '--retry', '2', url, '-o', str(part)], check=True)
    if digest(part) != sha:
        sys.exit(f'Checksum failed for {dest}')
    part.replace(target)
    print('Installed', dest)

def ensure_host_ort():
    ensure('.local-build/ort.jar','https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime/1.22.0/onnxruntime-1.22.0.jar',
           '41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45')

# The CPU text host has no need for Sherpa, Whisper, the diagnostic model or private audio.
if sys.argv[1:] == ['--host-text-tests']:
    ensure_host_ort()
    sys.exit(0)

assets = 'detector/src/main/assets/'
speech = 'https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/bb53ee204431c90d314c1cc08d28d23e5b7927cc/'
sherpa = 'https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.20/'
for name, sha in {
    'base-decoder.int8.onnx':'9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d',
    'base-encoder.int8.onnx':'0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11',
    'base-tokens.txt':'b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126'
}.items():
    ensure(assets+name,speech+name,sha)
if '--dhwani' in sys.argv:
    ensure('.local-build/ml/dhwani/best_model.onnx',
           'https://huggingface.co/ayush2635/Dhwani-Multilingual-Deepfake-Audio-Detection-Model/resolve/ee0187142973e1f02050e47d2a31c55ee0263065/best_model.onnx',
           'd1c232bf4d7990526804b375c15804c0ee4e9b566478b908c5a57431491b7342')
if '--legacy-aasist' in sys.argv:
    ensure(assets+'aasist.onnx','https://huggingface.co/SpeechAntiSpoofingBenchmarks/AASIST/resolve/a8efb6cab7018908f7c96857c36aeba11f2ba2a2/aasist.onnx',
       '130e536266b7c537f9a13029e1612a9f392fd1cc827783683b6d1c062a3db5e1')
ensure('vendor/sherpa.aar',sherpa+'sherpa-onnx-static-link-onnxruntime-1.12.20.aar',
       'c8a88a8390ea699b24c49a31c56e8b2e3515c5cd5a2a49f8555a3b3fd68d253a')
if '--mac-tests' in sys.argv:
    ensure('.local-build/mac.tar.bz2',sherpa+'sherpa-onnx-v1.12.20-osx-arm64-jni.tar.bz2',
           '13375baae361414eaec35eacdd69a0637358493015f9be22c07edb52f9184fb6')
    ensure_host_ort()
if '--vad' in sys.argv:
    ensure('.local-build/ml/vad/silero_vad.onnx',
           'https://raw.githubusercontent.com/snakers4/silero-vad/6478567951ae5c9979ad7b234185b5515f4be7a1/src/silero_vad/data/silero_vad.onnx',
           '2623a2953f6ff3d2c1e61740c6cdb7168133479b267dfef114a4a3cc5bdd788f')
