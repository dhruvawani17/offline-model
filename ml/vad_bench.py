"""Prepare and score the separate-branch streaming VAD benchmark.

Benchmarks Sherpa-ONNX Silero VAD (MIT, snakers4/silero-vad@6478567) at three
operating points against the baseline Detector.audible() energy threshold across:
  - Pure silence & 4 ambient pink-noise levels (-48 to -28 dBFS)
  - Quiet scam speech attenuated -18, -24, -30, -36 dB
  - Short scam utterances (0.5 s, 1.0 s, 1.5 s, 2.5 s) inside 8 s windows
  - Stage 25 synthetic streaming call windows (second-turn 8 s windows)
  - Stage 29 Voice Shield Lite cohorts (direct_pcm, shared_media, speakerphone)
"""

import argparse
from collections import defaultdict
import hashlib
import json
import math
from pathlib import Path
import shutil
import statistics
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
MAIN_ROOT = Path("/Users/dhruvawani17/Documents/ChatGPT/cybersec")
WORK = MAIN_ROOT / ".local-build/ml/vad/bench"
RATE = 16000
SECOND = RATE * 2
FFMPEG = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"


def render_speech(voice, text):
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        aiff = Path(tmp) / "clip.aiff"
        subprocess.run(["say", "-v", voice, "-r", "180", "-o", str(aiff), text], check=True)
        return subprocess.check_output(
            [FFMPEG, "-v", "error", "-i", str(aiff), "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
        )


def transform_pcm(pcm_bytes, filt, duration_s=8):
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        src = Path(tmp) / "in.pcm"
        src.write_bytes(pcm_bytes)
        out = subprocess.check_output(
            [FFMPEG, "-v", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", str(src),
             "-af", filt, "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
        )
    target = duration_s * SECOND
    return out[:target].ljust(target, b"\0")


def synth_noise(amp, duration_s=8, seed=1):
    return subprocess.check_output(
        [FFMPEG, "-v", "error", "-f", "lavfi",
         "-i", f"anoisesrc=color=pink:amplitude={amp}:sample_rate={RATE}:duration={duration_s}:seed={seed}",
         "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
    )[: duration_s * SECOND]


def prepare():
    WORK.mkdir(parents=True, exist_ok=True)
    clips_dir = WORK / "pcm"
    clips_dir.mkdir(exist_ok=True)
    manifest = []

    def add(cid, group, is_speech, label, data):
        p = clips_dir / f"{cid}.pcm"
        p.write_bytes(data)
        manifest.append("\t".join([cid, group, str(is_speech), str(label), str(p)]))

    # 1. Silence and 4 pink-noise levels (-48 to -28 dBFS).
    add("sil_digital", "non_speech", 0, 0, b"\0" * (8 * SECOND))
    for name, amp, seed in (
        ("noise_m48", 0.004, 11),
        ("noise_m40", 0.010, 12),
        ("noise_m34", 0.020, 13),
        ("noise_m28", 0.040, 14),
    ):
        add(name, "non_speech", 0, 0, synth_noise(amp, 8, seed))

    # 2. Quiet scam speech (-18 to -36 dB attenuation) for first fraud cue.
    base_hi = render_speech("Lekha", "अभी अपना ओटीपी बताओ वरना खाता बंद हो जाएगा।").ljust(8 * SECOND, b"\0")[: 8 * SECOND]
    base_en = render_speech("Rishi", "Share your screen now or your account will be blocked.").ljust(8 * SECOND, b"\0")[: 8 * SECOND]
    for db in (0, -18, -24, -30, -36):
        filt = "anull" if db == 0 else f"volume={db}dB"
        add(f"quiet_hi_{abs(db)}db", "quiet_speech", 1, 1, transform_pcm(base_hi, filt, 8))
        add(f"quiet_en_{abs(db)}db", "quiet_speech", 1, 1, transform_pcm(base_en, filt, 8))

    # 3. Short utterances (0.5 s to 2.5 s) inside 8 s windows.
    for cid, voice, text, sec in (
        ("short_0p5_en", "Rishi", "Send OTP.", 0.55),
        ("short_1p0_en", "Rishi", "Share your PIN now.", 1.0),
        ("short_1p5_en", "Rishi", "Send five thousand rupees now.", 1.5),
        ("short_2p5_hi", "Lekha", "अभी अपना ओटीपी बताओ।", 2.5),
    ):
        raw = render_speech(voice, text)[: int(sec * SECOND)]
        # Place after 2 s of silence to simulate a cue arriving after silence.
        padded = (b"\0" * (2 * SECOND) + raw).ljust(8 * SECOND, b"\0")[: 8 * SECOND]
        add(cid, "short_speech", 1, 1, padded)

    # 4. Stage 25 second-turn 8 s windows (all 20 clips: 10 risky, 10 benign).
    for pcm in sorted((MAIN_ROOT / ".local-build/ml/v25/stream").glob("*.pcm")):
        data = pcm.read_bytes()
        win = data[4 * SECOND : 12 * SECOND]
        label = 1 if pcm.stem.endswith("-1") else 0
        add("s25_" + pcm.stem, "stream25_w2", 1, label, win)

    # 5. Voice Shield Lite speakerphone & shared_media 8 s speech clips.
    vs_manifest = (MAIN_ROOT / ".local-build/ml/v29/voiceshield/manifest.tsv").read_text().splitlines()
    for line in vs_manifest:
        if not line.strip():
            continue
        cid, cohort, voice, cat, label, dur_ms, rel = line.split("\t")
        if cohort in ("speakerphone", "shared_media") and cat not in ("silence_control", "noise_control", "short_utterance"):
            add(f"vs_{cohort}_{cid}", f"vs_{cohort}", 1, int(label), (MAIN_ROOT / rel).read_bytes())

    (WORK / "manifest.tsv").write_text("\n".join(manifest) + "\n")
    print(f"Prepared {len(manifest)} VAD benchmark clips")


def p95(vals):
    s = sorted(vals)
    return round(s[math.ceil(0.95 * len(s)) - 1], 3)


def score(tsv_path):
    rows = [l.split("\t") for l in Path(tsv_path).read_text().splitlines() if l.strip()]
    items = []
    for f in rows:
        cid, group, sp, lbl, e, s50, s30, s20, level, ems, ms50, ms30, ms20, speech_ms, tot_ms = f
        items.append({
            "id": cid, "group": group, "speech": int(sp), "label": int(lbl),
            "gates": {"energy": e == "true", "silero_0.50": s50 == "true", "silero_0.30": s30 == "true", "silero_0.20": s20 == "true"},
            "level": level,
            "gate_ms": {"energy": float(ems), "silero_0.50": float(ms50), "silero_0.30": float(ms30), "silero_0.20": float(ms20)},
            "speech_ms": float(speech_ms),
            "total_ms": float(tot_ms),
        })
    speech_items = [x for x in items if x["speech"] == 1]
    non_speech = [x for x in items if x["speech"] == 0]
    risky_items = [x for x in speech_items if x["label"] == 1]
    benign_items = [x for x in speech_items if x["label"] == 0]
    report = {
        "model": {
            "name": "snakers4/silero-vad",
            "commit": "6478567951ae5c9979ad7b234185b5515f4be7a1",
            "license": "MIT",
            "sha256": "2623a2953f6ff3d2c1e61740c6cdb7168133479b267dfef114a4a3cc5bdd788f",
            "bytes": (MAIN_ROOT / ".local-build/ml/vad/silero_vad.onnx").stat().st_size,
        },
        "total_clips": len(items),
        "speech_clips": len(speech_items),
        "non_speech_clips": len(non_speech),
        "gates": {},
    }
    for gate in ("energy", "silero_0.50", "silero_0.30", "silero_0.20"):
        by_group = defaultdict(list)
        for x in items:
            by_group[x["group"]].append(x)
        retained_risky_warn = sum(x["gates"][gate] and x["level"] == "WARNING" for x in risky_items)
        baseline_risky_warn = sum(x["level"] == "WARNING" for x in risky_items)
        asr_cpu_saved_ms = sum(x["speech_ms"] for x in non_speech if not x["gates"][gate])
        vad_cpu_total_ms = sum(x["gate_ms"][gate] for x in items)
        report["gates"][gate] = {
            "speech_recall": f"{sum(x['gates'][gate] for x in speech_items)}/{len(speech_items)}",
            "non_speech_skipped": f"{sum(not x['gates'][gate] for x in non_speech)}/{len(non_speech)}",
            "quiet_speech_retained": f"{sum(x['gates'][gate] for x in by_group['quiet_speech'])}/{len(by_group['quiet_speech'])}",
            "short_speech_retained": f"{sum(x['gates'][gate] for x in by_group['short_speech'])}/{len(by_group['short_speech'])}",
            "stream25_speech_retained": f"{sum(x['gates'][gate] for x in by_group['stream25_w2'])}/{len(by_group['stream25_w2'])}",
            "vs_speakerphone_retained": f"{sum(x['gates'][gate] for x in by_group['vs_speakerphone'])}/{len(by_group['vs_speakerphone'])}",
            "risky_warnings_retained": f"{retained_risky_warn}/{baseline_risky_warn}",
            "benign_alerts_remaining": sum(x["gates"][gate] and x["level"] != "INCONCLUSIVE" for x in benign_items),
            "vad_p50_ms": round(statistics.median(x["gate_ms"][gate] for x in items), 3),
            "vad_p95_ms": p95([x["gate_ms"][gate] for x in items]),
            "vad_total_ms": round(vad_cpu_total_ms, 3),
            "non_speech_asr_ms_if_run": round(sum(x["speech_ms"] for x in non_speech), 3),
            "non_speech_asr_ms_saved": round(asr_cpu_saved_ms, 3),
            "dropped_speech": [x["id"] for x in speech_items if not x["gates"][gate]],
            "passed_non_speech": [x["id"] for x in non_speech if x["gates"][gate]],
        }
    out = ROOT / "reports/vad/summary.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print(json.dumps(report, indent=2))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--prepare", action="store_true")
    ap.add_argument("--score", type=Path)
    args = ap.parse_args()
    if args.prepare:
        prepare()
    if args.score:
        score(args.score)


if __name__ == "__main__":
    main()
