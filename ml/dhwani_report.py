"""Verify aggregate counts and render the locked comparison without reading audio."""
import json
from pathlib import Path

out=Path(__file__).resolve().parents[1]/'reports/roadmap/voice'
summary=['# Held-out speech results','',
         'See [method and limitations](README.md). Percentages exclude abstentions. Timings are milliseconds per native window. Memory is peak process RSS in MiB.','',
         '| Model | Threshold | Validation FP | Accuracy | Human FP | TTS detected | p50 | p95 | RSS |',
         '|---|---:|---:|---:|---:|---:|---:|---:|---:|']
groups=['','| Model | Hindi human FP | Hinglish human FP | Hindi TTS detected | Hinglish TTS detected |',
        '|---|---:|---:|---:|---:|']
before=['','## Previous margin of 3 on the same test clips','',
        '| Model | Accuracy | Human FP | TTS detected |','|---|---:|---:|---:|']
def ratio(a,b):
    return f'{a}/{b} ({a/b:.1%})'
def metrics(d):
    return f"{d['accuracy']:.1%} | {ratio(d['fp'],d['fp']+d['tn'])} | {ratio(d['tp'],d['tp']+d['fn'])}"
for name,title in [('dhwani','Dhwani'),('q4','Dhwani INT4'),('aasist','AASIST'),('v31','AASIST v31')]:
    d=json.loads((out/(name+'.json')).read_text())
    c=json.loads((out/(name+'-calibration.json')).read_text())
    assert all(d[k]==c[k] for k in ('split','model','threshold'))
    assert d['split']=='a5c41ca92ca2c2408b272d8a6e2a2b865c1fe787d1143cdbc2f22986ea15b56e'
    v=c['validation']
    assert v['fpr']<=.05
    for s,n in [(v,20),(d['test'],32),(d['original'],32)]:
        assert all(r['n']==n and 0<=r['flagged']<=r['scored']<=n for r in s['groups'].values())
        for kind,positive,negative in [('tts','tp','fn'),('human','fp','tn')]:
            rows=[r for k,r in s['groups'].items() if k.endswith(kind)]
            assert sum(r['flagged'] for r in rows)==s[positive]
            assert sum(r['scored'] for r in rows)==s[positive]+s[negative]
            if n==32:assert all(r['scored']==(32 if kind=='tts' else 30) for r in rows)
    t=d['test']
    summary.append(f"| [{title}]({name}.json) | [{d['threshold']:.5f}]({name}-calibration.json) | {ratio(v['fp'],v['fp']+v['tn'])} | {metrics(t)} | {d['p50_ms']:.1f} | {d['p95_ms']:.1f} | {d['peak_mib']:.1f} |")
    counts=[t['groups'][g] for g in ('hi_human','mix_human','hi_tts','mix_tts')]
    groups.append('| '+title+' | '+' | '.join(ratio(r['flagged'],r['scored']) for r in counts)+' |')
    before.append(f"| {title} | {metrics(d['original'])} |")
summary+=['','Every model scored 124/128 clips. Two Hindi and two Hinglish human clips were gated out.']+groups+before
(out/'comparison.md').write_text('\n'.join(summary)+'\n')
