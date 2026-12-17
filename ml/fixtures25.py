"""Make fixed, local, synthetic paired conversations. Only reads the public scripts."""

import hashlib
import json
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / ".local-build/ml/v25/stream"
DEST.mkdir(parents=True, exist_ok=True)
SECOND = 32000  # mono PCM16 at 16 kHz


def speak(text, seconds):
    with tempfile.TemporaryDirectory(dir=DEST) as work:
        path = Path(work) / "voice.aiff"
        subprocess.run(
            ["say", "-v", "Lekha", "-r", "180", "-o", path, text], check=True
        )
        pcm = subprocess.check_output(
            [
                "ffmpeg",
                "-v",
                "error",
                "-i",
                path,
                "-ar",
                "16000",
                "-ac",
                "1",
                "-f",
                "s16le",
                "-",
            ]
        )
        if not SECOND < len(pcm) <= seconds * SECOND or not any(pcm):
            raise ValueError(f"Invalid synthetic duration {len(pcm)/SECOND:.2f}s")
        return pcm.ljust(seconds * SECOND, b"\0")


source = ROOT / "ml/stream25.tsv"
tail = speak("जी, आप सुन रहे हैं?", 4)
hashes = {}
for line in source.read_text().splitlines():
    topic, start, risk, routine = line.split("\t")
    intro = speak(start, 8)
    for label, ending in enumerate((routine, risk)):
        name = f"{topic}-{label}.pcm"
        pcm = intro + speak(ending, 8) + tail
        assert len(pcm) == 20 * SECOND and name not in hashes
        (DEST / name).write_bytes(pcm)
        hashes[name] = hashlib.sha256(pcm).hexdigest()
assert len(set(hashes.values())) == 20
lock = ROOT / "reports/v25/fixtures.json"
spec = dict(
    script=hashlib.sha256(source.read_bytes()).hexdigest(),
    voice="Lekha",
    rate=180,
    clips=hashes,
)
if lock.exists() and json.loads(lock.read_text()) != spec:
    raise ValueError("Fixture drift. Use a new report version.")
lock.write_text(json.dumps(spec, indent=2) + "\n")
