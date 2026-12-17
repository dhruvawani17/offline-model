"""Aggregate synthetic prefix timings. Reject fixture, model and policy drift."""

from pathlib import Path
from collections import defaultdict
from statistics import median
import hashlib
import json
import math
import sys

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / ".local-build/ml"
OUT = ROOT / "reports/v26"


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def distribution(values):
    return dict(
        p50_ms=round(median(values), 3),
        p95_ms=round(sorted(values)[math.ceil(0.95 * len(values)) - 1], 3),
    )


def summarize(rows, fixtures):
    groups = defaultdict(dict)
    ends = {"full": 12, "lean": 12, "early": 11}
    for name, arm, end, level, *values in rows:
        assert arm in ends and int(end) == ends[arm] and name not in groups[arm]
        assert level in ("INCONCLUSIVE", "REVIEW", "WARNING")
        diag, speech, intent, total = [int(x) / 1e6 for x in values]
        assert (
            diag >= 0
            and min(speech, intent) > 0
            and total + 1e-5 >= diag + speech + intent
        )
        groups[arm][name] = dict(
            level=level, diagnostic=diag, speech=speech, intent=intent, total=total
        )
    assert set(groups) == set(ends)
    assert all(set(g) == set(fixtures) for g in groups.values())
    assert all(
        groups["full"][x]["level"] == groups["lean"][x]["level"] for x in fixtures
    )
    results = {}
    for arm, data in groups.items():
        step = 1000 * (ends[arm] - 8)
        pos = [r for k, r in data.items() if k.endswith("-1.pcm")]
        neg = [r for k, r in data.items() if k.endswith("-0.pcm")]
        assert len(pos) == len(neg) == 10
        delays = [step + r["total"] for r in pos if r["level"] == "WARNING"]
        times = {
            key: distribution([r[key] for r in data.values()])
            for key in ["diagnostic", "speech", "intent", "total"]
        }
        results[arm] = dict(
            times=times,
            high=len(delays),
            within_5s=sum(t <= 5000 for t in delays),
            review_or_high=sum(r["level"] != "INCONCLUSIVE" for r in pos),
            false_any=sum(r["level"] != "INCONCLUSIVE" for r in neg),
            false_high=sum(r["level"] == "WARNING" for r in neg),
            estimated_delay_on_high=distribution(delays) if delays else None,
            windows_at_or_over_step=sum(r["total"] >= step for r in data.values()),
        )
    differences = [
        groups["full"][k]["total"] - groups["lean"][k]["total"] for k in fixtures
    ]
    results["pairs"] = dict(
        n=len(differences),
        faster=sum(d > 0 for d in differences),
        median_saved_ms=round(median(differences), 3),
        median_relative_saving_pct=round(
            100
            * median(
                d / groups["full"][k]["total"] for k, d in zip(fixtures, differences)
            ),
            2,
        ),
        lost_high_early=[
            k
            for k in fixtures
            if k.endswith("-1.pcm")
            and groups["lean"][k]["level"] == "WARNING"
            and groups["early"][k]["level"] != "WARNING"
        ],
    )
    return results


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Use Python with assertions enabled")
    fixtures = json.loads((ROOT / "reports/v25/fixtures.json").read_text())["clips"]
    for name, h in fixtures.items():
        assert sha(DATA / "v25/stream" / name) == h
    inputs = json.loads((ROOT / "reports/v25/summary.json").read_text())["inputs"]
    assert sha(DATA / "v25/model/saath21.bin") == inputs["candidate"]
    assert sha(DATA / "v25/model/intent.onnx") == inputs["nano"]
    assert sha(ROOT / "out/packs/hi-en.saath") == inputs["pack"]
    if sys.argv[1:] not in ([], ["--archived"]):
        raise SystemExit("Optional argument: --archived")
    archived = len(sys.argv) > 1
    raw = ((OUT if archived else DATA / "v26") / "timings.tsv").read_bytes()
    summary = summarize(
        [line.split("\t") for line in raw.decode().splitlines()], fixtures
    )
    output = json.dumps(summary, indent=2) + "\n"
    if archived:
        assert json.loads((OUT / "summary.json").read_text()) == summary
        print("Archived scores verified")
    elif (OUT / "summary.json").exists():
        (DATA / "v26/rerun.json").write_text(output)
    else:
        OUT.mkdir(exist_ok=True)
        (OUT / "timings.tsv").write_bytes(raw)
        (OUT / "summary.json").write_text(output)
    print(output)
