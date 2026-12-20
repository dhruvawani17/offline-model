"""Score frozen, metadata-only Saath call/clip trials without a comparator device."""

import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import io
import json
import math
from pathlib import Path
import re
import statistics

MANIFEST = (
    "case,group,cohort,language,device,route,label,cue_ms,deadline_ms,end_ms"
)
OBSERVATIONS = "case,asr_state,asr_review_ms,asr_warning_ms,gold_state,gold_review_ms,gold_warning_ms"
COHORTS = {"field-call", "scripted-call", "speech-control"}
STATES = {"scored", "abstained", "unsupported", "error", "not-run"}
MEASURED = {"scored", "abstained"}
OPAQUE = re.compile(r"[0-9a-f]{32}")
TAG = re.compile(r"[a-zA-Z][a-zA-Z0-9_-]{0,23}")


def require(ok, description):
    if not ok:
        raise ValueError(description)


def rows(data, header):
    try:
        reader = csv.reader(io.StringIO(data.decode("ascii"), newline=""), strict=True)
        columns = header.split(",")
        require(next(reader, None) == columns, "Unexpected CSV header")
        result = {}
        for row in reader:
            require(len(row) == len(columns), f"Wrong column count at row {reader.line_num}")
            key, *values = row
            require(OPAQUE.fullmatch(key) and key not in result,
                    f"Invalid or duplicate case identifier at row {reader.line_num}")
            result[key] = values
        require(result, "No trials")
        return result
    except (UnicodeError, csv.Error) as exc:
        raise ValueError("Input must be ASCII CSV containing metadata only") from exc


def milliseconds(raw):
    require(re.fullmatch(r"0|[1-9][0-9]{0,8}", raw), "Invalid timestamp")
    return int(raw)


def read_manifest(data):
    result, seen = {}, set()
    for case, row in rows(data, MANIFEST).items():
        group, cohort, language, device, route, label, cue, deadline, end = row
        require(OPAQUE.fullmatch(group) and group not in seen,
                "An independent group can appear only once per ledger")
        seen.add(group)
        require(cohort in COHORTS and all(TAG.fullmatch(v) for v in (language, device, route)),
                "Invalid cohort or stratum")
        require(label in ("benign", "risky"), "Invalid ground-truth label")
        require(cohort != "speech-control" or label == "benign",
                "Speech controls cannot supply a risky call label")
        end = milliseconds(end)
        require(end > 0, "Observation must have positive duration")
        if label == "risky":
            cue, deadline = milliseconds(cue), milliseconds(deadline)
            require(cue < deadline <= end, "Require cue before deadline within the trial")
        else:
            require(cue == deadline == "", "Benign trials must not have a risky cue or deadline")
            cue = deadline = None
        result[case] = (cohort, language, device, route, label, cue, deadline, end)
    return result


def arm(row, end):
    state, review, warning = row
    require(state in STATES, "Invalid observation state")
    require(state == "scored" or not (review or warning),
            "Only a scored observation can contain a warning timestamp")
    review, warning = (milliseconds(v) if v else None for v in (review, warning))
    require(all(v is None or v <= end for v in (review, warning)),
            "Alert after observation window")
    return state, review, warning


def rate(events, total):
    if not total:
        return None
    p = events / total
    z = 1.959963984540054
    scale = 1 + z * z / total
    center = (p + z * z / (2 * total)) / scale
    radius = z * math.sqrt(p * (1 - p) / total + z * z / (4 * total * total)) / scale
    return {"events": events, "total": total, "estimate": p,
            "wilson_95": [0.0 if not events else max(0, center - radius),
                          1.0 if events == total else min(1, center + radius)]}


def on_time(ts, cue, deadline):
    return ts is not None and cue <= ts < deadline


def missing_outcome_bounds(events, measured, enrolled):
    """Worst/best-case bounds over missing outcomes, not a confidence interval."""
    if not enrolled:
        return None
    missing = enrolled - measured
    return {
        "observed_events": events,
        "missing_outcomes": missing,
        "enrolled": enrolled,
        "lower": events / enrolled,
        "upper": (events + missing) / enrolled,
    }


def summarize_arm(trials, index, harm_deadlines=False):
    counts, delays = Counter(), []
    states = {label: Counter() for label in ("benign", "risky")}
    measured_benign_ms = 0
    for metadata, *results in trials:
        _, _, _, _, label, cue, deadline, end = metadata
        state, review, warning = results[index]
        counts[state] += 1
        states[label][state] += 1
        if label == "benign":
            counts["benign"] += 1
            if state in MEASURED:
                counts["benign_measured"] += 1
                measured_benign_ms += end
            counts["benign_any_alert"] += int(review is not None or warning is not None)
            counts["benign_warning"] += int(warning is not None)
            continue
        counts["risky"] += 1
        timely = on_time(warning, cue, deadline)
        counts["risky_timely_any"] += int(timely or on_time(review, cue, deadline))
        if harm_deadlines:
            warning_5s = timely and warning - cue <= 5000
            review_5s = on_time(review, cue, deadline) and review - cue <= 5000
            counts["risk_warning_5s"] += int(warning_5s)
            counts["risk_any_5s"] += int(warning_5s or review_5s)
        if timely:
            counts["risky_timely_warning"] += 1
            delays.append(warning - cue)
        elif warning is not None:
            counts["risky_premature_warning" if warning < cue else "risky_late_warning"] += 1
        else:
            counts["risky_no_warning"] += 1
    fully_not_run = counts["not-run"] == len(trials)
    # A wholly unused gold comparator is absent, not a zero-recall detector.
    recall_total = 0 if index == 1 and fully_not_run else counts["risky"]
    coverage_by_label = {}
    observation_flags = []
    for label, by_state in states.items():
        enrolled = counts[label]
        measured = sum(by_state[state] for state in MEASURED)
        scored = by_state["scored"]
        coverage_by_label[label] = {
            "measurement_coverage": rate(measured, enrolled),
            "scored_coverage": rate(scored, enrolled),
            "states": {state: by_state[state] for state in sorted(STATES)},
        }
        if not enrolled:
            observation_flags.append(label + "_not_enrolled")
        else:
            if measured != enrolled:
                observation_flags.append(label + "_has_missing_observations")
            if not scored:
                observation_flags.append(label + "_none_scored")
    return {
        **({
            "five_second_warning_recall_all_risky": rate(counts["risk_warning_5s"], recall_total),
            "five_second_any_recall_all_risky": rate(counts["risk_any_5s"], recall_total),
        } if harm_deadlines else {}),
        "coverage": rate(counts["scored"] + counts["abstained"], len(trials)),
        "abstention": rate(counts["abstained"], counts["scored"] + counts["abstained"]),
        "coverage_by_label": coverage_by_label,
        "observation_flags": observation_flags,
        "timely_warning_recall_all_risky": rate(counts["risky_timely_warning"], recall_total),
        "timely_any_recall_all_risky": rate(counts["risky_timely_any"], recall_total),
        "benign_any_alert_measured": rate(counts["benign_any_alert"], counts["benign_measured"]),
        "benign_warning_measured": rate(counts["benign_warning"], counts["benign_measured"]),
        "benign_any_alert_missing_outcome_bounds": missing_outcome_bounds(
            counts["benign_any_alert"], counts["benign_measured"], counts["benign"]),
        "benign_warning_missing_outcome_bounds": missing_outcome_bounds(
            counts["benign_warning"], counts["benign_measured"], counts["benign"]),
        "measured_benign_hours": measured_benign_ms / 3_600_000,
        "interrupted_benign_trials_per_measured_hour": (
            counts["benign_any_alert"] * 3_600_000 / measured_benign_ms
            if measured_benign_ms else None
        ),
        "timely_warning_median_ms": statistics.median(delays) if delays else None,
        "timely_warning_p95_ms": sorted(delays)[math.ceil(0.95 * len(delays)) - 1] if delays else None,
        "timely_warning_latency_samples": len(delays),
        "counts": dict(counts),
    }


def summarize(trials, harm_deadlines=False):
    matched = Counter()
    for meta, asr, gold in trials:
        _, _, _, _, label, cue, deadline, _ = meta
        if label != "risky" or asr[0] not in MEASURED or gold[0] not in MEASURED:
            continue
        a, g = on_time(asr[2], cue, deadline), on_time(gold[2], cue, deadline)
        matched["both" if a and g else "asr_only" if a else "gold_only" if g else "neither"] += 1
    return {
        "trials": len(trials), "asr": summarize_arm(trials, 0, harm_deadlines),
        "gold": summarize_arm(trials, 1, harm_deadlines),
        "timely_warning_matched_risky": {
            "total": sum(matched.values()),
            **{key: matched[key] for key in ("both", "asr_only", "gold_only", "neither")},
        },
    }


def score(manifest, observations, digest, *, harm_deadlines=False):
    require(hashlib.sha256(manifest).hexdigest() == digest, "Manifest SHA-256 mismatch")
    cases, observed = read_manifest(manifest), rows(observations, OBSERVATIONS)
    require(cases.keys() == observed.keys(), "Report one outcome for every registered case")
    cohorts = defaultdict(list)
    for case, meta in cases.items():
        results = observed[case]
        cohorts[meta[0]].append((meta, arm(results[:3], meta[-1]), arm(results[3:], meta[-1])))
    # Never pool public speech controls or scripted trials with genuine calls.
    report_cohorts = {
        cohort: {
            "overall": summarize(trials, harm_deadlines),
            "by_language_device_route": [
                {"language": language, "device": device, "route": route, **summarize(group, harm_deadlines)}
                for (language, device, route), group in sorted(stratify(trials).items())
            ],
        }
        for cohort, trials in sorted(cohorts.items())
    }
    field = report_cohorts.get("field-call")
    strata = field["by_language_device_route"] if field else []
    incomplete_strata = sum(bool(item["asr"]["observation_flags"]) for item in strata)
    return {
        "manifest_sha256": digest,
        "cohorts": report_cohorts,
        "field_observation_screen": {
            "status": (
                "no_field_calls_enrolled" if not field else
                "incomplete_field_observations" if incomplete_strata else
                "field_observations_require_study_review"
            ),
            "strata": len(strata),
            "incomplete_strata": incomplete_strata,
        },
    }


def stratify(trials):
    groups = defaultdict(list)
    for trial in trials:
        groups[trial[0][1:4]].append(trial)
    return groups


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("observations", nargs="?", type=Path)
    parser.add_argument("--sha256")
    parser.add_argument("--harm-deadlines", action="store_true",
                        help="Report 5-second recall only for independently frozen, uncapped harm deadlines")
    args = parser.parse_args()
    try:
        raw = args.manifest.read_bytes()
        if args.observations is None:
            read_manifest(raw)
            print(hashlib.sha256(raw).hexdigest())
        else:
            print(json.dumps(score(raw, args.observations.read_bytes(), args.sha256,
                                   harm_deadlines=args.harm_deadlines), indent=2))
    except (OSError, ValueError) as exc:
        # Do not echo local paths, input rows or recordings in diagnostics.
        parser.error(str(exc) if isinstance(exc, ValueError) else "Could not read local CSV")


if __name__ == "__main__":
    main()
