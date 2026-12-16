"""Retrain only the auxiliary character detector using development transcriptions as negatives."""
from v21_data import V,DATA,R,ROOT,read,norm
from sources import LANGS
from report import metrics
from sklearn.linear_model import LogisticRegression
from sklearn.feature_extraction.text import TfidfVectorizer
import json, numpy as np,csv,hashlib
from pack21 import export
def adapt():
    train=read('train')
    seen={r['text'] for r in train}
    held={r['text'] for r in read('test')+read('val')}
    extra=[]
    for k in LANGS+['hi-en','all-auto']:
        for line in (DATA/('eval-'+k+'.tsv')).read_text().splitlines():
            row=line.split('\t')
            if row[1] not in LANGS+['hi-en']:continue
            s=norm(row[9])
            if s and s not in seen and s not in held:extra.append(s);seen.add(s)
    x=[r['text'] for r in train]+extra
    y=[r['y'] for r in train]+[0]*len(extra)
    v=TfidfVectorizer(analyzer='char_wb',ngram_range=(2,5),min_df=2,sublinear_tf=True)
    # liblinear avoids the Accelerate BLAS warnings on this Mac.
    model=LogisticRegression(C=5,max_iter=600,class_weight='balanced',solver='liblinear',random_state=2117,
                             intercept_scaling=100,tol=1e-6).fit(v.fit_transform(x),y)
    assert np.isfinite(model.coef_).all() and model.n_iter_.max()<600
    (V/'adapted.json').write_text(json.dumps(dict(vocabulary={w:int(i) for w,i in v.vocabulary_.items()},idf=v.idf_.tolist(),
            weight=model.coef_[0].tolist(),bias=float(model.intercept_[0]))))
    export('adapted.json',V/'asr21.bin')
    tests=list(csv.DictReader((R/'decisions.csv').open()))
    texts=[s.split('\t')[2] for s in (V/'audit_input.tsv').read_text().splitlines()]
    assert len(tests)==len(texts)
    pred=model.predict_proba(v.transform(texts))[:,1]
    results={}
    for i,(r,p) in enumerate(zip(tests,pred)):
        review=r['v2_app']=='INCONCLUSIVE' and (r['enough']=='false' or .15<=float(r['int8'])<=.85) and p>=.8
        label='REVIEW' if review else r['v2_app']
        for group in [r['set']]+(['external'] if r['set'].startswith('bolewara') else []):
            results.setdefault(group,[]).append((int(r['label']),label))
    out=dict(added=len(extra),sha256=hashlib.sha256((V/'asr21.bin').read_bytes()).hexdigest(),
             metrics={k:metrics(p) for k,p in results.items()})
    (R/'asr-adaptation.json').write_text(json.dumps(out,indent=2)+'\n')
    (V/'adapt-parity.tsv').write_text(''.join(f'{t}\t{p}\n' for t,p in zip(texts,pred)))
    print(len(extra),{k:(s['any']['tp'],s['any']['fp'],s['any']['accuracy']) for k,s in out['metrics'].items()})
if __name__=='__main__':adapt()
