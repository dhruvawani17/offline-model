"""Fetch and patch the pinned Stage 27 streaming Zipformer2 CTC encoder.

Source model: mobilebytesensei/betterflow-hindi-streaming-ctc at the immutable
revision below. The public model card declares Apache-2.0 and credits
Vengadanathan/hindi-hinglish-zipformer-ctc-streaming (337 h, Apache-2.0).
Source weights are unmodified except for int8 quantization by the publisher;
this script only replaces Arm-incompatible ConvInteger nodes with an
equivalent float Conv formulation so sherpa-onnx can load it on Apple silicon.
"""

import argparse
import copy
import hashlib
import json
from pathlib import Path
import sys
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_DIR = ROOT / ".local-build/ml/streaming/hi-hinglish"
REPO = "mobilebytesensei/betterflow-hindi-streaming-ctc"
REVISION = "2c8ad90337fa5228dd182ab0525db1c71f18eb72"
BASE = f"https://huggingface.co/{REPO}/resolve/{REVISION}/"
FILES = {
    "README.md": "fdcfdd8b76190779825d09a5dfe3d3a2b8402b7793282a605809b74937491fcc",
    "encoder.int8.onnx": "e5758a0c0549063edf02fafc8af1be19d42715eb816d1b8f4d45e8de0fa6d039",
    "tokens.txt": "800fa1703a555fe52fbd8271f1b3764c5911a94cd16e3b618333118aadd75771",
}
PATCHED = "317bea85fdd102e1cd7630b1642cde6e6435dfd14595ce8e4c2358812edfe17f"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for block in iter(lambda: fh.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def ensure(target, url, expected):
    if target.exists():
        if digest(target) != expected:
            sys.exit(f"Unexpected local contents in {target}. Refusing to replace.")
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    part = target.with_suffix(target.suffix + ".part")
    try:
        with urllib.request.urlopen(url, timeout=120) as response, part.open("wb") as out:
            for block in iter(lambda: response.read(1 << 20), b""):
                out.write(block)
        if digest(part) != expected:
            sys.exit(f"Checksum failed for {target}")
        part.replace(target)
    finally:
        if part.exists():
            part.unlink()


def patch_encoder(source, target):
    try:
        import onnx
        import numpy as np
        from onnx import helper, numpy_helper
    except ImportError as error:
        sys.exit(f"onnx and numpy are required to patch the encoder: {error}")
    model = onnx.load(str(source))
    initializers = {init.name: init for init in model.graph.initializer}
    nodes, added = [], []
    patched = 0
    for node in model.graph.node:
        if node.op_type != "ConvInteger":
            nodes.append(node)
            continue
        x, weight, x_zero, weight_zero = node.input
        wq = numpy_helper.to_array(initializers[weight])
        wz = numpy_helper.to_array(initializers[weight_zero])
        # ConvInteger computes Conv(x - x_zero, wq - wz), then a later Mul
        # applies scales. Convert only the integer-weight difference to float.
        wdiff = numpy_helper.from_array(
            wq.astype(np.float32) - wz.astype(np.float32), name=node.name + "_wdiff"
        )
        added.append(wdiff)
        name = node.name
        cast_x = helper.make_node("Cast", [x], [name + "_x_f"], name=name + "_castx", to=1)
        cast_z = helper.make_node("Cast", [x_zero], [name + "_z_f"], name=name + "_castz", to=1)
        sub = helper.make_node("Sub", [name + "_x_f", name + "_z_f"], [name + "_x_c"], name=name + "_subz")
        conv = helper.make_node("Conv", [name + "_x_c", name + "_wdiff"], list(node.output), name=name)
        for attribute in node.attribute:
            conv.attribute.append(copy.deepcopy(attribute))
        nodes.extend((cast_x, cast_z, sub, conv))
        patched += 1
    del model.graph.node[:]
    model.graph.node.extend(nodes)
    model.graph.initializer.extend(added)
    part = target.with_suffix(target.suffix + ".part")
    try:
        onnx.save(model, str(part))
        if digest(part) != PATCHED:
            sys.exit(f"Patched encoder hash drifted: {digest(part)}")
        part.replace(target)
    finally:
        if part.exists():
            part.unlink()
    return patched


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dir", type=Path, default=DEFAULT_DIR)
    args = parser.parse_args()
    target = args.dir
    for name, expected in FILES.items():
        ensure(target / name, BASE + name, expected)
    patched = target / "encoder.arm.onnx"
    if patched.exists():
        if digest(patched) != PATCHED:
            sys.exit(f"Unexpected local contents in {patched}. Refusing to replace.")
        node_count = 70
    else:
        node_count = patch_encoder(target / "encoder.int8.onnx", patched)
    provenance = {
        "repository": REPO,
        "revision": REVISION,
        "license": "apache-2.0",
        "source_weights": "Vengadanathan/hindi-hinglish-zipformer-ctc-streaming",
        "base_url": BASE,
        "files": {
            name: {"sha256": sha, "bytes": (target / name).stat().st_size}
            for name, sha in {**FILES, "encoder.arm.onnx": PATCHED}.items()
        },
        "patch": {
            "operation": "replace ConvInteger with Cast/Sub/float Conv",
            "patched_nodes": node_count,
            "remaining_ConvInteger": 0,
            "output_sha256": PATCHED,
        },
    }
    (target / "provenance.json").write_text(json.dumps(provenance, indent=2) + "\n")
    print("Verified pinned streaming model in", target)
    print(json.dumps(provenance["files"], indent=2))


if __name__ == "__main__":
    main()
