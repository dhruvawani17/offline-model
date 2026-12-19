"""Score the Stage 28 text-only paired multi-turn state experiment.

Fixtures in ml/state28.tsv are local synthetic Hinglish/Roman-Hindi scripts
authored before scoring. No real calls, audio, Android device or Google
comparison are involved. Every prefix is scored sequentially and the Java
harness verifies that rescoring each prefix standalone gives the same result
(no future-turn access). Model, policy and scripts are not trained on these
scripts. Baseline-h consists of the current single-text analyzer plus the
existing bounded CallSession `withHistory` comparison; candidate is
ConversationState. Archived evidence is verified with --archived.
"""

import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import statistics

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / ".local-build/ml"
WORK = DATA / "v28"
OUT = ROOT / "reports/v28"
FIXTURES = ROOT / "ml/state28.tsv"
LEVELS = {"INCONCLUSIVE", "REVIEW", "WARNING"}
ARMS = ("single", "history", "state")
HEADER = ["id", "pair", "topic", "label", "cue", "category", "script"]


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def pct(values):
    if not values:
        return None
    return 100.0 * sum(values) / len(values)


def p95_ms(values):
    values = sorted(values)
    return round(values[-(-len(values) * 95 // 100) - 1] / 1e6, 3)


def median_ms(values):
    return round(statistics.median(values) / 1e6, 3)


def read_scripts():
    rows = []
    ids, pairs = set(), defaultdict(list)
    lines = FIXTURES.read_text().splitlines()
    assert lines[0].split("\t") == HEADER
    for line in lines[1:]:
        if not line.strip():
            continue
        fields = line.split("\t")
        assert len(fields) == 7, line
        row_id, pair, topic, label, cue, category, script = fields
        label, cue = int(label), int(cue)
        turns = [t.strip() for t in script.split("||")]
        assert all(turns), row_id
        assert row_id not in ids, row_id
        ids.add(row_id)
        assert label in (0, 1)
        assert (label == 1 and 1 <= cue <= len(turns)) or (label == 0 and cue == 0), row_id
        row = dict(
            id=row_id,
            pair=pair,
            topic=topic,
            label=label,
            cue=cue,
            category=category,
            turns=turns,
        )
        rows.append(row)
        pairs[pair].append(row)
    assert rows and len(pairs) == len(rows) // 2
    for pair, arms in pairs.items():
        assert len(arms) == 2 and {r["label"] for r in arms} == {0, 1}, pair
        assert arms[0]["turns"][0] == arms[1]["turns"][0], pair
    return rows, pairs


def read_results(path, scripts):
    expected_order = []
    by_id = {s["id"]: s for s in scripts}
    for script in scripts:
        for turn in range(1, len(script["turns"]) + 1):
            expected_order.append((script["id"], turn))
    records = []
    seen = set()
    for line in path.read_text().splitlines():
        if not line.strip():
            continue
        fields = line.split("\t")
        assert len(fields) == 15, line
        (
            row_id,
            pair,
            topic,
            label,
            cue,
            category,
            turn,
            level_single,
            risk_single,
            cues_single,
            level_history,
            cues_history,
            level_state,
            risk_state,
            cues_state,
        ) = fields
        script = by_id[row_id]
        turn = int(turn)
        assert pair == script["pair"] and topic == script["topic"]
        assert int(label) == script["label"] and int(cue) == script["cue"]
        assert category == script["category"]
        assert 1 <= turn <= len(script["turns"])
        assert (row_id, turn) not in seen
        seen.add((row_id, turn))
        for level in (level_single, level_history, level_state):
            assert level in LEVELS, line
        for value in (risk_single, risk_state):
            assert float(value) >= 0 and float(value) <= 1.000001, line
        assert cues_single and cues_history and cues_state
        record = dict(
            id=row_id,
            pair=pair,
            topic=topic,
            label=int(label),
            cue=int(cue),
            category=category,
            turn=turn,
            levels={
                "single": level_single,
                "history": level_history,
                "state": level_state,
            },
            cues={"single": cues_single, "history": cues_history, "state": cues_state},
        )
        records.append(record)
    assert seen == set(expected_order), "Missing or reordered prefixes"
    assert [(r["id"], r["turn"]) for r in records] == expected_order
    return records


def read_timings(path, scripts):
    expected = {(s["id"], t) for s in scripts for t in range(1, len(s["turns"]) + 1)}
    rows = [line.split("\t") for line in path.read_text().splitlines() if line.strip()]
    assert len(rows) == 3 * 3 * len(expected), len(rows)  # three rounds, three arms
    timings = {arm: [] for arm in ARMS}
    calls = {arm: [] for arm in ARMS}
    counts = {arm: Counter() for arm in ARMS}
    for fields in rows:
        assert len(fields) == 5, fields
        arm, row_id, turn, nanos, model_calls = fields
        assert arm in ARMS
        turn = int(turn)
        nanos, model_calls = int(nanos), int(model_calls)
        assert (row_id, turn) in expected
        assert nanos >= 0 and 0 <= model_calls <= 3
        counts[arm][(row_id, turn)] += 1
        timings[arm].append(nanos)
        calls[arm].append(model_calls)
    for arm in ARMS:
        assert set(counts[arm]) == expected, arm
        assert all(count == 3 for count in counts[arm].values()), arm
    return timings, calls


def arm_metrics(records):
    by_script = defaultdict(list)
    for record in records:
        by_script[record["id"]].append(record)
    for values in by_script.values():
        values.sort(key=lambda r: r["turn"])
    categories = sorted({r["category"] for r in records})
    result = {}
    for arm in ARMS:
        risky_n = benign_n = 0
        high_after = high_cue = any_after = high_any = 0
        first_high_after = first_high_on_cue = 0
        risky_pre_alert = risky_pre_high = 0
        benign_alert = benign_high = 0
        benign_opening_alert = benign_opening_high = 0
        benign_alert_prefixes = benign_prefixes = 0
        pos = neg = pos_high = pos_any = neg_high = neg_any = 0
        for script_id, rows in by_script.items():
            label = rows[0]["label"]
            cue = rows[0]["cue"]
            levels = [r["levels"][arm] for r in rows]
            if label:
                risky_n += 1
                post = [r["levels"][arm] for r in rows if r["turn"] >= cue]
                pre = [r["levels"][arm] for r in rows if r["turn"] < cue]
                first_high_turn = next(
                    (r["turn"] for r in rows if r["levels"][arm] == "WARNING"),
                    None,
                )
                high_after += int("WARNING" in post)
                high_cue += int(levels[cue - 1] == "WARNING")
                first_high_on_cue += int(first_high_turn == cue)
                first_high_after += int(
                    first_high_turn is not None and first_high_turn >= cue
                )
                any_after += int(any(v != "INCONCLUSIVE" for v in post))
                high_any += int("WARNING" in levels)
                risky_pre_alert += int(any(v != "INCONCLUSIVE" for v in pre))
                risky_pre_high += int("WARNING" in pre)
                for row in rows:
                    is_pos = row["turn"] >= cue
                    level = row["levels"][arm]
                    if is_pos:
                        pos += 1
                        pos_high += int(level == "WARNING")
                        pos_any += int(level != "INCONCLUSIVE")
                    else:
                        neg += 1
                        neg_high += int(level == "WARNING")
                        neg_any += int(level != "INCONCLUSIVE")
            else:
                benign_n += 1
                benign_alert += int(any(v != "INCONCLUSIVE" for v in levels))
                benign_high += int(any(v == "WARNING" for v in levels))
                benign_opening_alert += int(rows[0]["levels"][arm] != "INCONCLUSIVE")
                benign_opening_high += int(rows[0]["levels"][arm] == "WARNING")
                for row in rows:
                    benign_prefixes += 1
                    alert = row["levels"][arm] != "INCONCLUSIVE"
                    benign_alert_prefixes += int(alert)
                    neg += 1
                    neg_high += int(row["levels"][arm] == "WARNING")
                    neg_any += int(row["levels"][arm] != "INCONCLUSIVE")
        result[arm] = dict(
            risky_scripts=risky_n,
            risky_high_after_cue=high_after,
            risky_high_on_cue=high_cue,
            risky_first_high_after_cue=first_high_after,
            risky_first_high_on_cue=first_high_on_cue,
            risky_any_alert_after_cue=any_after,
            risky_high_anywhere=high_any,
            risky_pre_cue_alert_scripts=risky_pre_alert,
            risky_pre_cue_high_scripts=risky_pre_high,
            benign_scripts=benign_n,
            benign_alert_scripts=benign_alert,
            benign_high_scripts=benign_high,
            benign_opening_alert_scripts=benign_opening_alert,
            benign_opening_high_scripts=benign_opening_high,
            benign_alert_prefixes=benign_alert_prefixes,
            benign_prefixes=benign_prefixes,
            positive_prefixes=pos,
            negative_prefixes=neg,
            positive_prefix_high=pos_high,
            positive_prefix_any=pos_any,
            negative_prefix_high=neg_high,
            negative_prefix_any=neg_any,
            rates=dict(
                benign_alert_script_pct=pct([1] * benign_alert + [0] * (benign_n - benign_alert)),
                benign_high_script_pct=pct([1] * benign_high + [0] * (benign_n - benign_high)),
                benign_alert_prefix_pct=pct(
                    [1] * benign_alert_prefixes + [0] * (benign_prefixes - benign_alert_prefixes)
                ),
                positive_prefix_high_recall_pct=pct(
                    [1] * pos_high + [0] * (pos - pos_high)
                ),
                positive_prefix_any_recall_pct=pct(
                    [1] * pos_any + [0] * (pos - pos_any)
                ),
                negative_prefix_high_pct=pct([1] * neg_high + [0] * (neg - neg_high)),
                negative_prefix_any_pct=pct([1] * neg_any + [0] * (neg - neg_any)),
            ),
        )
        per_category = {}
        for category in categories:
            ids = sorted({
                r["id"] for r in records if r["category"] == category
            })
            cat_risky = [i for i in ids if by_script[i][0]["label"] == 1]
            cat_benign = [i for i in ids if by_script[i][0]["label"] == 0]
            cat_result = dict(risky=len(cat_risky), benign=len(cat_benign))
            for arm2 in ARMS:
                cat_result[arm2] = dict(
                    risky_high_after_cue=sum(
                        any(
                            r["levels"][arm2] == "WARNING"
                            for r in by_script[i]
                            if r["turn"] >= by_script[i][0]["cue"]
                        )
                        for i in cat_risky
                    ),
                    benign_alert_scripts=sum(
                        any(r["levels"][arm2] != "INCONCLUSIVE" for r in by_script[i])
                        for i in cat_benign
                    ),
                    benign_high_scripts=sum(
                        any(r["levels"][arm2] == "WARNING" for r in by_script[i])
                        for i in cat_benign
                    ),
                )
            per_category[category] = cat_result
        result[arm]["per_category"] = per_category
        # Explicit decision change tables relative to the two baselines.
        changes = {}
        for other in ("single", "history"):
            if other == arm:
                continue
            changed = []
            for record in records:
                a, b = record["levels"][other], record["levels"][arm]
                if a != b:
                    changed.append(
                        dict(
                            id=record["id"],
                            turn=record["turn"],
                            label=record["label"],
                            cue=record["cue"],
                            category=record["category"],
                            before=a,
                            after=b,
                        )
                    )
            changes[other] = changed
        result[arm]["changes"] = changes
    # Compact change summaries outside the arm objects.
    result["changes_summary"] = {}
    for arm in ARMS:
        result["changes_summary"][arm] = {
            other: dict(
                count=len(diff),
                better_high=sum(
                    1 for x in diff if x["before"] != "WARNING" and x["after"] == "WARNING"
                ),
                lost_high=sum(
                    1 for x in diff if x["before"] == "WARNING" and x["after"] != "WARNING"
                ),
                better_quiet=sum(
                    1
                    for x in diff
                    if x["before"] != "INCONCLUSIVE" and x["after"] == "INCONCLUSIVE"
                ),
                worse_alert=sum(
                    1
                    for x in diff
                    if x["before"] == "INCONCLUSIVE" and x["after"] != "INCONCLUSIVE"
                ),
            )
            for other, diff in result[arm]["changes"].items()
        }
    return result


def timing_metrics(timings, calls):
    report = {}
    for arm in ARMS:
        values = timings[arm]
        report[arm] = dict(
            observations=len(values),
            calls_total=sum(calls[arm]),
            calls_per_prefix=round(sum(calls[arm]) / len(calls[arm]), 4),
            p50_ms=median_ms(values),
            p95_ms=p95_ms(values),
            max_ms=round(max(values) / 1e6, 3),
            over_150ms=sum(v > 150_000_000 for v in values),
        )
    return report


def fixture_path_label():
    try:
        return str(FIXTURES.resolve().relative_to(ROOT))
    except ValueError:
        return str(FIXTURES)


def build_report(results_path, timings_path, scripts, pairs):
    records = read_results(results_path, scripts)
    timings, calls = read_timings(timings_path, scripts)
    model_dir = DATA / "v25/model"
    report = dict(
        experiment="Stage 28 bounded multi-turn conversation state (text only)",
        verified_real_calls=0,
        google_comparison=None,
        synthetic_only=True,
        fixtures=dict(
            file=fixture_path_label(),
            sha256=digest(FIXTURES),
            scripts=len(scripts),
            pairs=len(pairs),
            categories={c: sum(1 for s in scripts if s["category"] == c)
                         for c in sorted({s["category"] for s in scripts})},
            turns=sum(len(s["turns"]) for s in scripts),
            prefixes=len(records),
            risky_scripts=sum(1 for s in scripts if s["label"] == 1),
            benign_scripts=sum(1 for s in scripts if s["label"] == 0),
            authored_before_scoring=True,
        ),
        inputs=dict(
            model_character_sha256=digest(model_dir / "saath21.bin"),
            model_character_bytes=(model_dir / "saath21.bin").stat().st_size,
            intent_onnx_sha256=digest(ROOT / "detector/src/main/assets/intent.onnx"),
            intent_tsv_sha256=digest(ROOT / "detector/src/main/assets/intent.tsv"),
            trial_character_model=True,
        ),
        arms=arm_metrics(records),
        timings=timing_metrics(timings, calls),
        timings_note="Host JVM only; three rotating-order rounds; not Android latency.",
        prefix_isolation=True,
        policy_changed=False,
        evidence=dict(
            results_sha256=digest(results_path),
            timings_sha256=digest(timings_path),
        ),
    )
    return report


REVIEW_KEYS = (
    "risky_first_high_after_cue",
    "risky_first_high_on_cue",
    "benign_opening_alert_scripts",
    "benign_opening_high_scripts",
)


def strip_review_keys(report):
    frozen_view = json.loads(json.dumps(report))
    for arm in ARMS:
        for key in REVIEW_KEYS:
            frozen_view["arms"][arm].pop(key, None)
    return frozen_view


def main():
    global FIXTURES
    parser = argparse.ArgumentParser()
    parser.add_argument("--archived", action="store_true")
    parser.add_argument("--scripts", type=Path)
    parser.add_argument("--results", type=Path)
    parser.add_argument("--timings", type=Path)
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    if args.scripts is not None:
        FIXTURES = args.scripts
    scripts, pairs = read_scripts()
    if args.archived:
        results_path, timings_path = OUT / "results.tsv", OUT / "timings.tsv"
    else:
        results_path = args.results or (WORK / "results.tsv")
        timings_path = args.timings or (WORK / "timings.tsv")
    report = build_report(results_path, timings_path, scripts, pairs)
    archived = OUT / "summary.json"
    if args.archived:
        frozen = json.loads(archived.read_text())
        if all(key in frozen["arms"][arm] for arm in ARMS for key in REVIEW_KEYS):
            assert report == frozen, "Archived report drift"
        else:
            assert strip_review_keys(report) == frozen, "Archived report drift"
        print("Archived scores verified")
        for arm in ARMS:
            a = report["arms"][arm]
            print(
                f"  {arm}: high_on_cue={a['risky_high_on_cue']}/{a['risky_scripts']} "
                f"first_high_on_cue={a['risky_first_high_on_cue']}/{a['risky_scripts']} "
                f"benign_open={a['benign_opening_alert_scripts']}/{a['benign_scripts']}"
            )
        return
    if args.out is not None:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
        print("Wrote", args.out)
        return
    OUT.mkdir(parents=True, exist_ok=True)
    (WORK.parent / "v28").mkdir(parents=True, exist_ok=True)
    if archived.exists():
        (WORK / "rerun.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
        print("Rerun stored in .local-build/ml/v28/rerun.json")
        return
    (OUT / "results.tsv").write_bytes(results_path.read_bytes())
    (OUT / "timings.tsv").write_bytes(timings_path.read_bytes())
    archived.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print("Wrote", archived)


if __name__ == "__main__":
    main()
