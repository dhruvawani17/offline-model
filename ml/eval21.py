"""Compare local score heads at a fixed midpoint and separately replay the Android policy."""
from v21_data import V,R,ROOT,DATA,read,norm,digest
from capacity21 import SPECS,indices,tokenizer,logits,session
from report import metrics
from sklearn.linear_model import LogisticRegression
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics import brier_score_loss
from scipy.special import expit
import hashlib, numpy as np, json, re, csv,collections,subprocess
from student import ids
assets=ROOT/'detector/src/main/assets'
def writeaudit(test):
    x=json.load((DATA/'independent/data.json').open())['rows']
    with (V/'audit_input.tsv').open('w') as out:
        for i,r in enumerate(test):
            t=x[r['row']]['text'] if r['source'].startswith('bolewara_') else r['text']
            print(i,t.replace('\n',' ').replace('\t',' '),r['text'],file=out,sep='\t')
    subprocess.run(['bash','tools/audit21.sh'],check=True)
    java=[r.split('\t') for r in (V/'java.tsv').read_text().splitlines()]
    assert len(java)==len(test) and all(j[5]=='true' for j in java)
    return java
def nano(test):
    lines=(assets/'intent.tsv').read_text().splitlines()
    temp=float(lines[0].split('\t')[1]);vocab={s:i+2 for i,s in enumerate(lines[1:])}
    pairs=[session(p) for p in [DATA/'intent-float.onnx',assets/'intent.onnx']]
    results=[]
    for r in test:
        words=r['text'].split();assert len(words)<=40,len(words)
        idx=ids(r['text'],vocab)[None]
        z=[float(m.run(None,{'indices':idx})[0][0,0]) for m in pairs]
        results.append([*z,*[float(expit(v/temp)) for v in z],sum('='+w in vocab for w in words),len(words)])
    return np.array(results)
def alt(t):
    for a,b in [('hai','he'),('aapke','apke'),('aapka','apka'),('mein','me'),('turant','turrant'),('liye','lie'),('dijiye','dijie'),('karo','kro'),('bhej','bhejh'),('kijiye','kijie'),('raha','rha'),('otp','o t p'),('paise','pese'),('hoon','hu'),('aapko','apko'),('nahi','nhi')]:
        t=re.sub(r'\b'+a+r'\b',b,t)
    return t
def evaluate():
    lock=json.load((R/'freeze.json').open())
    for name in ['train','val','test']:
        assert digest((V/(name+'.jsonl')).read_text())==lock[name]['sha256']
    rows=read('test')
    variants=[dict(r,source='spelling',text=alt(r['text'])) for r in rows if r['source'] in ('bolewara_hi','legacy') and alt(r['text'])!=r['text']]
    rows+=variants; train=read('train')
    java=writeaudit(rows)
    y=np.array([r['y'] for r in rows])
    info=nano(rows)
    gap=max(abs(float(j[1])-p) for j,p in zip(java,info[:,3]))
    assert gap<.002,gap
    scores={'nano':info[:,3]}
    floating={'nano':info[:,2]}
    data=[r['text'] for r in train]
    v=TfidfVectorizer(analyzer='char_wb',ngram_range=(2,5),min_df=2,sublinear_tf=True)
    clf=LogisticRegression(C=5,max_iter=600,class_weight='balanced').fit(v.fit_transform(data),[r['y'] for r in train])
    scores['char']=clf.predict_proba(v.transform([r['text'] for r in rows]))[:,1]
    assert np.isfinite(clf.coef_).all() and clf.n_iter_.max()<600
    (V/'char.json').write_text(json.dumps(dict(vocabulary={w:int(i) for w,i in v.vocabulary_.items()},idf=v.idf_.tolist(),weight=clf.coef_[0].tolist(),bias=float(clf.intercept_[0]))))
    for name in SPECS:
        folder=V/name
        temp=json.load((folder/'model.json').open())['temperature']
        tok=tokenizer(folder/'vocab.txt'); x=indices(tok,rows)
        floating[name]=expit(logits(session(folder/'float.onnx'),x)/temp)
        scores[name]=expit(logits(session(folder/'model.onnx'),x)/temp)
        with (folder/'parity.tsv').open('w') as f:
            for row,ids_,p in zip(rows,x,scores[name]):
                print(row['text'],' '.join(str(z) for z in ids_.tolist()),p,sep='\t',file=f)
    # Fixed cascade candidate. Only a REVIEW is tested for rescues, never a forced interruption.
    policy=np.array([j[2]!='INCONCLUSIVE' for j in java])
    high=np.array([j[2]=='WARNING' for j in java])
    referred=np.array([(j[3]=='false' or .15<=p<=.85) and not warn for j,p,warn in zip(java,scores['nano'],high)])
    alarms={k:arr>=.5 for k,arr in scores.items()}
    alarms['v2_app']=policy;alarms['v2_high']=high
    for k in ['char',*SPECS]:
        alarms['cascade_'+k]=policy | (referred & (scores[k]>=.8))
    table={}
    groups=[r['source'] for r in rows]
    for key in sorted(set(groups)|{'external'}):
        pick=np.array([g==key or (key=='external' and g.startswith('bolewara_')) for g in groups])
        cohort={}
        for name,pred in alarms.items():
            stat=metrics([(int(a),'REVIEW' if b else 'INCONCLUSIVE') for a,b in zip(y[pick],pred[pick])])['any']
            if name in scores:
                stat['brier']=round(float(brier_score_loss(y[pick],scores[name][pick])),5)
            if name in floating:
                diff=np.abs(floating[name][pick]-scores[name][pick])
                stat.update(fp32_int8_flips=int(((floating[name][pick]>=.5)!=pred[pick]).sum()),
                    fp32_accuracy=round(float(((floating[name][pick]>=.5)==y[pick]).mean()),5),max_delta=round(float(diff.max()),6))
            cohort[name]=stat
        table[key]=cohort
        print(key,int(pick.sum()),{k:round(100*v['accuracy'][0],1) if v['accuracy'] else None for k,v in cohort.items()},flush=True)
    result=dict(normalized_parity_n=len(java),max_java_delta=gap,metrics=table)
    (R/'scores.json').write_text(json.dumps(result,indent=2)+'\n')
    with (R/'decisions.csv').open('w') as f:
        w=csv.writer(f)
        w.writerow(['set','row','label','scenario','known_words','words','fp32_logit','int8_logit','fp32','int8','rules','enough','v2_app','char','lite','core','pro'])
        for i,r in enumerate(rows):
            raw=info[i];j=java[i]
            w.writerow([r['source'],r['row'],r['y'],r['group'][:12],int(raw[4]),int(raw[5]),*np.round(raw[:4],6),
                        j[4],j[3],j[2],*[round(float(scores[k][i]),6) for k in ['char',*SPECS]]])
if __name__=='__main__':evaluate()
