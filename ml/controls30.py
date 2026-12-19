"""Clip holdout for false-alert checks only. No transcripts or real calls exported."""
import hashlib
import io
import json
import tarfile
from pathlib import Path

import numpy as np
import pyarrow.parquet as pq
import soundfile as sf

root = Path(__file__).resolve().parents[1]
data = root / ".local-build/ml"
out = data / "v30/controls"
out.mkdir(parents=True, exist_ok=True)
old = {p.stem for p in data.rglob("*.pcm") if "v30" not in p.parts}
sha = lambda b: hashlib.sha256(b).hexdigest()
manifest = {}
seen = set()


def accept(group, uid, blob):
    audio, rate = sf.read(io.BytesIO(blob), dtype="float32")
    if rate != 16000 or audio.ndim != 1 or len(audio) < 128000:
        return False
    pcm = (np.clip(audio[:128000], -1, 1)*32767).astype("<i2").tobytes()
    key = sha(pcm)
    if key in seen:
        return False
    seen.add(key)
    name = group+"-"+key[:16]+".pcm"
    (out/name).write_bytes(pcm)
    manifest[name] = {"id":uid, "sha256":key}
    return True


# Reconstruct all prompt exclusions in voice21 and control21, including in-memory fits.
base = data/"fleurs/data/hi_in"
rows = [line.split("\t") for line in (base/"dev.tsv").read_text().splitlines()]
bench = json.loads((data/"bench/hi/reference.json").read_text())
exclude = {r[0] for r in rows if r[1][:-4] in bench}
ordered = {}
for r in sorted(rows,key=lambda r:sha(("v21-"+r[1]).encode())):
    if r[0] not in exclude and 96000 <= int(r[-2]) <= 192000:
        ordered.setdefault(r[0],r)
exclude.update(list(ordered)[:52])
exclude.update(r[0] for r in rows if r[1][:-4] in old)
with tarfile.open(base/"audio/dev.tar.gz","r|gz") as archive:
    by_name = {r[1]:r for r in rows}
    for item in archive:
        row = by_name.get(Path(item.name).name)
        if row and row[0] not in exclude and accept("hi",row[1][:-4],archive.extractfile(item).read()):
            exclude.add(row[0])
        if len(manifest)==24:
            break
assert len(manifest)==24
q = pq.ParquetFile(data/"audio/data/test-00000-of-00002.parquet")
speakers=set()
for batch in q.iter_batches(batch_size=16):
    for r in batch.to_pylist():
        blob=r["audio"]["bytes"]
        uid=sha(blob)[:16]
        if uid not in old and .15<=r["ratio_english_words"]<=.85 and accept("mix",uid,blob):
            speakers.add(r["speaker_id"])
        if len(manifest)==48:
            break
    if len(manifest)==48:
        break
assert len(manifest)==48 and set(manifest)=={f.name for f in out.glob("*.pcm")}
lock=out.parent/"selection.json"
if lock.exists():
    assert json.loads(lock.read_text())==manifest
else:
    lock.write_text(json.dumps(manifest,indent=2,sort_keys=True)+"\n")
print(len(manifest),"controls, MUCS speaker IDs",len(speakers),"manifest",sha(lock.read_bytes()))
