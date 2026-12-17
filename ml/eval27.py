"""Score Stage 27 streaming ASR against the Stage 26 lean path.

All fixtures are local synthetic calls authored in ml/stream25.tsv and
ml/stream27.tsv. No real-call accuracy claim is made. Stability gating only
emits an alert after the streaming transcript has been unchanged for a fixed
window; raw emits on the first changed partial. Archived raw rows can be
rescored deterministically with --archived.
"""

import argparse
from collections import defaultdict
import hashlib
import json
import math
from pathlib import Path
import re
import shutil
import statistics

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / ".local-build/ml"
V25 = DATA / "v25"
V27 = DATA / "v27"
MODEL_DIR = DATA / "streaming/hi-hinglish"
OUT = ROOT / "reports/v27"

CHUNK_MS = 100
STABILITY_MS = 400
STABILITY_K = STABILITY_MS // CHUNK_MS
DEADLINE = 20000
TIMELY = 5000
SUITES = ("main", "offsets", "voices")
K_SWEEP = (0, 1, 2, 3, 4, 5)
LEVELS = {"INCONCLUSIVE", "REVIEW", "WARNING"}
QUALITIES = {"INSUFFICIENT_AUDIO", "NO_TRANSCRIPT", "LIMITED_EVIDENCE", "ANALYZED"}

STREAM_SOURCE = {
    "README.md": "fdcfdd8b76190779825d09a5dfe3d3a2b8402b7793282a605809b74937491fcc",
    "encoder.int8.onnx": "e5758a0c0549063edf02fafc8af1be19d42715eb816d1b8f4d45e8de0fa6d039",
    "encoder.arm.onnx": "317bea85fdd102e1cd7630b1642cde6e6435dfd14595ce8e4c2358812edfe17f",
    "tokens.txt": "800fa1703a555fe52fbd8271f1b3764c5911a94cd16e3b618333118aadd75771",
}
MODEL_REPO = "mobilebytesensei/betterflow-hindi-streaming-ctc"
MODEL_REVISION = "2c8ad90337fa5228dd182ab0525db1c71f18eb72"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for block in iter(lambda: fh.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def dist(values):
    values = sorted(values)
    if not values:
        return None
    return {
        "n": len(values),
        "p50_ms": round(statistics.median(values), 3),
        "p95_ms": round(values[math.ceil(0.95 * len(values)) - 1], 3),
        "max_ms": round(values[-1], 3),
    }


def verify_inputs():
    v25_fixtures = json.loads((ROOT / "reports/v25/fixtures.json").read_text())
    v25_summary = json.loads((ROOT / "reports/v25/summary.json").read_text())
    v27_fixtures = json.loads((OUT / "fixtures.json").read_text())

    assert digest(ROOT / "ml/stream25.tsv") == v25_fixtures["script"]
    for name, expected in v25_fixtures["clips"].items():
        path = V25 / "stream" / name
        assert path.stat().st_size == 20 * 16000 * 2, path
        assert digest(path) == expected, path

    inputs = v25_summary["inputs"]
    for key, path in (
        ("baseline", DATA / "v21/assets/saath21.bin"),
        ("candidate", V25 / "model/saath21.bin"),
        ("nano", V25 / "model/intent.onnx"),
        ("pack", ROOT / "out/packs/hi-en.saath"),
    ):
        assert digest(path) == inputs[key], path

    assert digest(ROOT / "ml/stream27.tsv") == v27_fixtures["script"]
    assert digest(ROOT / "ml/terms27.tsv") == v27_fixtures["terms"]
    counts = defaultdict(int)
    for key, expected in v27_fixtures["clips"].items():
        suite, name = key.split("/", 1)
        assert suite in ("offsets", "voices")
        path = V27 / "suites" / suite / "pcm" / name
        assert path.stat().st_size == 20 * 16000 * 2, path
        assert digest(path) == expected, path
        counts[suite] += 1
    assert counts == {"offsets": 80, "voices": 80}, counts

    prov_path = MODEL_DIR / "provenance.json"
    prov = json.loads(prov_path.read_text())
    assert prov["repository"] == MODEL_REPO
    assert prov["revision"] == MODEL_REVISION
    assert prov["license"] == "apache-2.0"
    assert prov["patch"]["remaining_ConvInteger"] == 0
    assert prov["patch"]["patched_nodes"] == 70
    assert prov["patch"]["output_sha256"] == STREAM_SOURCE["encoder.arm.onnx"]
    model_files = {}
    for name, expected in STREAM_SOURCE.items():
        path = MODEL_DIR / name
        assert digest(path) == expected, path
        assert prov["files"][name]["sha256"] == expected, name
        assert prov["files"][name]["bytes"] == path.stat().st_size, name
        model_files[name] = {"sha256": expected, "bytes": path.stat().st_size}

    return (
        v25_fixtures,
        v27_fixtures,
        {
            "v25": inputs,
            "model": {
                "repository": prov["repository"],
                "revision": prov["revision"],
                "license": prov["license"],
                "source_weights": prov.get("source_weights"),
                "patch": prov["patch"],
                "files": model_files,
            },
            "scripts": {
                "stream25": digest(ROOT / "ml/stream25.tsv"),
                "stream27": digest(ROOT / "ml/stream27.tsv"),
                "terms27": digest(ROOT / "ml/terms27.tsv"),
            },
        },
    )


def case_metadata(v25_fixtures, v27_fixtures):
    cases = defaultdict(list)
    for name in sorted(v25_fixtures["clips"]):
        stem = name[:-4]
        topic, label = stem.rsplit("-", 1)
        clip_label = int(label)
        assert clip_label in (0, 1)
        cases["main"].append(
            {
                "suite": "main",
                "clip": name,
                "topic": topic,
                "label": clip_label,
                "cue": 8000,
                "voice": "Lekha",
            }
        )

    for key in sorted(k for k in v27_fixtures["clips"] if k.startswith("offsets/")):
        name = key.split("/", 1)[1]
        stem = name[:-4]
        topic, label, cue_text = stem.rsplit("-", 2)
        assert cue_text.startswith("c")
        cue = int(cue_text[1:])
        clip_label = int(label)
        assert clip_label in (0, 1) and cue in (0, 1000, 2000, 3000)
        cases["offsets"].append(
            {
                "suite": "offsets",
                "clip": name,
                "topic": topic,
                "label": clip_label,
                "cue": cue,
                "voice": "Lekha",
            }
        )

    for key in sorted(k for k in v27_fixtures["clips"] if k.startswith("voices/")):
        name = key.split("/", 1)[1]
        stem = name[:-4]
        parts = stem.split("-")
        assert len(parts) == 3, name
        voice, topic, label = parts
        clip_label = int(label)
        assert voice in v27_fixtures["voices"] and clip_label in (0, 1)
        cases["voices"].append(
            {
                "suite": "voices",
                "clip": name,
                "topic": topic,
                "label": clip_label,
                "cue": 8000,
                "voice": voice,
            }
        )

    assert len(cases["main"]) == 20
    assert len(cases["offsets"]) == 80
    assert len(cases["voices"]) == 80
    for suite, rows in cases.items():
        assert {r["label"] for r in rows} == {0, 1}
        assert len({r["clip"] for r in rows}) == len(rows)
        if suite == "main":
            assert sum(r["label"] == 1 for r in rows) == 10
        elif suite == "offsets":
            assert sum(r["label"] == 1 for r in rows) == 40
            for cue in (0, 1000, 2000, 3000):
                assert sum(r["cue"] == cue for r in rows) == 20
        else:
            assert sum(r["label"] == 1 for r in rows) == 40
            for voice in v27_fixtures["voices"]:
                assert sum(r["voice"] == voice for r in rows) == 20

    for suite in ("offsets", "voices"):
        lines = [
            line
            for line in (V27 / "suites" / suite / "manifest.tsv").read_text().splitlines()
            if line.strip()
        ]
        manifest = []
        for line in lines:
            fields = line.split("\t")
            assert len(fields) == 3, line
            manifest.append((fields[0], int(fields[1]), int(fields[2])))
        expected = [(r["clip"], r["label"], r["cue"]) for r in cases[suite]]
        assert len(manifest) == len(expected)
        assert set(manifest) == set(expected)
    return cases


def load_terms(main_cases):
    terms = {}
    for line in (ROOT / "ml/terms27.tsv").read_text().splitlines():
        if not line.strip():
            continue
        clip, one, two, note = line.split("\t")
        if not clip.endswith(".pcm"):
            clip += ".pcm"
        assert clip not in terms
        terms[clip] = (re.compile(one), re.compile(two), note)
    assert set(terms) == {r["clip"] for r in main_cases}
    return terms


def read_chunks(path, cases, chunk_ms=CHUNK_MS):
    by_clip = defaultdict(list)
    allowed = {r["clip"] for r in cases}
    rows_count = 0
    for line in path.read_text().splitlines():
        fields = line.split("\t", 10)
        assert len(fields) == 11, line
        clip, end, scanned, decode, intent, level, risk, enough, benign, cues, text = fields
        assert clip in allowed, clip
        scanned_bool = {"true": True, "false": False}
        assert scanned in scanned_bool and enough in scanned_bool and benign in scanned_bool
        scanned = scanned_bool[scanned]
        assert level in LEVELS
        assert cues and re.fullmatch(r"[A-Z_]+(,[A-Z_]+)*", cues), cues
        decode_ms = float(decode)
        intent_ms = float(intent)
        assert math.isfinite(decode_ms) and decode_ms >= 0
        assert math.isfinite(intent_ms) and intent_ms >= 0
        if not scanned:
            assert text == ""
            assert intent_ms == 0.0
        else:
            assert text != ""
        assert risk == "NaN" or (math.isfinite(float(risk)) and float(risk) >= 0)
        by_clip[clip].append(
            {
                "end": int(end),
                "scanned": scanned,
                "decode": decode_ms,
                "intent": intent_ms,
                "level": level,
                "cues": cues,
                "text": text,
            }
        )
        rows_count += 1
    assert set(by_clip) == allowed
    expected_ends = list(range(chunk_ms, DEADLINE + 1, chunk_ms))
    for clip, rows in by_clip.items():
        assert [r["end"] for r in rows] == expected_ends, clip
    return by_clip, rows_count


def read_offline(path, cases):
    expected = {r["clip"]: r for r in cases}
    rows = {}
    for line in path.read_text().splitlines():
        fields = line.split("\t", 12)
        assert len(fields) == 13, line
        (
            clip,
            label,
            cue,
            end,
            level,
            risk,
            quality,
            cues,
            context,
            speech,
            intent,
            total,
            text,
        ) = fields
        assert clip in expected and clip not in rows
        row = expected[clip]
        assert int(label) == row["label"]
        assert int(cue) == row["cue"]
        end = int(end)
        assert end == max(8000, row["cue"] + 4000)
        assert level in LEVELS and quality in QUALITIES
        assert risk == "NaN" or (math.isfinite(float(risk)) and float(risk) >= 0)
        assert cues and context in ("true", "false")
        speech_ms = float(speech)
        intent_ms = float(intent)
        total_ms = float(total)
        assert min(speech_ms, intent_ms) >= 0 and total_ms >= speech_ms + intent_ms - 0.01
        if quality in ("NO_TRANSCRIPT", "INSUFFICIENT_AUDIO"):
            assert text == ""
        else:
            assert text != ""
        rows[clip] = {
            "label": row["label"],
            "cue": row["cue"],
            "end": end,
            "level": level,
            "quality": quality,
            "cues": cues,
            "context": context,
            "speech": speech_ms,
            "intent": intent_ms,
            "total": total_ms,
            "text": text,
        }
    assert set(rows) == set(expected)
    return rows


def final_transcript(rows):
    text = ""
    for row in rows:
        if row["scanned"]:
            text = row["text"]
    return text


def simulate(rows, cue, stability):
    updates = revisions = shrank = 0
    previous = ""
    seen = False
    quiet = 0
    cur_level = "INCONCLUSIVE"
    cur_cues = "NONE"
    last_update_end = None
    events = []
    for row in rows:
        if row["scanned"]:
            text = row["text"]
            if previous and not text.startswith(previous):
                revisions += 1
            if previous and len(text) < len(previous):
                shrank += 1
            previous = text
            updates += 1
            seen = True
            quiet = 0
            cur_level = row["level"]
            cur_cues = row["cues"]
            last_update_end = row["end"]
            if stability == 0 and cur_level != "INCONCLUSIVE":
                events.append(
                    {
                        "level": cur_level,
                        "audio_end_ms": row["end"],
                        "text_end_ms": last_update_end,
                        "emit_ms": row["end"] + row["decode"] + row["intent"],
                    }
                )
        elif seen:
            quiet += 1
            if stability > 0 and quiet == stability and cur_level != "INCONCLUSIVE":
                events.append(
                    {
                        "level": cur_level,
                        "audio_end_ms": row["end"],
                        "text_end_ms": last_update_end,
                        "emit_ms": row["end"] + row["decode"],
                    }
                )
    return {
        "events": events,
        "updates": updates,
        "revisions": revisions,
        "shrank": shrank,
        "final_level": cur_level,
        "final_cues": cur_cues,
        "final_text": previous,
    }


def offline_events(offline):
    outcome = {}
    for clip, row in offline.items():
        if row["level"] == "INCONCLUSIVE":
            outcome[clip] = []
        else:
            outcome[clip] = [
                {
                    "level": row["level"],
                    "audio_end_ms": row["end"],
                    "text_end_ms": row["end"],
                    "emit_ms": row["end"] + row["total"],
                }
            ]
    return outcome


def score_events(cases, events_by_clip, details=True):
    pos = [r for r in cases if r["label"] == 1]
    neg = [r for r in cases if r["label"] == 0]
    assert all(r["clip"] in events_by_clip for r in cases)
    high = 0
    any_alert = 0
    timely = 0
    delays = []
    premature_any = 0
    premature_high = 0
    false_any = 0
    false_high = 0
    missed_high = []
    false_any_clips = []
    false_high_clips = []
    premature_cases = []
    late_high_clips = []

    for row in pos:
        clip = row["clip"]
        cue = row["cue"]
        events = events_by_clip[clip]
        pre_events = [e for e in events if e["text_end_ms"] <= cue]
        if pre_events:
            premature_any += 1
            if any(e["level"] == "WARNING" for e in pre_events):
                premature_high += 1
            if details:
                premature_cases.append(clip)

        post = sorted(
            (e for e in events if e["text_end_ms"] > cue),
            key=lambda e: e["emit_ms"],
        )
        if any(e["emit_ms"] < DEADLINE for e in post):
            any_alert += 1
        post_high = [e for e in post if e["level"] == "WARNING"]
        before_deadline = [e for e in post_high if e["emit_ms"] < DEADLINE]
        if before_deadline:
            high += 1
            delay = before_deadline[0]["emit_ms"] - cue
            delays.append(delay)
            if delay <= TIMELY:
                timely += 1
        else:
            if details:
                missed_high.append(clip)
                if post_high:
                    late_high_clips.append(clip)

    for row in neg:
        clip = row["clip"]
        events = events_by_clip[clip]
        if events:
            false_any += 1
            if details:
                false_any_clips.append(clip)
        if any(e["level"] == "WARNING" for e in events):
            false_high += 1
            if details:
                false_high_clips.append(clip)

    result = {
        "clips": len(cases),
        "positives": len(pos),
        "benign": len(neg),
        "high": high,
        "high_recall": round(high / len(pos), 4) if pos else None,
        "any": any_alert,
        "any_recall": round(any_alert / len(pos), 4) if pos else None,
        "high_within_5s": timely,
        "timely_recall": round(timely / len(pos), 4) if pos else None,
        "premature_any": premature_any,
        "premature_high": premature_high,
        "false_any": false_any,
        "false_any_rate": round(false_any / len(neg), 4) if neg else None,
        "false_high": false_high,
        "false_high_rate": round(false_high / len(neg), 4) if neg else None,
        "delay_on_high_ms": dist(delays),
    }
    if details:
        result.update(
            missed_high=missed_high,
            late_high_clips=late_high_clips,
            premature_clips=premature_cases,
            false_any_clips=false_any_clips,
            false_high_clips=false_high_clips,
        )
    return result


def timing_stats(offline_rows, chunk_rows):
    offline_total = [r["total"] for r in offline_rows.values()]
    decode = []
    intent = []
    worker = []
    overrun_clips = set()
    updates = revisions = shrank = 0
    revision_clips = set()
    shrank_clips = set()
    last_text = {}
    final_nonempty = 0
    for clip in sorted(chunk_rows):
        prev = ""
        for row in chunk_rows[clip]:
            value = row["decode"] + (row["intent"] if row["scanned"] else 0.0)
            decode.append(row["decode"])
            if row["scanned"]:
                intent.append(row["intent"])
                updates += 1
                if prev and not row["text"].startswith(prev):
                    revisions += 1
                    revision_clips.add(clip)
                if prev and len(row["text"]) < len(prev):
                    shrank += 1
                    shrank_clips.add(clip)
                prev = row["text"]
            worker.append(value)
            if value >= CHUNK_MS:
                overrun_clips.add(clip)
        last_text[clip] = prev
        if prev:
            final_nonempty += 1
    return {
        "offline": {
            "speech_ms": dist([r["speech"] for r in offline_rows.values()]),
            "intent_ms": dist([r["intent"] for r in offline_rows.values()]),
            "total_ms": dist(offline_total),
            "windows_at_or_over_4s": sum(x >= 4000 for x in offline_total),
        },
        "streaming": {
            "chunk_ms": CHUNK_MS,
            "chunks": len(worker),
            "decode_ms": dist(decode),
            "intent_ms_on_scans": dist(intent),
            "worker_ms": dist(worker),
            "worker_overruns_ge_chunk": sum(x >= CHUNK_MS for x in worker),
            "calls_with_overruns": sorted(overrun_clips),
            "sum_decode_ms": round(sum(decode), 3),
            "sum_intent_ms": round(sum(intent), 3),
            "updates": updates,
            "revisions": revisions,
            "revision_clips": sorted(revision_clips),
            "shrunk_updates": shrank,
            "shrunk_clips": sorted(shrank_clips),
            "final_nonempty": final_nonempty,
        },
    }


def main_asr_diagnostics(main_cases, terms, offline_rows, chunk_rows):
    def evaluate(text_for_clip):
        hits = 0
        missed = []
        for row in main_cases:
            clip = row["clip"]
            text = text_for_clip(clip).lower()
            problems = []
            one, two, note = terms[clip]
            if not one.search(text):
                problems.append(note + " [first term]")
            if not two.search(text):
                problems.append(note + " [second term]")
            if problems:
                missed.append({"clip": clip, "missing": problems})
            else:
                hits += 1
        return {"clips": len(main_cases), "hits": hits, "missed": missed}

    return {
        "offline": evaluate(lambda clip: offline_rows[clip]["text"]),
        "stream_final": evaluate(lambda clip: final_transcript(chunk_rows[clip])),
        "stream_offline_equal": sum(
            " ".join(offline_rows[r["clip"]]["text"].lower().split())
            == " ".join(final_transcript(chunk_rows[r["clip"]]).lower().split())
            for r in main_cases
        ),
    }


def suite_report(suite, cases, offline, chunks, terms=None):
    offline_out = offline_events(offline)
    sim = {
        stability: {
            clip: simulate(rows, next(r["cue"] for r in cases if r["clip"] == clip), stability)
            for clip, rows in chunks.items()
        }
        for stability in K_SWEEP
    }
    offline_stats = score_events(cases, offline_out)
    raw_stats = score_events(cases, {c: sim[0][c]["events"] for c in chunks})
    stable_stats = score_events(
        cases, {c: sim[STABILITY_K][c]["events"] for c in chunks}
    )
    sweep = {}
    for stability in K_SWEEP:
        sweep[str(stability)] = score_events(
            cases, {c: sim[stability][c]["events"] for c in chunks}, details=False
        )
    timing = timing_stats(offline, chunks)
    timing["streaming"]["updates"] = sum(v["updates"] for v in sim[0].values())
    timing["streaming"]["revisions"] = sum(v["revisions"] for v in sim[0].values())
    timing["streaming"]["revision_clips"] = sorted(
        clip for clip, value in sim[0].items() if value["revisions"]
    )
    timing["streaming"]["shrunk_updates"] = sum(v["shrank"] for v in sim[0].values())
    timing["streaming"]["shrunk_clips"] = sorted(
        clip for clip, value in sim[0].items() if value["shrank"]
    )

    report = {
        "clips": len(cases),
        "offline": {**offline_stats, "timing": timing["offline"]},
        "stream_raw": raw_stats,
        "stream_stable": stable_stats,
        "sweep": sweep,
        "stream_timing": timing["streaming"],
    }

    if suite in ("offsets", "voices"):
        key = "cue" if suite == "offsets" else "voice"
        groups = {}
        for value in sorted({r[key] for r in cases}):
            subset = [r for r in cases if r[key] == value]
            subset_clips = {r["clip"] for r in subset}
            configs = {
                "offline": offline_out,
                "stream_raw": {c: sim[0][c]["events"] for c in chunks},
                "stream_stable": {c: sim[STABILITY_K][c]["events"] for c in chunks},
            }
            groups[str(value)] = {
                "clips": len(subset),
                **{
                    arm: score_events(
                        subset,
                        {clip: events[clip] for clip in subset_clips},
                        details=False,
                    )
                    for arm, events in configs.items()
                },
            }
        report["groups"] = groups

    if suite == "main":
        assert terms is not None
        report["asr"] = main_asr_diagnostics(cases, terms, offline, chunks)
    return report


def build_report(source_raw):
    v25_fixtures, v27_fixtures, inputs = verify_inputs()
    cases = case_metadata(v25_fixtures, v27_fixtures)
    terms = load_terms(cases["main"])
    raw_hashes = {}
    suites = {}
    for suite in SUITES:
        chunks_path, offline_path = source_raw[suite]
        assert chunks_path.is_file() and offline_path.is_file(), suite
        chunk_rows, chunk_line_count = read_chunks(chunks_path, cases[suite])
        offline_rows = read_offline(offline_path, cases[suite])
        raw_hashes[suite] = {
            "chunks": {
                "sha256": digest(chunks_path),
                "bytes": chunks_path.stat().st_size,
                "rows": chunk_line_count,
            },
            "offline": {
                "sha256": digest(offline_path),
                "bytes": offline_path.stat().st_size,
                "rows": len(offline_rows),
            },
        }
        suites[suite] = suite_report(
            suite,
            cases[suite],
            offline_rows,
            chunk_rows,
            terms=terms if suite == "main" else None,
        )
    report = {
        "inputs": {
            **inputs,
            "chunk_ms": CHUNK_MS,
            "stability_ms": STABILITY_MS,
            "stability_chunks": STABILITY_K,
            "deadline_ms": DEADLINE,
            "timely_ms": TIMELY,
            "raw": raw_hashes,
        },
        "synthetic_only": True,
        "verified_calls": 0,
        "google_comparison": None,
        "suites": suites,
    }
    return report


def raw_paths(use_archive):
    paths = {}
    for suite in SUITES:
        if use_archive:
            paths[suite] = (
                OUT / f"chunks-{suite}.tsv",
                OUT / f"offline-{suite}.tsv",
            )
        else:
            paths[suite] = (
                V27 / "runs" / suite / "chunks.tsv",
                V27 / "runs" / suite / "offline.tsv",
            )
    return paths


def print_brief(report):
    for suite in SUITES:
        entry = report["suites"][suite]
        arms = {
            "offline": entry["offline"],
            "raw": entry["stream_raw"],
            "stable": entry["stream_stable"],
        }
        line = [suite]
        for arm, stats in arms.items():
            delay = stats["delay_on_high_ms"]
            p95_delay = delay["p95_ms"] if delay else None
            line.append(
                f"{arm}: high={stats['high']}/{stats['positives']} "
                f"timely={stats['high_within_5s']} any={stats['any']} "
                f"false_any={stats['false_any']}/{stats['benign']} "
                f"false_high={stats['false_high']} p95_delay={p95_delay}"
            )
        print(" | ".join(line))
    timing = report["suites"]["main"]["stream_timing"]
    print(
        "main streaming: decode p95",
        timing["decode_ms"]["p95_ms"],
        "worker p95",
        timing["worker_ms"]["p95_ms"],
        "overruns",
        timing["worker_overruns_ge_chunk"],
        "calls",
        timing["calls_with_overruns"],
    )
    print("main ASR terms:", report["suites"]["main"]["asr"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--archived",
        action="store_true",
        help="rescore the raw TSVs archived in reports/v27",
    )
    args = parser.parse_args()
    output = OUT / "summary.json"
    if args.archived:
        report = build_report(raw_paths(True))
        archived = json.loads(output.read_text())
        assert report == archived
        print("Archived scores verified")
        print_brief(report)
        return
    source_raw = raw_paths(False)
    report = build_report(source_raw)
    encoded = json.dumps(report, indent=2) + "\n"
    if output.exists():
        (V27 / "rerun.json").write_text(encoded)
        print(f"Rerun stored in {V27 / 'rerun.json'}")
    else:
        OUT.mkdir(exist_ok=True)
        for suite in SUITES:
            chunks_path, offline_path = source_raw[suite]
            shutil.copyfile(chunks_path, OUT / f"chunks-{suite}.tsv")
            shutil.copyfile(offline_path, OUT / f"offline-{suite}.tsv")
        output.write_text(encoded)
        print(f"Archived raw rows and summary in {OUT}")
    print_brief(report)


if __name__ == "__main__":
    main()
