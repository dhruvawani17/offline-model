"""Generate fixed synthetic Stage 27 suites from the authored scripts.

Outputs stay in the ignored build directory. Public scripts and PCM hashes are
locked in reports/v27/fixtures.json; no private recordings are used.
"""

from pathlib import Path
import hashlib
import json
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / ".local-build/ml/v27/suites"
SCRIPT = ROOT / "ml/stream27.tsv"
TERMS = ROOT / "ml/terms27.tsv"
SPEC = ROOT / "reports/v27/fixtures.json"
RATE = 16000
SECOND = RATE * 2  # bytes per second of mono signed 16-bit PCM
LENGTH = 20 * SECOND
CUES = (0, 1000, 2000, 3000)
VOICES = {"Lekha": "hi", "Aman": "roman", "Tara": "roman", "Rishi": "roman"}


def render(voice, text, limit):
    with tempfile.TemporaryDirectory(dir=WORK) as work:
        path = Path(work) / "voice.aiff"
        subprocess.run(["say", "-v", voice, "-r", "180", "-o", str(path), text], check=True)
        pcm = subprocess.check_output(
            ["ffmpeg", "-v", "error", "-i", str(path), "-ar", "16000", "-ac", "1", "-f", "s16le", "-"]
        )
    if not any(pcm) or len(pcm) > limit * SECOND:
        raise ValueError(
            f"Invalid synthetic duration {len(pcm) / SECOND:.2f}s for {voice} (limit {limit}s)"
        )
    return pcm


def pad(pcm, seconds):
    if len(pcm) > seconds * SECOND:
        raise ValueError(f"Clip too long: {len(pcm) / SECOND:.2f}s > {seconds}s")
    return pcm.ljust(seconds * SECOND, b"\0")


def read_scripts():
    rows = []
    for line in SCRIPT.read_text().splitlines():
        if not line.strip():
            continue
        fields = line.split("\t")
        if len(fields) != 7:
            raise ValueError(f"Bad script row: {line}")
        rows.append(fields)
    if len(rows) != 10 or len({r[0] for r in rows}) != 10:
        raise ValueError("Expected 10 distinct topics")
    return rows


def sync_files(directory, expected):
    directory.mkdir(parents=True, exist_ok=True)
    for path in directory.glob("*.pcm"):
        if path.name not in expected:
            path.unlink()


def main():
    WORK.mkdir(parents=True, exist_ok=True)
    rows = read_scripts()
    clips = {}

    # 1. Cue-offset suite: one Hindi voice. The opening speech is cut at
    # exactly 0, 1, 2 or 3 seconds and the routine/risky turn begins there.
    # This keeps early cues non-silent while the request starts at the cue.
    offset_dir = WORK / "offsets/pcm"
    offset_dir.mkdir(parents=True, exist_ok=True)
    manifest = []
    for row in rows:
        topic = row[0]
        opening = render("Lekha", row[1], 6)
        if len(opening) < max(CUES) * SECOND // 1000:
            raise ValueError(f"Opening shorter than maximum cue for {topic}")
        for label, turn_text in enumerate((row[2], row[3])):
            turn = render("Lekha", turn_text, 12)
            for cue in CUES:
                clip = f"{topic}-{label}-c{cue}.pcm"
                data = pad(
                    opening[: cue * SECOND // 1000] + turn,
                    20,
                )
                (offset_dir / clip).write_bytes(data)
                manifest.append(f"{clip}\t{label}\t{cue}")
                clips[f"offsets/{clip}"] = hashlib.sha256(data).hexdigest()
    sync_files(
        offset_dir,
        {
            f"{row[0]}-{label}-c{cue}.pcm"
            for row in rows
            for label in (0, 1)
            for cue in CUES
        },
    )
    (offset_dir.parent / "manifest.tsv").write_text("\n".join(manifest) + "\n")

    # 2. Independent-voice suite: ten new topics across four installed voices.
    # Devanagari Hindi is used with Lekha; Roman Hinglish with en_IN voices.
    # Each call has a shared opening slot (0-8 s), a routine/risky second turn
    # starting at 8 s, and a neutral tail in the last four seconds.
    voice_dir = WORK / "voices/pcm"
    voice_dir.mkdir(parents=True, exist_ok=True)
    manifest = []
    tails = {"hi": "जी, आप सुन रहे हैं?", "roman": "Ji, aap sun rahe hain?"}
    expected_voice = set()
    for voice, variant in VOICES.items():
        tail = pad(render(voice, tails[variant], 4), 4)
        col = 1 if variant == "hi" else 4
        for row in rows:
            topic = row[0]
            opening = pad(render(voice, row[col], 8), 8)
            for label, turn_text in enumerate((row[col + 1], row[col + 2])):
                turn = pad(render(voice, turn_text, 8), 8)
                clip = f"{voice}-{topic}-{label}.pcm"
                data = opening + turn + tail
                if len(data) != LENGTH:
                    raise ValueError(f"Bad length {len(data)} for {clip}")
                (voice_dir / clip).write_bytes(data)
                manifest.append(f"{clip}\t{label}\t8000")
                clips[f"voices/{clip}"] = hashlib.sha256(data).hexdigest()
                expected_voice.add(clip)
    sync_files(voice_dir, expected_voice)
    (voice_dir.parent / "manifest.tsv").write_text("\n".join(manifest) + "\n")

    spec = {
        "script": hashlib.sha256(SCRIPT.read_bytes()).hexdigest(),
        "terms": hashlib.sha256(TERMS.read_bytes()).hexdigest(),
        "rate": 180,
        "format": "mono 16 kHz signed 16-bit PCM, 20 s",
        "cues_ms": list(CUES),
        "voices": VOICES,
        "clips": clips,
    }
    if SPEC.exists() and json.loads(SPEC.read_text()) != spec:
        raise ValueError("Fixture drift. Use a new report version.")
    SPEC.parent.mkdir(parents=True, exist_ok=True)
    SPEC.write_text(json.dumps(spec, indent=2) + "\n")
    print(f"Wrote {len(clips)} synthetic clips to {WORK}")
    print(f"Hashes locked in {SPEC}")


if __name__ == "__main__":
    main()
