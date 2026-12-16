"""Reproduce V2.1 splits and lock evaluation before fitting. No changes to V2 assets."""
from sources import DATA, ROOT
from pathlib import Path
import re, json, hashlib, csv, unicodedata, collections, random
V=DATA/'v21'
R=ROOT/'reports/v21'
def digest(s):return hashlib.sha256(s.encode()).hexdigest()
def norm(s):
    s=unicodedata.normalize('NFKC',s.lower())
    s=re.sub(r'https?://\S+|www\.\S+|\S+@\S+',' link ',s)
    s=re.sub(r'\d+',' 0 ',s)
    return ' '.join(''.join(ch if unicodedata.category(ch)[0] in 'LMN' else ' ' for ch in s if unicodedata.category(ch)!='Cf').split())
def scenario(s):
    return re.sub('^(?:na )?(?:amazon se bol raha hoon )?', '', norm(s))
def old(split):return [json.loads(x) for x in (DATA/(split+'.jsonl')).read_text().splitlines()]
def read(split):return [json.loads(x) for x in (V/(split+'.jsonl')).read_text().splitlines()]
def item(text,y,source,group=None):
    return dict(text=norm(text),y=int(y),source=source,group=digest(group or scenario(text)))
def build():
    V.mkdir(parents=True,exist_ok=True);R.mkdir(exist_ok=True)
    x=json.load((DATA/'independent/data.json').open())['rows']
    assert len(x)==3787
    # Manual language/domain screen only. Freeze row IDs before any model runs.
    subsets={'bolewara_hi':[55,116,589,612,666,683,894,943,957,1054,1057,1116,1150,1304,1449,1573,1721,1757,1863,1866,1972,2007,2080,2114,2361,2424,2518,2875,2899,2970,2973,3027,3093,3292,3364,3467,3682,3704],
             'bolewara_en':[122,232,497,506,541,678,703,882,949,1016,1446,1607,1653,1702,1775,1814,2046,2190,2215,2266,2275,2382,2445,2611,3116,3336,3459,3631]}
    test=[dict(item(x[i]['text'],x[i]['label'],k),row=i) for k,ids in subsets.items() for i in ids]
    raw=list(csv.DictReader(next((DATA/'calls').glob('*.csv')).open()))
    def conflicts(key):
        by=collections.defaultdict(set)
        for r in raw:by[key(r['text'])].add(r['label'])
        return dict(distinct=len(by),conflicts=sum(len(a)>1 for a in by.values()))
    # Retain only the body for scenario grouping. Collect labels before deduplicating.
    def body(t):
        t=re.sub(r"^(?:hello (?:ji|sir|ma'am)|namaste (?:ji|sir|ma'am)|ji namaskar|ji haan suniye|madam ek minute|sir ek minute suniye|dhyan se suniye|aap sun rahe hain(?: na)?[?., ]*)\s*",'',t.lower())
        t=re.sub(r'^(?:[^.]{1,60}bol raha hoon[.]\s*)+','',t)
        return scenario(t)
    bad=set()
    labels=collections.defaultdict(set)
    for r in raw:labels[body(r['text'])].add(r['label'])
    bad={k for k,v in labels.items() if len(v)>1}
    train=[];val=[];legacy=[]
    for split,rows in [('test',legacy),('val',val),('train',train)]:
        seen=set()
        for i,r in enumerate(old(split)):
            if r['source']=='ysangam':
                q=scenario(r['text'])
                if split=='test':
                    rows.append(dict(item(r['text'],r['y'],'legacy',q),row=i));continue
                if q in seen or q in bad:continue
                seen.add(q);rows.append(item(q,r['y'],'calls'))
            elif split!='test':rows.append(r)
    test.extend(legacy)
    for i,line in enumerate((ROOT/'ml/challenge.tsv').read_text().splitlines()):
        lang,y,t=line.split('\t');test.append(dict(item(t,y,'challenge'),row=i))
    for group in ['fresh','mixed']:
        for line in (DATA/('eval-'+group+'.tsv')).read_text().splitlines():
            f=line.split('\t')
            test.append(dict(item(f[9],f[2].startswith('risk'),group),row=f[2]))
    # Only quoted requests are inputs. The response is used only to weakly label a quote.
    # Reject generic offers without a concrete action, refusals and ambiguous answers.
    candidates={}
    for line in (DATA/'seerie/train.jsonl').open():
        turns=json.loads(line)['conversations']
        q,a=turns[0]['content'],turns[1]['content'].split('\n')[0].lower()
        if not re.search('scam|fraud|phishing|thagi|dhokha|धोखा|ठगी',a) or re.search('not (?:a )?(?:scam|fraud)|nahi hai|नहीं है|refuse|cannot help',a):continue
        for m in re.finditer(r"""(?<!\w)['"“‘]([^'"“”‘’]{24,210})['"”’](?!\w)""",q):
            t=norm(m[1])
            if not re.search(r'\b(?:verify|update|share|send|pay|install|click|transfer|bhej|bhejo|karo|dijiye|batao|bharo|dein|jama|kijiye|kare)\b|करें|भेज|बताओ|जमा|भरें|दो|दीजिए',t):continue
            if not re.search('upi|bank|kyc|otp|pay|pin|account|card|fee|money|charge|deposit|app|advance|link|aadhaar|rupee|paisa|paise|fees|खात|बैंक|पैसे|रुपये|ओटीपी|लिंक|फीस|शुल्क|पिन',t):continue
            if re.search('just send the|bas pehle is upi|बस पहले इस',t):continue
            candidates[t]=' '.join(t.split()[-5:])
    cap=collections.Counter()
    for t in sorted(candidates,key=digest):
        g=candidates[t]
        if cap[g]>=2:continue
        cap[g]+=1
        train.append(item(t,1,'seerie_quote','quote '+g))
        if sum(cap.values())>=450:break
    # English everyday ham. Discard URLs, numeric identifiers, malformed encoding and identifying financial records.
    sms=csv.DictReader(next((DATA/'sms').glob('*.csv')).open())
    safe={norm(r['text']) for r in sms if r['label']=='ham' and re.fullmatch(r"[a-zA-Z0-9 .,?!'-]{22,150}",r['text']) and not re.search(r'\d{4}|http|account|password|www|mail|call me at',r['text'],re.I)}
    train.extend(item(t,0,'ham') for t in sorted(safe,key=digest)[:min(200,sum(cap.values()))])
    for line in (ROOT/'ml/context21.tsv').read_text().splitlines():
        pair,y,t=line.split('\t'); train.append(item(t,y,'contrast','contrast '+pair))
    # Exclude ambiguous groups and normalized collisions, assigning evaluation priority.
    assert len(set(r['text'] for r in test))==len(test)
    external={scenario(r['text']) for r in test}
    assert not external.intersection({scenario(r['text']) for r in old('train')+old('val') if r['source']!='ysangam'})
    held={r['group'] for r in test};seen=set(external)
    def keep(seq):
        kept=[]
        for r in seq:
            t=scenario(r['text'])
            if r['group'] in held or t in seen:continue
            kept.append(r);seen.add(t)
        held.update(r['group'] for r in kept)
        return kept
    val=keep(val);train=keep(train)
    lock=dict(raw_rows=len(raw),raw=conflicts(str),normalized=conflicts(norm),body=conflicts(body))
    for k,b in [('test',test),('train',train),('val',val)]:
        payload=''.join(json.dumps(r,sort_keys=True,ensure_ascii=False)+'\n' for r in b)
        lock[k]=dict(sha256=digest(payload),n=len(b),counts=dict(collections.Counter(r['source']+'_'+str(r['y']) for r in b)))
        file=V/(k+'.jsonl')
        if file.exists() and file.read_text()!=payload:raise RuntimeError('Frozen split changed '+k)
        file.write_text(payload)
    fn=R/'freeze.json'
    if fn.exists() and json.load(fn.open())!=lock:raise RuntimeError('Frozen benchmark changed')
    fn.write_text(json.dumps(lock,indent=2)+'\n');print(lock)
if __name__=='__main__':build()
