"""Aggregate host test results without publishing clips or transcripts."""
from sources import DATA, ROOT, LANGS
import json, math, collections, re, unicodedata, hashlib
from jiwer import wer,cer

def lines(name):return (DATA/name).read_text().splitlines()
def tsv(name):return [s.split('\t') for s in lines(name+'.tsv')]
def rate(x,n):
    if not n:return None
    p=x/n
    z=1.96
    c=(p+z*z/(2*n))/(1+z*z/n)
    d=z*math.sqrt((p*(1-p)+z*z/(4*n))/n)/(1+z*z/n)
    return [round(v,4) for v in (p,max(0,c-d),min(1,c+d))]

def metrics(rows):
    out={}
    for k in ('any','warning'):
        tp=fp=tn=fn=0
        for y,label in rows:
            assert label in ('INCONCLUSIVE','REVIEW','WARNING')
            alarm=label!='INCONCLUSIVE' if k=='any' else label=='WARNING'
            if y:
                if alarm:tp+=1
                else:fn+=1
            elif alarm:fp+=1
            else:tn+=1
        n=tp+tn+fp+fn
        out[k]=dict(tp=tp,fp=fp,tn=tn,fn=fn,n=n,recall=rate(tp,tp+fn),precision=rate(tp,tp+fp),
            false_positive_rate=rate(fp,tn+fp),accuracy=rate(tp+tn,n) if (tp+fn)*(tn+fp) else None)
    return out

def speech(row):
    group,file=row[1:3]
    if group in ('fresh','mixed'):return int(file.startswith('risk'))
    return int(group in ('speech','codec') and file!='normal.pcm' and not file.startswith('safe'))
def norm(t):
    return ' '.join(''.join(c if unicodedata.category(c)[0] in 'MLN' else ' ' for c in unicodedata.normalize('NFKC',t.lower()) if unicodedata.category(c)!='Cf').split())
def asr(rows):
    refs=[];hyps=[];en_total=0;en_hits=0
    for row in rows:
        lang=row[1]
        t=json.loads((DATA/'bench'/lang/'reference.json').read_text())[row[2][:-4]]
        ref,hyp=norm(t),norm(row[9])
        if lang=='hi-en':
            tokens=collections.Counter(re.findall('[a-z]+',ref))
            en_total+=sum(tokens.values())
            en_hits+=sum((tokens & collections.Counter(re.findall('[a-z]+',hyp))).values())
        else:
            refs.append(ref);hyps.append(hyp)
    m=dict(quality=dict(collections.Counter(row[8] for row in rows)),p95_ms=sorted(float(r[6]) for r in rows)[math.ceil(.95*len(rows))-1])
    if en_total:m.update(latin_token_hits=en_hits,latin_token_count=en_total)
    if refs:m.update(wer=round(wer(refs,hyps),4),cer=round(cer(refs,hyps),4))
    return m

def collect():
    splits={k:[json.loads(s) for s in lines(k+'.jsonl')] for k in ['train','val','test']}
    for field in ('group','text'):
        seen=set()
        for rows in splits.values():
            ids={r[field] for r in rows}
            assert not seen.intersection(ids)
            seen.update(ids)
    split_info={k:dict(n=len(v),groups=len({r['group'] for r in v}),sources=dict(collections.Counter(r['source'] for r in v))) for k,v in splits.items()}
    test=splits['test'][:]
    for s in (ROOT/'ml/challenge.tsv').read_text().splitlines():
        l,y,t=s.split('\t')
        test.append(dict(lang=l,y=int(y),source='challenge',text=t))
    preds=tsv('eval-text')
    assert len(preds)==len(test)
    txt=collections.defaultdict(list)
    for i,(r,p) in enumerate(zip(test,preds)):
        assert str(i)==p[0]
        for j,name in [(1,'rules'),(2,'final')]:
            cat='challenge' if r['source']=='challenge' else 'test'
            for label in {cat,cat+'/'+r['lang'],cat+'/source-'+r['source']}:
                txt[label+'/'+name].append((r['y'],p[j]))
    host=tsv("host")
    assert len(host)==24
    for y,kind,signal,combined in host:
        txt["messages/local-signals"].append((int(y),signal))
        txt["messages/final"].append((int(y),combined))
        txt["messages/"+kind+"/final"].append((int(y),combined))
    groups=LANGS+['hi-en']
    base={(r[0],r[1]):r[3] for r in tsv('baseline')}
    assert len(base)==174
    def read(name):return tsv('final-eval-'+name)
    packs=[r for k in groups for r in read(k)]
    human=[r for r in packs if r[1] in groups]
    auto=read('all-auto')
    assert len(auto)==len(human)==108
    assert {(r[1],r[2]) for r in human}=={(r[1],r[2]) for r in auto}
    staged=read('auto')
    replacements={r[2]:r for r in packs if r[1]=='speech'}
    assert len(replacements)==7
    domain={'en','hi','bn','kn','ta','te','other_hi','other_english','normal','safe_english','safe_hi'}
    sets={'human':human,'human-auto':auto,'tts-auto':staged,'codec-auto':read('codec'),
          'target-auto':[r for r in staged if r[2][:-4] in domain],
          'target-packs':[replacements.get(r[2],r) for r in staged if r[2][:-4] in domain]}
    codec={r[2]:r for r in read('pack-codec')}
    assert codec.keys()==replacements.keys()
    sets['target-codec-packs']=[codec.get(r[2],r) for r in read('codec') if r[2][:-4] in domain]
    for k in ('fresh','fresh-auto','mixed','mixed-auto'):sets[k]=read(k)
    assert [len(x) for x in sets.values()]==[108,108,21,21,11,11,11,12,12,12,12]
    audio={};decisions=[]
    for k,rows in sets.items():
        a=[(speech(r),r[4]) for r in rows]
        b=[(speech(r),base[(r[1],r[2])]) for r in rows]
        m=[float(r[5]) for r in rows if math.isfinite(float(r[5]))]
        audio[k]=dict(final=metrics(a),v1=metrics(b),acoustic=dict(scored=len(m),flagged=sum(x>=3 for x in m),flag_rate=rate(sum(x>=3 for x in m),len(m))),translation_reviews=sum(r[8]=="TRANSLATION_REVIEW" for r in rows))
        for r,(y,old) in zip(rows,b):
            if r[1] in groups:continue
            decisions.append(dict(run=k,clip=r[2],pack=r[0],expected_request=y,v1=old,final=r[4]))
    for k in ('human','human-auto'):
        rows=sets[k]
        audio[k]['asr']=asr(rows)
        audio[k]['by_language']={}
        for l in groups:
            part=[r for r in rows if r[1]==l]
            assert len(part)==12
            audio[k]['by_language'][l]=dict(**asr(part),**metrics([(0,r[4]) for r in part]))
    payload=dict(genuine_calls=0,release_validated=False,rate_format=['estimate','Wilson95_low','Wilson95_high'],
        splits=split_info,text={k:metrics(v) for k,v in txt.items()},audio=audio,staged_decisions=decisions,
        intent_sha256=hashlib.sha256((ROOT/'detector/src/main/assets/intent.onnx').read_bytes()).hexdigest())
    (ROOT/'reports/evaluation.json').write_text(json.dumps(payload,ensure_ascii=False,indent=2)+'\n')
    print(split_info)
    for k,m in [(k,payload['text'][k]) for k in ['test/rules','test/final','test/source-ysangam/final','challenge/rules','challenge/final']]+[(k+' '+model,v[model]) for k,v in audio.items() for model in ('v1','final')]:
        print(k,[(t['tp'],t['fp'],t['tn'],t['fn'],t['accuracy']) for t in m.values()])
    for k in ('human','human-auto','tts-auto'):print(k,audio[k]['acoustic'],audio[k].get('asr'))
    for l in groups:
        print(l,[(q.get('wer'),q.get('cer'),q.get('latin_token_hits'),q.get('latin_token_count')) for q in [audio[k]['by_language'][l] for k in ('human','human-auto')]])
if __name__=='__main__':collect()
