#!/usr/bin/env python3
"""Score a pre-registered on-device voice-origin study. Does not run a detector."""
import argparse
import csv
import hashlib
import io
import json
import math
import re
from collections import defaultdict
from pathlib import Path

TRIAL = ["case", "group", "language", "route", "origin", "family"]
OBS = ["case", "outcome"]
ORIGINS = {"human", "human-replay", "synthetic", "clone"}
OUTCOMES = {"flag", "no-flag", "abstained", "unsupported", "error", "not-run"}
MEASURED = {"flag", "no-flag", "abstained"}
ALIAS = re.compile(r"[0-9a-f]{32}\Z")
TAG = re.compile(r"[a-z][a-z0-9-]{0,31}\Z")


def read_rows(data, fields):
    reader = csv.DictReader(io.StringIO(data.decode("ascii"), newline=""), strict=True)
    if reader.fieldnames != fields:
        raise ValueError("unexpected CSV columns")
    rows = list(reader)
    if not rows or any(None in r or None in r.values() for r in rows):
        raise ValueError("empty or malformed CSV")
    return rows


def interval(successes, total):
    """Descriptive 95% Wilson interval (independent trials within a cell)."""
    if not total:
        return None
    p = successes / total
    z = 1.959963984540054
    denom = 1 + z*z/total
    center = (p + z*z/(2*total)) / denom
    half = z * math.sqrt(p*(1-p)/total + z*z/(4*total*total)) / denom
    return [max(0., center-half), min(1., center+half)]


def score(manifest, observations, expected_digest, required):
    digest = hashlib.sha256(manifest).hexdigest()
    if digest != expected_digest:
        raise ValueError("manifest differs from the pre-registered digest")
    trials, groups = {}, set()
    for row in read_rows(manifest, TRIAL):
        case, group, language, route, origin, family = (row[k] for k in TRIAL)
        if not ALIAS.fullmatch(case) or not ALIAS.fullmatch(group) or case in trials or group in groups:
            raise ValueError("invalid or duplicated trial/group alias")
        if not TAG.fullmatch(language) or not TAG.fullmatch(route) or origin not in ORIGINS:
            raise ValueError("invalid language, route or voice origin")
        if (origin in {"human", "human-replay"} and family != "none") or (
            origin in {"clone", "synthetic"} and (not TAG.fullmatch(family) or family == "none")
        ):
            raise ValueError("clone and synthetic trials require a generator family tag")
        trials[case] = (language, route, origin, family)
        groups.add(group)
    results = {}
    if observations is not None:
        for row in read_rows(observations, OBS):
            case, outcome = (row[k] for k in OBS)
            if case not in trials or case in results or outcome not in OUTCOMES:
                raise ValueError("unknown, duplicate or invalid observation")
            results[case] = outcome
        if results.keys() != trials.keys():
            raise ValueError("include an outcome for every frozen trial")
    cells, families = defaultdict(list), defaultdict(list)
    for case, (lang, route, origin, family) in trials.items():
        outcome = results.get(case, "not-run")
        cells[lang, route, origin].append(outcome)
        if family != "none":
            families[lang, route, origin, family].append(outcome)

    def summarize(rows):
        total = len(rows)
        flags = rows.count("flag")
        measured = sum(r in MEASURED for r in rows)
        return {"enrolled": total, "flags": flags, "measured": measured,
                "abstained": rows.count("abstained"), "unavailable": total-measured,
                "flag_rate": flags/total if total else None, "flag_rate_95ci": interval(flags, total)}

    reasons = []
    screened = required | {(lang, route) for lang, route, _ in cells}
    for lang, route in sorted(screened):
        for origin in sorted(ORIGINS):
            rows = cells.get((lang, route, origin), [])
            prefix = f"{lang}/{route}/{origin}"
            if not rows or any(r not in MEASURED for r in rows):
                reasons.append(f"{prefix}: missing or unavailable observations")
                continue
            if rows.count("abstained") / len(rows) > .05:
                reasons.append(f"{prefix}: more than 5% inconclusive results")
            if origin in {"human", "human-replay"}:
                if interval(rows.count("flag"), len(rows))[1] > .01:
                    reasons.append(f"{prefix}: human false-warning upper bound exceeds 1%")
            elif origin == "clone":
                study_families = sorted(
                    (f, values) for (*cell, f), values in families.items()
                    if cell == [lang, route, origin])
                if len(study_families) < 3:
                    reasons.append(f"{prefix}: fewer than three evaluated clone families")
                for family, outcomes in study_families:
                    if interval(outcomes.count("flag"), len(outcomes))[0] < .80:
                        reasons.append(f"{prefix}/{family}: clone recall lower bound below 80%")
    return {"manifest_sha256": digest, "enrolled": len(trials), "observed": len(results),
            "required": [list(cell) for cell in sorted(required)],
            "by_origin": [{"language": l, "route": r, "origin": o, **summarize(rows)}
                          for (l, r, o), rows in sorted(cells.items())],
            "by_family": [{"language": l, "route": r, "origin": o, "family": f, **summarize(rows)}
                          for (l, r, o, f), rows in sorted(families.items())],
            "screen_pass": not reasons, "screen_reasons": reasons,
            "note": "Numeric research screen only. Independence, rights, clone origin, "
                    "holdout, hardware and product release require independent review."}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("manifest", type=Path)
    p.add_argument("observations", type=Path, nargs="?")
    p.add_argument("--sha256", help="Digest recorded before collecting outcomes")
    p.add_argument("--require", action="append", required=True, metavar="LANGUAGE:ROUTE",
                   help="Pre-registered language and audio route, repeat per required cell")
    args = p.parse_args()
    try:
        required = {tuple(x.split(":")) for x in args.require}
        if any(len(pair) != 2 or not all(TAG.fullmatch(x) for x in pair) for pair in required):
            raise ValueError("invalid required language:route")
        raw = args.manifest.read_bytes()
        if args.observations and not args.sha256:
            raise ValueError("scoring requires the digest recorded before inference")
        digest = args.sha256 or hashlib.sha256(raw).hexdigest()
        report = score(raw, args.observations.read_bytes() if args.observations else None,
                       digest, required)
        print(json.dumps(report, indent=2, allow_nan=False))
    except (ValueError, OSError, csv.Error) as err:
        p.exit(2, f"Voice evaluation: {err}\n")


if __name__ == "__main__":
    main()
