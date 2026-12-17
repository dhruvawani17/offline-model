"""Score fixed synthetic SDK streams and retained regressions, without real-call claims."""

from collections import defaultdict
from pathlib import Path
import argparse
import hashlib
import json
from eval24 import groups
from report import ROOT, DATA, metrics, tsv
from paired import p95

OUT = ROOT / "reports/v25"
WORK = DATA / "v25"
CUE, DEADLINE = 8000, 20000


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def regression():
    cases = dict(groups())
    vectors = tsv("v24/replay")
    candidate = tsv("v25/regression")
    base = tsv("v24/v21")
    i = 0
    report = {}
    for name, rows in cases.items():
        scores = {"baseline": [], "candidate": []}
        lost, recovered, high_lost = 0, 0, 0
        for y, text, expected in rows:
            assert vectors[i][1] == text and str(i) == base[i][0] == candidate[i][0]
            before, after = base[i][7], candidate[i][7]
            assert expected is None or before == expected
            scores["baseline"].append((y, before))
            scores["candidate"].append((y, after))
            lost += int(y and before != "INCONCLUSIVE" and after == "INCONCLUSIVE")
            recovered += int(y and before == "INCONCLUSIVE" and after != "INCONCLUSIVE")
            high_lost += int(y and before == "WARNING" and after != "WARNING")
            i += 1
        report[name] = {k: metrics(v) for k, v in scores.items()}
        report[name].update(lost=lost, recovered=recovered, high_lost=high_lost)
    assert i == len(vectors) == len(base) == len(candidate)
    report["stage24_lectures_reused"] = report.pop("new_lecture_audio")
    return report


def streams(rows):
    spec = json.loads((OUT / "fixtures.json").read_text())
    assert digest(ROOT / "ml/stream25.tsv") == spec["script"]
    for clip, value in spec["clips"].items():
        assert digest(WORK / "stream" / clip) == value
    trials = defaultdict(lambda: defaultdict(list))
    for model, clip, end, ms, level, context, quality in rows:
        assert level in {"REVIEW", "WARNING", "INCONCLUSIVE"} and int(ms) >= 0
        trials[model][clip].append((int(end), int(ms), level, context, quality))
    assert set(trials) == {"v21", "v25"}
    result = {}
    for model, calls in trials.items():
        assert set(calls) == set(spec["clips"])
        details = {}
        pre_deadline = []
        runtimes, delays, warnings, alerts = [], [], [], []
        for name, windows in sorted(calls.items()):
            assert [w[0] for w in windows] == [8000, 12000, 16000, 20000]
            y = int(Path(name).stem.split("-")[-1])
            first = {}
            for end, ms, level, context, quality in windows:
                runtimes.append(ms)
                if level != "INCONCLUSIVE":
                    # The first window ends before the branching speech. It cannot earn credit.
                    first.setdefault(level, [end, end + ms])

            def hit(level):
                if level not in first:
                    return False
                end, when = first[level]
                return not y or (end > CUE and when < DEADLINE)

            high = hit("WARNING")
            any_alert = high or hit("REVIEW")
            if high and y:
                delays.append(first["WARNING"][1] - CUE)
            decision = any(
                level == "WARNING" and (not y or CUE < end < DEADLINE)
                for end, _, level, _, _ in windows
            )
            pre_deadline.append((y, "WARNING" if decision else "INCONCLUSIVE"))
            warnings.append((y, "WARNING" if high else "INCONCLUSIVE"))
            alerts.append((y, "REVIEW" if any_alert else "INCONCLUSIVE"))
            details[name] = dict(
                high=high,
                any=any_alert,
                premature=windows[0][2] != "INCONCLUSIVE",
                first=first,
                history_windows=sum(w[3] == "true" for w in windows),
            )
        result[model] = dict(
            high=metrics(warnings)["warning"],
            high_without_worker_time=metrics(pre_deadline)["warning"],
            any=metrics(alerts)["any"],
            high_within_five_seconds=sum(x <= 5000 for x in delays),
            p95_window_ms=p95(runtimes),
            max_window_ms=max(runtimes),
            p95_timely_high_delay_ms=p95(delays),
            windows=len(runtimes),
            windows_over_step=sum(x >= 4000 for x in runtimes),
            synthetic_only=details,
        )
    changes = {}
    for name in spec["clips"]:
        a, b = [result[m]["synthetic_only"][name] for m in ("v21", "v25")]
        if a["high"] != b["high"] or a["any"] != b["any"]:
            changes[name] = [[row["high"], row["any"]] for row in (a, b)]
    result["changes_high_any"] = changes
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--archived", action="store_true", help="Rescore the recorded synthetic timings"
    )
    args = parser.parse_args()
    filename = OUT / "windows.tsv" if args.archived else WORK / "windows.tsv"
    records = [line.split("\t") for line in filename.read_text().splitlines()]
    hashes = {
        key: digest(DATA / path)
        for key, path in [
            ("baseline", "v21/assets/saath21.bin"),
            ("candidate", "v25/model/saath21.bin"),
            ("nano", "v25/model/intent.onnx"),
        ]
    }
    assert (
        hashes["baseline"]
        == json.loads((ROOT / "reports/v24/summary.json").read_text())["v21"]["sha256"]
    )
    assert hashes["candidate"] == json.loads((OUT / "model.json").read_text())["sha256"]
    hashes["pack"] = digest(ROOT / "out/packs/hi-en.saath")
    report = dict(
        inputs=hashes,
        regression=regression(),
        synthetic_streams=streams(records),
        verified_calls=0,
        google_comparison=None,
    )
    archived = OUT / "summary.json"
    if args.archived:
        assert report == json.loads(archived.read_text())
        print("Archived scores verified")
    elif archived.exists():
        (WORK / "rerun.json").write_text(json.dumps(report, indent=2) + "\n")
        print("Rerun stored in .local-build/ml/v25/rerun.json")
    else:
        (OUT / "windows.tsv").write_bytes(filename.read_bytes())
        archived.write_text(json.dumps(report, indent=2) + "\n")
