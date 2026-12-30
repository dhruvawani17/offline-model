"""Verify local Saath assets offline. Only --fetch permits public downloads."""
import argparse
import hashlib
import json
import shutil
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def matches(path, asset):
    if not path.is_file() or path.stat().st_size != asset["bytes"]:
        return False
    digest = hashlib.sha256()
    with path.open("rb") as src:
        for block in iter(lambda: src.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest() == asset["sha256"]


def fetch(path, asset):
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=path.parent) as tmp:
        with urllib.request.urlopen(asset["url"], timeout=120) as src:
            shutil.copyfileobj(src, tmp)
        tmp.flush()
        if not matches(Path(tmp.name), asset):
            raise ValueError(f"Download checksum mismatch for {path}")
        path.hardlink_to(tmp.name)


def probe(path):
    import numpy as np
    import onnxruntime as ort
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    session = ort.InferenceSession(str(path), opts, providers=["CPUExecutionProvider"])
    if path.name == "model.int8.onnx" and "asr" in path.parts:
        x = np.random.default_rng(42).normal(size=(1, 80, 300)).astype("float32")
        y = session.run(None, {"audio_signal": x, "length": np.array([300], np.int64)})[0]
        # Unused multilingual vocabulary entries are masked with negative infinity.
        if y.shape != (1, 75, 5633) or not np.isfinite(y.max(-1)).all():
            raise ValueError(f"Invalid ASR output for {path}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true", help="restore missing public inputs with URLs")
    parser.add_argument("--smoke", action="store_true", help="load ONNX graphs and probe IndicConformer")
    args = parser.parse_args()
    models = json.loads((ROOT / "reports/roadmap/models.json").read_text())
    failures = []
    for name, assets in models.items():
        before = len(failures)
        for asset in assets:
            path = (ROOT / asset["path"]).resolve()
            path.relative_to(ROOT)
            if args.fetch and not path.exists() and "url" in asset:
                if path != ROOT / ".local-build/ml/dhwani/best_model.onnx":
                    path.relative_to(ROOT / ".local-build/ml/roadmap")
                fetch(path, asset)
            if not matches(path, asset):
                failures.append(str(path))
            elif args.smoke and path.suffix == ".onnx":
                probe(path)
        print(name, len(assets), "OK" if before == len(failures) else "FAILED")
    if failures:
        raise SystemExit("Missing or changed files\n" + "\n".join(failures))


if __name__ == "__main__":
    main()
