"""Local, aggregate-only scorer for pre-registered, independent matched call trials."""

import argparse
import collections
import hashlib
import json
import math
import re
import statistics
from pathlib import Path

from scipy.stats import beta

HEADER = "case\tlanguage\tscam\tstart_ms\tdeadline_ms\tend_ms\tsaath_eligible\tgoogle_eligible"
OBS = "case\tsaath_review_ms\tsaath_warning_ms\tgoogle_warning_ms"
LANGS = {"hi-en", "hi", "mr", "en-IN"}


def require(condition):
    if not condition:
        raise ValueError("Invalid trial input")


def integer(value):
    require(re.fullmatch(r"0|[1-9][0-9]{0,8}", value))
    return int(value)


def rows(data, header):
    lines = data.decode("ascii").splitlines()
    require(len(lines) > 1 and lines[0] == header)
    result = {}
    for line in lines[1:]:
        fields = line.split("\t")
        key = fields[0]
        require(len(fields) == len(header.split("\t")))
        require(re.fullmatch("[0-9a-f]{32}", key) and key not in result)
        result[key] = fields[1:]
    return result


def cohort(data):
    cases = {}
    for key, (language, label, start, deadline, end, a, b) in rows(
        data, HEADER
    ).items():
        require(language in LANGS and label in ("0", "1"))
        start, deadline, end = map(integer, (start, deadline, end))
        require(end > 0 and a in ("0", "1") and b in ("0", "1"))
        require(
            0 <= start < deadline <= end if label == "1" else start == deadline == 0
        )
        cases[key] = language, int(label), start, deadline, end, a, b
    return cases


def bound(k, n, upper, alpha=0.05 / 4):
    # Four one-sided exact binomial bounds across two paired endpoints.
    if upper:
        return 1 if k == n else float(beta.ppf(1 - alpha, k + 1, n - k))
    return 0 if k == 0 else float(beta.ppf(alpha, k, n - k + 1))


def rate(k, n):
    if not n:
        return None
    return dict(
        estimate=k / n, exact_95=[bound(k, n, False, 0.025), bound(k, n, True, 0.025)]
    )


def compare(pairs, higher_is_better):
    n = len(pairs)
    if not n:
        return None
    plus = pairs.count((True, False))
    minus = pairs.count((False, True))
    limit = bound(plus, n, not higher_is_better) - bound(minus, n, higher_is_better)
    saath, google = sum(s for s, _ in pairs), sum(g for _, g in pairs)
    return dict(
        n=n,
        saath=saath,
        google=google,
        saath_rate=rate(saath, n),
        google_rate=rate(google, n),
        saath_only=plus,
        google_only=minus,
        difference=(plus - minus) / n,
        **{"lower" if higher_is_better else "upper": limit}
    )


def p95(values):
    return sorted(values)[math.ceil(0.95 * len(values)) - 1] if values else None


def summarize(calls):
    risky, ordinary, delays, google_delays = [], [], [], []
    joint_delays = []
    within_5s = collections.Counter()
    counts = collections.Counter()
    for label, start, deadline, review, warning, google in calls:
        if label:
            s = warning is not None and start <= warning < deadline
            g = google is not None and start <= google < deadline
            risky.append((s, g))
            if s:
                delays.append(warning - start)
                within_5s["saath"] += int(warning - start <= 5000)
            if g:
                google_delays.append(google - start)
                within_5s["google"] += int(google - start <= 5000)
            if s and g:
                joint_delays.append((warning - start, google - start))
            for name, value in [("saath", warning), ("google", google)]:
                if value is None:
                    counts[name + "_miss"] += 1
                elif value < start:
                    counts[name + "_premature"] += 1
                elif value >= deadline:
                    counts[name + "_late"] += 1
            counts["saath_timely_any"] += int(
                s or (review is not None and start <= review < deadline)
            )
        else:
            ordinary.append(
                (review is not None or warning is not None, google is not None)
            )
            counts["saath_false_high"] += int(warning is not None)
    # Product-specific successful-call percentiles can compare different subsets.
    # Use identical observations for this additional descriptive latency view.
    same_saath = [s for s, _ in joint_delays]
    same_google = [g for _, g in joint_delays]
    return dict(
        timely_high=compare(risky, True),
        false_any=compare(ordinary, False),
        saath_p95_timely_ms=p95(delays),
        google_p95_timely_ms=p95(google_delays),
        saath_timely_latency_samples=len(delays),
        google_timely_latency_samples=len(google_delays),
        timely_high_within_5s=dict(
            paired_risky=len(risky),
            saath=rate(within_5s["saath"], len(risky)),
            google=rate(within_5s["google"], len(risky)),
        ),
        jointly_timely_latency=dict(
            n=len(joint_delays),
            saath_p50_ms=statistics.median(same_saath) if joint_delays else None,
            google_p50_ms=statistics.median(same_google) if joint_delays else None,
            saath_p95_ms=p95(same_saath),
            google_p95_ms=p95(same_google),
            median_saath_minus_google_ms=(
                statistics.median(s - g for s, g in joint_delays) if joint_delays else None
            ),
        ),
        saath_false_high_rate=rate(counts["saath_false_high"], len(ordinary)),
        counts=dict(counts),
    )


def score(manifest, observations, digest):
    require(hashlib.sha256(manifest).hexdigest() == digest)
    cases = cohort(manifest)
    observed = rows(observations, OBS)
    require(cases.keys() == observed.keys())
    groups = collections.defaultdict(list)
    coverage = collections.Counter()
    enrollment = collections.defaultdict(collections.Counter)
    for key, (language, label, start, deadline, end, a, b) in cases.items():
        review, warning, google = observed[key]
        require((review == "NA") == (warning == "NA"))
        require((warning == "NA") == (a == "0") and (google == "NA") == (b == "0"))
        values = []
        for value in (review, warning, google):
            ms = None if value in {"none", "NA"} else integer(value)
            require(ms is None or ms <= end)
            values.append(ms)
        stratum = enrollment[language, "risky" if label else "legitimate"]
        stratum["enrolled"] += 1
        if warning == "NA" or google == "NA":
            reason = (
                "both"
                if warning == google
                else ("saath" if warning == "NA" else "google")
            )
            coverage[reason + "_unavailable"] += 1
            stratum[reason + "_unavailable"] += 1
            continue
        stratum["paired"] += 1
        groups[language].append((label, start, deadline, *values))
    paired = [row for group in groups.values() for row in group]
    return dict(
        enrolled=len(cases),
        paired=len(paired),
        excluded=dict(coverage),
        enrollment_by_language_and_label=[
            {"language": language, "label": label,
             **{key: totals[key] for key in (
                 "enrolled", "paired", "saath_unavailable", "google_unavailable", "both_unavailable"
             )}}
            for (language, label), totals in sorted(enrollment.items())
        ],
        pooled=summarize(paired),
        by_language={k: summarize(v) for k, v in groups.items()},
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("observations", nargs="?", type=Path)
    parser.add_argument("--sha256")
    args = parser.parse_args()
    try:
        manifest = args.manifest.read_bytes()
        if args.observations is None:
            cohort(manifest)
            print(hashlib.sha256(manifest).hexdigest())
        else:
            print(
                json.dumps(
                    score(manifest, args.observations.read_bytes(), args.sha256),
                    indent=2,
                )
            )
    except (ValueError, OSError):
        parser.error(
            "Check frozen cohort, outcomes, timing, eligibility and unique groups."
        )


if __name__ == "__main__":
    main()
