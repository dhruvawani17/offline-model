"""Stage 22 deterministic + Lab replay on the frozen V2.1 text audit rows.
Writes only under reports/v22 and .local-build; never edits reports/v21."""
from pathlib import Path
import csv, json, re, subprocess, sys
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'ml'))
from v21_data import V, R, DATA, read, digest

OUT = ROOT / 'reports/v22'
OUT.mkdir(parents=True, exist_ok=True)

def alt(t):
    for a, b in [('hai','he'),('aapke','apke'),('aapka','apka'),('mein','me'),('turant','turrant'),('liye','lie'),('dijiye','dijie'),('karo','kro'),('bhej','bhejh'),('kijiye','kijie'),('raha','rha'),('otp','o t p'),('paise','pese'),('hoon','hu'),('aapko','apko'),('nahi','nhi')]:
        t = re.sub(r'\b' + a + r'\b', b, t)
    return t

def rows():
    lock = json.load((R/'freeze.json').open())
    for name in ['train','val','test']:
        assert digest((V/(name+'.jsonl')).read_text()) == lock[name]['sha256']
    base = read('test')
    variants = [dict(r, source='spelling', text=alt(r['text'])) for r in base if r['source'] in ('bolewara_hi','legacy') and alt(r['text']) != r['text']]
    return base + variants

def run_java(test):
    # Stage 22 input is written under v22; the v21 working copies are never touched.
    x = json.load((DATA/'independent/data.json').open())['rows']
    inp = DATA/'v22/audit_input.tsv'
    inp.parent.mkdir(parents=True, exist_ok=True)
    with inp.open('w') as out:
        for i, r in enumerate(test):
            t = x[r['row']]['text'] if r['source'].startswith('bolewara_') else r['text']
            print(i, t.replace('\n', ' ').replace('\t', ' '), r['text'], file=out, sep='\t')
    subprocess.run(['bash', str(ROOT/'tools/audit22.sh'), str(inp)], check=True, cwd=ROOT)
    rows22 = []
    for line in (DATA/'v22/java22.tsv').read_text().splitlines():
        f = line.split('\t')
        rows22.append(dict(risk=float(f[1]), level=f[2], enough=f[3]=='true', rules=f[4], benign=f[5]=='true', lab_risk=float(f[6]), lab_level=f[7]))
    return rows22

def stat(y, pred):
    tp = sum(1 for a,b in zip(y,pred) if a==1 and b)
    fp = sum(1 for a,b in zip(y,pred) if a==0 and b)
    pos = sum(y); neg = len(y)-pos
    return dict(n=len(y), pos=pos, neg=neg, alerts=tp+fp, tp=tp, fp=fp,
                recall=round(tp/pos,4) if pos else None,
                specificity=round(1-fp/neg,4) if neg else None,
                accuracy=round((tp + (neg-fp))/len(y),4) if y else None)

def main():
    test = rows()
    new = run_java(test)
    assert len(new) == len(test), (len(new), len(test))
    y = [r['y'] for r in test]
    # V2.1 frozen decisions (same row order)
    old = []
    with (R/'decisions.csv').open() as f:
        for row in csv.DictReader(f):
            old.append(row)
    assert len(old) == len(test), (len(old), len(test))
    for i, (r, o) in enumerate(zip(test, old)):
        assert o['label'] == str(r['y'])
        assert o['set'] == r['source']
    out_rows = []
    for i, (r, o, n) in enumerate(zip(test, old, new)):
        v2_old = o['v2_app'] != 'INCONCLUSIVE'
        v2_new = n['level'] != 'INCONCLUSIVE'
        warn_new = n['level'] == 'WARNING'
        # recreate V21 Lab cascade decision from frozen columns
        old_policy = o['v2_app'] != 'INCONCLUSIVE'
        old_high = o['v2_app'] == 'WARNING'
        old_referred = (o['enough'] == 'false' or (0.15 <= float(o['fp32']) <= 0.85)) and not old_high
        lab_old = old_policy or (old_referred and float(o['char']) >= 0.8)
        lab_new = n['lab_level'] != 'INCONCLUSIVE'
        out_rows.append(dict(
            i=i, group=r['source'], y=r['y'], label=int(r['y']),
            scenario=r['group'][:12], text=r['text'],
            risk=round(n['risk'],6), rules=n['rules'], benign=n['benign'],
            v2_old=o['v2_app'], v2_new=n['level'],
            lab_old='REVIEW' if lab_old else 'INCONCLUSIVE', lab_new=n['lab_level'],
            char=o['char'],
        ))
    # summary by group
    groups = sorted(set(r['source'] for r in test))
    summary = {}
    for g in groups + ['ALL']:
        pick = [i for i,r in enumerate(test) if g == 'ALL' or r['source'] == g]
        yy = [y[i] for i in pick]
        v2o = [old[i]['v2_app'] != 'INCONCLUSIVE' for i in pick]
        v2n = [new[i]['level'] != 'INCONCLUSIVE' for i in pick]
        labo = [out_rows[i]['lab_old'] != 'INCONCLUSIVE' for i in pick]
        labn = [new[i]['lab_level'] != 'INCONCLUSIVE' for i in pick]
        summary[g] = dict(v21_v2=stat(yy,v2o), v22_v2=stat(yy,v2n),
                          v21_lab=stat(yy,labo), v22_lab=stat(yy,labn))
    # changed decisions
    changes = []
    for row in out_rows:
        if (row['v2_old'] != 'INCONCLUSIVE') != (row['v2_new'] != 'INCONCLUSIVE') or \
           (row['lab_old'] != 'INCONCLUSIVE') != (row['lab_new'] != 'INCONCLUSIVE'):
            changes.append(row)
    # write decisions csv (without raw text? include text for audit parity, local only)
    with (OUT/'decisions.csv').open('w', newline='') as f:
        w = csv.writer(f)
        w.writerow(['set','row','label','scenario','text','risk','rules','benign','v2_old','v2_new','lab_old','lab_new','char'])
        for r in out_rows:
            w.writerow([r['group'], r['i'], r['label'], r['scenario'], r['text'], r['risk'], r['rules'],
                        str(r['benign']).lower(), r['v2_old'], r['v2_new'], r['lab_old'], r['lab_new'], r['char']])
    with (OUT/'changes.tsv').open('w') as f:
        for r in changes:
            direction = []
            if (r['v2_old']!='INCONCLUSIVE') != (r['v2_new']!='INCONCLUSIVE'):
                direction.append('v2:'+('ALERT->CLEAR' if r['v2_old']!='INCONCLUSIVE' else 'CLEAR->ALERT'))
            if (r['lab_old']!='INCONCLUSIVE') != (r['lab_new']!='INCONCLUSIVE'):
                direction.append('lab:'+('ALERT->CLEAR' if r['lab_old']!='INCONCLUSIVE' else 'CLEAR->ALERT'))
            print(f"{r['group']}\t{r['label']}\t{','.join(direction)}\tv2old={r['v2_old']}\tv2new={r['v2_new']}\tlabold={r['lab_old']}\tlabnew={r['lab_new']}\trisk={r['risk']}\tbenign={r['benign']}\t{r['text']}", file=f)
    with (OUT/'policy.tsv').open('w') as f:
        f.write('row\tlabel\tv2\tlab\n')
        for r in out_rows:
            f.write(f"{r['i']}\t{r['label']}\t{r['v2_new']}\t{r['lab_new']}\n")
    (OUT/'summary.json').write_text(json.dumps(dict(n=len(test), summary=summary), indent=2)+'\n')
    for g in groups + ['ALL']:
        s = summary[g]
        print(f"{g:14s} n={s['v22_v2']['n']:3d} pos={s['v22_v2']['pos']:3d} neg={s['v22_v2']['neg']:3d} | "
              f"V2 old tp/fp={s['v21_v2']['tp']}/{s['v21_v2']['fp']} new={s['v22_v2']['tp']}/{s['v22_v2']['fp']} acc {s['v21_v2']['accuracy']}->{s['v22_v2']['accuracy']} | "
              f"Lab old tp/fp={s['v21_lab']['tp']}/{s['v21_lab']['fp']} new={s['v22_lab']['tp']}/{s['v22_lab']['fp']} acc {s['v21_lab']['accuracy']}->{s['v22_lab']['accuracy']}")
    print('changes:', len(changes))

if __name__ == '__main__':
    main()
