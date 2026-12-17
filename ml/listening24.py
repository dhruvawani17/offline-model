"""New offline negative controls only. MUCS contains technical lectures, never fraud calls."""

import hashlib, io, json, collections
import pyarrow.parquet as pq
import soundfile as sf
from sources import DATA, ROOT

v = DATA / "v24"
v.mkdir(exist_ok=True)
dest = v / "unseen"
dest.mkdir(exist_ok=True)


def select():
    prior = {
        p.stem
        for d in ["bench/hi-en", "dev-mucs", "v21/control/hi-en"]
        for p in (DATA / d).glob("*.pcm")
    }
    assert len(prior) == 36
    q = pq.ParquetFile(DATA / "audio/data/test-00000-of-00002.parquet")
    old = set()
    found = set()
    candidates = []
    for batch in q.iter_batches(batch_size=32):
        for r in batch.to_pylist():
            b = r["audio"]["bytes"]
            uid = hashlib.sha256(b).hexdigest()[:16]
            spk = r["speaker_id"]
            if uid in prior:
                old.add(spk)
                found.add(uid)
                continue
            if not 0.15 <= r["ratio_english_words"] <= 0.85:
                continue
            x, rate = sf.read(io.BytesIO(b), dtype="float32")
            if rate == 16000 and x.ndim == 1 and 5 * rate <= len(x) <= 12 * rate:
                candidates.append((uid, spk, x, r["transcript"]))
    assert prior == found
    groups = collections.defaultdict(list)
    seen = set()
    for uid, spk, x, t in sorted(candidates, key=lambda r: r[0]):
        if uid in seen or t in seen:
            continue
        seen.update([uid, t])
        groups[spk].append((uid, x))
    chosen = []
    speakers = set()
    for idx in range(48):
        for spk in sorted(set(groups) - old):
            if idx >= len(groups[spk]) or len(chosen) >= 48:
                continue
            uid, x = groups[spk][idx]
            x.astype("<f4").tofile(dest / (uid + ".pcm"))
            chosen.append(uid)
            speakers.add(spk)
    assert len(chosen) == 48 and len(list(dest.glob("*.pcm"))) == 48
    result = dict(
        source="MUCS-Hinglish test shard 0",
        previous_clips_excluded=len(prior),
        speaker_ids=len(speakers),
        new_speaker_ids=len(speakers - old),
        new_speaker_clips=len(chosen),
        clips=chosen,
    )
    file = ROOT / "reports/v24/selection.json"
    file.parent.mkdir(exist_ok=True)
    if file.exists():
        assert json.loads(file.read_text()) == result
    file.write_text(json.dumps(result, indent=2) + "\n")
    print({k: t for k, t in result.items() if k != "clips"}, flush=True)


if __name__ == "__main__":
    select()
