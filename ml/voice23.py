"""Stage 23: evaluate the AASIST voice-authenticity diagnostic on the pinned
CC BY 4.0 satwc-reddy/indian-language-deepfake-speech dataset.

Important dataset quality finding: the pinned repository contains only fake
(mms_tts/sigvc) WAV files; metadata.csv has no label=0 rows and the sibling
manifest has no real/ or rvc/ files. Real speech controls therefore come from
the existing CC BY 4.0 FLEURS-derived local benchmark clips (different speakers
and content), so these metrics are cross-corpus, not matched real/fake pairs.

Writes only under .local-build/ml/v23 and reports/v23. Does not modify v21/v22.
"""
from pathlib import Path
import argparse, concurrent.futures, csv, hashlib, json, subprocess
import numpy as np
import soundfile as sf
import onnxruntime as ort

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / '.local-build/ml'
PIN = '1fc81c017f89f74cfb399720aff2f7ed8c4c18d8'
REPO = 'satwc-reddy/indian-language-deepfake-speech'
META = DATA / 'indian-language-deepfake-speech.json'
CACHE = DATA / 'v23/dataset/files'
OUT = ROOT / 'reports/v23'
FRAME = 64600
RATE = 16000
THRESHOLD = 3.0
LANGS_REAL = ['hi', 'mr', 'bn', 'ta', 'te', 'gu', 'kn', 'ml']
LANG_TO_CODE = {'telugu': 'te', 'tamil': 'ta', 'malayalam': 'ml', 'konkani': None}


def digest(path_or_text):
    if isinstance(path_or_text, Path):
        return hashlib.sha256(path_or_text.read_bytes()).hexdigest()
    return hashlib.sha256(path_or_text.encode()).hexdigest()


def select_fake(per_group):
    meta = json.loads(META.read_text())
    if meta.get('sha') != PIN:
        raise ValueError('pinned manifest sha changed')
    groups = {}
    for entry in meta['siblings']:
        p = entry['rfilename']
        if not p.endswith('.wav'):
            continue
        parts = p.split('/')
        if len(parts) < 4 or parts[0] != 'data':
            continue
        method, lang = parts[1], parts[2]
        groups.setdefault((method, lang), []).append(entry)
    selected = []
    for (method, lang), entries in sorted(groups.items()):
        ordered = sorted(entries, key=lambda e: digest(f'{PIN}/{e["rfilename"]}'))
        for e in ordered[:per_group]:
            selected.append(dict(path=e['rfilename'], method=method, lang=lang,
                                 sha256=e.get('lfs', {}).get('sha256')))
    return selected, {f'{m}/{l}': len(v) for (m, l), v in sorted(groups.items())}


def fetch_one(entry):
    target = CACHE / entry['path']
    target.parent.mkdir(parents=True, exist_ok=True)
    expected = entry['sha256']
    if target.exists():
        if expected is None or digest(target) == expected:
            return target
        target.unlink()
    url = f'https://huggingface.co/datasets/{REPO}/resolve/{PIN}/{entry["path"]}'
    subprocess.run(['curl', '-fsSL', '--proto', '=https', '--retry', '3',
                    '--retry-all-errors', '--max-time', '300', url, '-o', str(target)],
                   check=True)
    if expected is not None and digest(target) != expected:
        target.unlink()
        raise ValueError(f'Checksum mismatch {entry["path"]}')
    return target


def audible(x, start, count):
    active = 0
    for i in range(start, start + count - 319, 320):
        chunk = x[i:i + 320]
        if float(np.mean(chunk * chunk)) > 1e-5:
            active += 1
    return active >= 35


def score(session, x):
    """Replicate Detector.analyze acoustic windows (16 kHz mono float32, no padding)."""
    if x.ndim > 1:
        x = x.mean(axis=1)
    x = x.astype(np.float32)
    if len(x) < RATE * 2 or not audible(x, 0, len(x)):
        return None
    margins = []
    for pos in range(0, len(x) - FRAME + 1, FRAME // 2):
        if not audible(x, pos, FRAME):
            continue
        out = session.run(None, {'wav': x[pos:pos + FRAME][None, :]})[0][0]
        margin = float(out[0] - out[1])
        if np.isfinite(margin):
            margins.append(margin)
    if not margins:
        return None
    margins.sort()
    n = len(margins)
    return (margins[(n - 1) // 2] + margins[n // 2]) / 2.0


def load_audio(path, is_pcm=False):
    if is_pcm:
        return np.fromfile(path, dtype='<f4')
    x, sr = sf.read(str(path), dtype='float32', always_2d=False)
    if sr != RATE:
        raise ValueError(f'Unexpected sample rate {sr} for {path}')
    return x


def metrics(y, scores):
    from sklearn.metrics import roc_auc_score, roc_curve
    valid = np.isfinite(scores)
    y_all = np.asarray(y)
    scores = np.asarray(scores)
    y = y_all[valid]
    s = scores[valid]
    out = dict(n=int(len(y_all)), scorable=int(valid.sum()),
               positives=int((y_all == 1).sum()), negatives=int((y_all == 0).sum()))
    if len(y) == 0:
        return out
    flagged = s >= THRESHOLD
    out['threshold'] = THRESHOLD
    out['tp'] = int(((y == 1) & flagged).sum())
    out['fp'] = int(((y == 0) & flagged).sum())
    pos = int((y == 1).sum())
    neg = int((y == 0).sum())
    if pos:
        out['recall'] = round(out['tp'] / pos, 4)
    if neg:
        out['fpr'] = round(out['fp'] / neg, 4)
    if len(set(y.tolist())) < 2:
        return out
    out['auc'] = round(float(roc_auc_score(y, s)), 4)
    fpr, tpr, thr = roc_curve(y, s)
    fnr = 1 - tpr
    idx = int(np.argmin(np.abs(fnr - fpr)))
    out['eer'] = round(float((fpr[idx] + fnr[idx]) / 2), 4)
    out['eer_threshold'] = round(float(thr[idx]), 4)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--per-group', type=int, default=60)
    ap.add_argument('--workers', type=int, default=8)
    args = ap.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    selected, group_totals = select_fake(args.per_group)
    print(f'selected {len(selected)} fake files from {len(group_totals)} groups', flush=True)
    with concurrent.futures.ThreadPoolExecutor(args.workers) as pool:
        paths = list(pool.map(fetch_one, selected))
    print('downloaded/verified', len(paths), flush=True)

    options = ort.SessionOptions()
    options.intra_op_num_threads = 3
    options.inter_op_num_threads = 1
    session = ort.InferenceSession(str(ROOT / 'detector/src/main/assets/aasist.onnx'), options)
    rows = []
    for entry, path in zip(selected, paths):
        x = load_audio(path)
        m = score(session, x)
        rows.append(dict(label=1, source='satwc_reddy', language=entry['lang'],
                         method=entry['method'], clip=entry['path'], samples=len(x),
                         margin=m))
    for lang in LANGS_REAL:
        for path in sorted((DATA / 'bench' / lang).glob('*.pcm')):
            x = load_audio(path, is_pcm=True)
            m = score(session, x)
            rows.append(dict(label=0, source='fleurs_bench', language=lang, method='real',
                             clip=str(path.relative_to(DATA)), samples=len(x), margin=m))
    print('scored', len(rows), 'clips', flush=True)

    fields = ['label', 'source', 'language', 'method', 'clip', 'samples', 'margin']
    with (OUT / 'voice-clips.tsv').open('w', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t')
        w.writeheader()
        for r in rows:
            w.writerow({**r, 'margin': '' if r['margin'] is None else f'{r["margin"]:.6f}'})

    def pick(pred):
        sub = [r for r in rows if pred(r)]
        y = [r['label'] for r in sub]
        s = [np.nan if r['margin'] is None else r['margin'] for r in sub]
        return metrics(y, s)

    all_fake = [r for r in rows if r['label'] == 1]
    all_real = [r for r in rows if r['label'] == 0]
    summary = {
        'dataset': REPO,
        'revision': PIN,
        'license': 'CC-BY-4.0',
        'per_group_requested': args.per_group,
        'dataset_groups': group_totals,
        'dataset_metadata_label_counts': {'0': 0, '1': 22731},
        'dataset_notes': [
            'Pinned manifest has no real (label 0) WAV files and no RVC files, '
            'although metadata.csv lists 701 rvc rows and README mentions real speech.',
            'Real controls are local FLEURS benchmark clips (cross-corpus, different '
            'speakers and content), not matched utterances.',
        ],
        'frame_samples': FRAME,
        'provisional_threshold': THRESHOLD,
        'fake_windows': dict(scorable=sum(r['margin'] is not None for r in all_fake),
                             total=len(all_fake)),
        'real_windows': dict(scorable=sum(r['margin'] is not None for r in all_real),
                             total=len(all_real)),
        'overall': pick(lambda r: True),
        'fake_only': pick(lambda r: r['label'] == 1),
        'real_only': pick(lambda r: r['label'] == 0),
    }
    matched_langs = sorted(set(r['language'] for r in all_fake))
    summary['matched_languages'] = {}
    for lang in matched_langs:
        code = LANG_TO_CODE.get(lang)
        fake = pick(lambda r, l=lang: r['label'] == 1 and r['language'] == l)
        real = pick(lambda r, l=code: l is not None and r['label'] == 0 and r['language'] == l)
        combined = pick(lambda r, l=code, n=lang: (l is not None and r['label'] == 0 and r['language'] == l)
                        or (r['label'] == 1 and r['language'] == n))
        summary['matched_languages'][lang] = {
            'language_code': code,
            'fake': fake,
            'real': real,
            'combined': combined,
        }
    summary['methods'] = {}
    for method in sorted(set(r['method'] for r in all_fake)):
        summary['methods'][method] = {}
        for lang in matched_langs:
            code = LANG_TO_CODE.get(lang)
            fake = pick(lambda r, m=method, l=lang: r['label'] == 1 and r['method'] == m and r['language'] == l)
            real = pick(lambda r, l=code: l is not None and r['label'] == 0 and r['language'] == l)
            summary['methods'][method][lang] = {'fake': fake, 'real': real}
        summary['methods'][method]['fake_vs_all_real'] = pick(
            lambda r, m=method: (r['label'] == 1 and r['method'] == m) or r['label'] == 0)
    (OUT / 'voice.json').write_text(json.dumps(summary, indent=2) + '\n')
    print(json.dumps(summary['overall'], indent=2))
    print('matched', json.dumps(summary['matched_languages'], indent=2)[:2500])


if __name__ == '__main__':
    main()
