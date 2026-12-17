"""Compare two local intent models on identical public ASR outputs and regression texts."""

import csv
import hashlib
import json
import subprocess
from v21_data import norm, read
from report import DATA, ROOT, LANGS, metrics, tsv

OUT = ROOT / "reports/v24"
WORK = DATA / "v24"


def groups():
    selected = json.loads((OUT / "selection.json").read_text())
    clips = tsv("v24/unseen")
    assert (
        len(clips) == len(set(selected["clips"])) == selected["new_speaker_clips"] == 48
    )
    assert {r[2] for r in clips} == {uid + ".pcm" for uid in selected["clips"]}
    assert all(r[0:2] == ["hi-en", "unseen"] for r in clips)
    held_out = {norm(r[9]) for r in clips}
    assert len(held_out) == len(clips) and "" not in held_out
    assert held_out.isdisjoint(r["text"] for r in read("train"))
    yield "new_lecture_audio", [(0, r[9], r[4]) for r in clips]

    for name, files in [
        ("prior_matched_train", ["eval-" + l for l in LANGS + ["hi-en"]]),
        ("prior_auto_train", ["eval-all-auto"]),
        ("prior_secondary", ["v21/control"]),
    ]:
        rows = [r for f in files for r in tsv(f) if r[1] in LANGS + ["hi-en"]]
        assert len(rows) == len({(r[1], r[2]) for r in rows}) == 108
        if name.endswith("_train"):
            assert held_out.isdisjoint(norm(r[9]) for r in rows)
        yield name, [(0, r[9], None) for r in rows]

    with (ROOT / "reports/v22/decisions.csv").open() as fh:
        labels = list(csv.DictReader(fh))
    audit = tsv("v22/audit_input")
    assert len(labels) == len(audit) == 190
    assert all(int(r[0]) == i for i, r in enumerate(audit))
    pairs = [
        (int(label["label"]), row[1], label["lab_new"])
        for row, label in zip(audit, labels)
    ]
    assert sum(y for y, _, _ in pairs) == 106
    yield "stage22_regression", pairs
    yield "staged_hinglish_subset", [
        p for p, label in zip(pairs, labels) if label["set"] == "fresh"
    ]


def main():
    cases = dict(groups())
    vectors = [p for rows in cases.values() for p in rows]
    with (WORK / "replay.tsv").open("w") as f:
        for i, (_, text, _) in enumerate(vectors):
            print(i, text, "-", sep="\t", file=f)
    subprocess.run(["bash", "tools/replay24.sh"], cwd=ROOT, check=True)
    results = {}
    for method, folder in [("v21", "v21/assets"), ("v24", "v24/model")]:
        model = (DATA / folder / "saath21.bin").read_bytes()
        digest = hashlib.sha256(model).hexdigest()
        if method == "v24":
            assert digest == json.loads((OUT / "model.json").read_text())["sha256"]
        decisions = tsv("v24/" + method)
        assert len(decisions) == len(vectors)
        assert all(int(row[0]) == i for i, row in enumerate(decisions))
        if method == "v21":
            assert all(
                expected is None or expected == row[7]
                for (_, _, expected), row in zip(vectors, decisions)
            )
        report = dict(sha256=digest, bytes=len(model))
        pos = 0
        for name, rows in cases.items():
            measured = [(y, decisions[pos + i][7]) for i, (y, _, _) in enumerate(rows)]
            stats = metrics(measured)
            report[name] = stats
            print(
                method, name, [(k, m["tp"], m["fp"], m["fn"]) for k, m in stats.items()]
            )
            pos += len(rows)
        results[method] = report
    (OUT / "summary.json").write_text(json.dumps(results, indent=2) + "\n")


if __name__ == "__main__":
    main()
