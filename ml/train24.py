"""Train an offline character model challenger using only previously cleared development data."""

from v21_data import V, DATA, R, ROOT, read, norm, digest
from sources import LANGS
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from pack21 import export
import json, hashlib, numpy as np


def train(stage="v24", run="model"):
    assert stage in ("v24", "v25")
    assert run == "model" or (stage == "v25" and run in {"first-fit", "lower-weight"})
    v = DATA / stage
    if run != "model":
        v = v / run
    report = ROOT / "reports" / stage
    assert (
        digest((V / "train.jsonl").read_text())
        == json.load((R / "freeze.json").open())["train"]["sha256"]
    )
    dev = read("train")
    x = [r["text"] for r in dev]
    y = [r["y"] for r in dev]
    exclude = set(x) | {r["text"] for r in read("test") + read("val")}
    added = set()
    for name in LANGS + ["hi-en", "all-auto"]:
        for line in (DATA / ("eval-" + name + ".tsv")).read_text().splitlines():
            r = line.split("\t")
            if r[1] not in LANGS + ["hi-en"]:
                continue
            s = norm(r[9])
            if s and s not in exclude:
                added.add(s)
    assert len(added) == 211
    x += sorted(added)
    y += [0] * len(added)
    # Transcriptions are correlated and out of domain. Reduce influence relative to full ASR adaptation.
    negative_weight = 0.1 if run == "lower-weight" else 0.35
    weights = [1.0] * len(dev) + [negative_weight] * len(added)
    if stage == "v25":
        phrases = (ROOT / "ml/disclosure25.tsv").read_text().splitlines()
        assert len(phrases) == 36
        for line in phrases[: 36 if run == "model" else 24]:
            label, phrase = line.split("\t")
            text = norm(phrase)
            assert text and text not in exclude and text not in x
            x.append(text)
            y.append(int(label))
            weights.append(1.0)
    tf = TfidfVectorizer(
        analyzer="char_wb", ngram_range=(2, 5), min_df=2, sublinear_tf=True
    )
    clf = LogisticRegression(
        C=5,
        max_iter=600,
        solver="liblinear",
        random_state=2117,
        class_weight="balanced",
        intercept_scaling=100,
        tol=1e-6,
    ).fit(tf.fit_transform(x), y, sample_weight=weights)
    assert clf.n_iter_.max() < 600 and np.isfinite(clf.coef_).all()
    out = v / "model"
    out.mkdir(exist_ok=True, parents=True)
    raw = v / "char.json"
    raw.write_text(
        json.dumps(
            dict(
                vocabulary={k: int(i) for k, i in tf.vocabulary_.items()},
                idf=tf.idf_.tolist(),
                weight=clf.coef_[0].tolist(),
                bias=float(clf.intercept_[0]),
            )
        )
    )
    export(raw, out / "saath21.bin")
    for name in ("intent.tsv", "intent.onnx"):
        file = out / name
        if not file.exists():
            file.symlink_to(ROOT / "detector/src/main/assets" / name)
    meta = dict(
        source="V21 development texts with downweighted non-call ASR negatives",
        training=len(x),
        extra=len(added),
        negative_weight=negative_weight,
        features=len(tf.vocabulary_),
        sha256=hashlib.sha256((out / "saath21.bin").read_bytes()).hexdigest(),
    )
    if stage == "v25":
        meta["additional_authored_examples"] = len(x) - len(dev) - len(added)
        meta["source"] += " and authored disclosure requests and controls"
        for name in ("packs.der", "aasist.onnx"):
            if not (out / name).exists():
                (out / name).symlink_to(ROOT / "detector/src/main/assets" / name)
    print(meta)
    report.mkdir(exist_ok=True, parents=True)
    lock = report / (run + ".json")
    if lock.exists() and json.loads(lock.read_text()) != meta:
        raise ValueError("Model drift. Use a new report version.")
    lock.write_text(json.dumps(meta, indent=2) + "\n")


if __name__ == "__main__":
    train()
