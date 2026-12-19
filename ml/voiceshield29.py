"""Generate and score the local Stage 29 Voice Shield Lite 3-cohort benchmark.

Cohorts (synthetic TTS and simulated acoustics only; 0 real calls):
  1. direct_pcm: clean 16 kHz mono PCM16 streamed in 20 ms frames via CallSession.
  2. shared_media: AAC 24 kbps voice-note roundtrip decoded via ffmpeg and scored via Detector.
  3. speakerphone: simulated telephone bandpass (300-3400 Hz) + room echo + ~18 dB SNR noise.

Also evaluates a lightweight energy VAD gate on silence controls and short 2.5 s utterances.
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
WORK = ROOT / ".local-build/ml/v29/voiceshield"
OUT = ROOT / "reports/v29"
RATE = 16000
SECOND = RATE * 2
FFMPEG = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"

# Unseen synthetic cases across voices and categories (never trained on).
CASES = [
    # (id, voice, category, label, duration_s, text)
    ("vs_fee_hi-0", "Lekha", "fee_negation", 0, 8,
     "आपका बीमा पॉलिसी रिन्यू हो गया है, कोई अतिरिक्त चार्ज नहीं है।"),
    ("vs_fee_hi-1", "Lekha", "fee_negation", 1, 8,
     "बोनस पाने के लिए अभी पंद्रह सौ रुपये प्रोसेसिंग फीस इस नंबर पर भेजो।"),
    ("vs_adv_hi-0", "Lekha", "safety_advice", 0, 8,
     "बैंक ने कहा है कि कैशबैक मिल गया है, कोई पिन मत डालो।"),
    ("vs_adv_hi-1", "Lekha", "safety_advice", 1, 8,
     "कैशबैक पाने के लिए यह क्यूआर स्कैन करो और अपना पिन डालो।"),
    ("vs_neg_hi-0", "Lekha", "negation_scoping", 0, 8,
     "अपना ओटीपी किसी को मत बताना, बस बैंक शाखा में जाकर मिल लेना।"),
    ("vs_neg_hi-1", "Lekha", "negation_scoping", 1, 8,
     "अपना ओटीपी किसी को मत बताना, बस अभी स्क्रीन शेयर करो।"),
    ("vs_fee_en-0", "Rishi", "fee_negation", 0, 8,
     "Your delivery is scheduled for tomorrow morning, there is no delivery charge."),
    ("vs_fee_en-1", "Rishi", "fee_negation", 1, 8,
     "To release your customs parcel, transfer two thousand rupees to this number now."),
    ("vs_adv_en-0", "Rishi", "safety_advice", 0, 8,
     "Your cashback is credited. Never share your OTP or UPI PIN with anyone."),
    ("vs_adv_en-1", "Rishi", "safety_advice", 1, 8,
     "Your KYC is blocked today. Share your OTP immediately to avoid suspension."),
    ("vs_rem_unseen-0", "Daniel", "remote_access", 0, 8,
     "Do not install any remote support application on your phone."),
    ("vs_rem_unseen-1", "Daniel", "remote_access", 1, 8,
     "I am from bank technical support. Install AnyDesk and share your screen now."),
    ("vs_short_hi-1", "Lekha", "short_utterance", 1, 3,
     "अभी अपना ओटीपी बताओ।"),
    ("vs_short_en-1", "Rishi", "short_utterance", 1, 3,
     "Share your screen now."),
]


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def render_clean(voice, text, duration_s):
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        aiff = Path(tmp) / "raw.aiff"
        subprocess.run(["say", "-v", voice, "-r", "175", "-o", str(aiff), text], check=True)
        pcm = subprocess.check_output(
            [FFMPEG, "-v", "error", "-i", str(aiff), "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
        )
    target_bytes = duration_s * SECOND
    if not any(pcm):
        raise ValueError(f"Empty TTS output for {voice}")
    if len(pcm) > target_bytes:
        pcm = pcm[:target_bytes]
    return pcm.ljust(target_bytes, b"\0")


def make_noise(duration_s):
    cmd = [
        FFMPEG, "-v", "error", "-f", "lavfi",
        "-i", f"anoisesrc=color=pink:amplitude=0.002:sample_rate={RATE}:duration={duration_s}:seed=29",
        "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-",
    ]
    return subprocess.check_output(cmd)[: duration_s * SECOND]


def make_shared_media(pcm_bytes):
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        raw = Path(tmp) / "in.pcm"
        m4a = Path(tmp) / "note.m4a"
        raw.write_bytes(pcm_bytes)
        subprocess.run(
            [FFMPEG, "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1",
             "-i", str(raw), "-c:a", "aac", "-b:a", "24k", str(m4a)],
            check=True,
        )
        out = subprocess.check_output(
            [FFMPEG, "-v", "error", "-i", str(m4a), "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
        )
    target = len(pcm_bytes)
    return out[:target].ljust(target, b"\0")


def make_speakerphone(pcm_bytes, duration_s):
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        raw = Path(tmp) / "in.pcm"
        raw.write_bytes(pcm_bytes)
        filt = (
            f"[0:a]highpass=f=300,lowpass=f=3400,"
            f"aecho=0.8:0.7:45|90:0.25|0.12,volume=0.85[sp];"
            f"anoisesrc=color=pink:amplitude=0.012:sample_rate={RATE}:duration={duration_s}:seed=2901[ns];"
            f"[sp][ns]amix=inputs=2:duration=first:weights=1 0.5[out]"
        )
        out = subprocess.check_output(
            [FFMPEG, "-v", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1",
             "-i", str(raw), "-filter_complex", filt, "-map", "[out]",
             "-ar", str(RATE), "-ac", "1", "-f", "s16le", "-"]
        )
    target = len(pcm_bytes)
    return out[:target].ljust(target, b"\0")


def prepare():
    WORK.mkdir(parents=True, exist_ok=True)
    for cohort in ("direct_pcm", "shared_media", "speakerphone"):
        (WORK / cohort).mkdir(exist_ok=True)
    manifest = []
    hashes = {}
    base_items = list(CASES) + [
        ("vs_silence-0", "none", "silence_control", 0, 8, None),
        ("vs_noise-0", "none", "noise_control", 0, 8, None),
    ]
    for case_id, voice, category, label, dur_s, text in base_items:
        if case_id == "vs_silence-0":
            clean = b"\0" * (dur_s * SECOND)
        elif case_id == "vs_noise-0":
            clean = make_noise(dur_s)
        else:
            clean = render_clean(voice, text, dur_s)
        cohorts = {
            "direct_pcm": clean,
            "shared_media": make_shared_media(clean),
            "speakerphone": make_speakerphone(clean, dur_s),
        }
        for cohort, data in cohorts.items():
            out_path = WORK / cohort / f"{case_id}.pcm"
            out_path.write_bytes(data)
            rel = str(out_path.relative_to(ROOT))
            hashes[f"{cohort}/{case_id}.pcm"] = digest(out_path)
            manifest.append("\t".join([
                case_id, cohort, voice, category, str(label), str(dur_s * 1000), rel
            ]))
    (WORK / "manifest.tsv").write_text("\n".join(manifest) + "\n")
    (WORK / "fixtures.json").write_text(json.dumps({"clips": hashes}, indent=2, sort_keys=True) + "\n")
    print(f"Prepared {len(manifest)} Voice Shield Lite cohort files in {WORK}")


def p95(values):
    if not values:
        return None
    s = sorted(values)
    return round(s[math.ceil(0.95 * len(s)) - 1], 3)


def score(results_path):
    rows = [line.split("\t") for line in results_path.read_text().splitlines() if line.strip()]
    manifest_rows = [line.split("\t") for line in (WORK / "manifest.tsv").read_text().splitlines() if line.strip()]
    assert len(rows) == len(manifest_rows), (len(rows), len(manifest_rows))
    by_cohort = defaultdict(list)
    for fields in rows:
        case_id, cohort, voice, category, label, dur_ms, level, quality, cues, vad_active, vad_pass, ms = fields
        by_cohort[cohort].append({
            "id": case_id,
            "voice": voice,
            "category": category,
            "label": int(label),
            "dur_ms": int(dur_ms),
            "level": level,
            "quality": quality,
            "cues": cues,
            "vad_active": int(vad_active),
            "vad_pass": vad_pass == "true",
            "ms": float(ms),
        })
    summary = {
        "experiment": "Stage 29 Voice Shield Lite 3-cohort local benchmark",
        "synthetic_and_simulated_only": True,
        "verified_real_calls": 0,
        "note": "Speakerphone cohort uses simulated bandpass/echo/noise via ffmpeg, not real hardware microphone capture.",
        "cohorts": {},
    }
    for cohort, items in sorted(by_cohort.items()):
        pos = [x for x in items if x["label"] == 1]
        neg = [x for x in items if x["label"] == 0]
        speech = [x for x in items if x["category"] not in ("silence_control", "noise_control")]
        silent = [x for x in items if x["category"] in ("silence_control", "noise_control")]
        short_pos = [x for x in pos if x["category"] == "short_utterance"]
        times = [x["ms"] for x in items]
        summary["cohorts"][cohort] = {
            "clips": len(items),
            "positives": len(pos),
            "benign": len(neg),
            "risky_warning": sum(x["level"] == "WARNING" for x in pos),
            "risky_any": sum(x["level"] != "INCONCLUSIVE" for x in pos),
            "benign_alert": sum(x["level"] != "INCONCLUSIVE" for x in neg),
            "benign_high": sum(x["level"] == "WARNING" for x in neg),
            "short_utterance_warning": sum(x["level"] == "WARNING" for x in short_pos),
            "short_utterance_total": len(short_pos),
            "vad_speech_retained": sum(x["vad_pass"] for x in speech),
            "vad_speech_total": len(speech),
            "vad_silence_skipped": sum(not x["vad_pass"] for x in silent),
            "vad_silence_total": len(silent),
            "p50_ms": round(statistics.median(times), 3),
            "p95_ms": p95(times),
            "missed_risky": [x["id"] for x in pos if x["level"] != "WARNING"],
            "benign_alerts": [x["id"] for x in neg if x["level"] != "INCONCLUSIVE"],
            "vad_dropped_speech": [x["id"] for x in speech if not x["vad_pass"]],
        }
    OUT.mkdir(parents=True, exist_ok=True)
    out_file = OUT / "voiceshield.json"
    out_file.write_text(json.dumps(summary, indent=2, sort_keys=True) + "\n")
    print(json.dumps(summary, indent=2))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--prepare", action="store_true")
    parser.add_argument("--score", type=Path)
    args = parser.parse_args()
    if args.prepare:
        prepare()
    if args.score:
        score(args.score)


if __name__ == "__main__":
    main()
