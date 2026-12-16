"""Local defensive training corpus. Never import recordings or application history."""
import csv, hashlib, json, random, re, unicodedata, collections
from pathlib import Path
from sources import DATA, ROOT

R=random.Random(1701)
styles='en hinglish hi mr bn ta te gu kn ml'.split()
cues='payment credentials urgency isolation emergency authority remote'.split()
rows=[]
def normalize(s):
    s=unicodedata.normalize('NFKC',s.lower())
    s=re.sub(r'https?://\S+|www\.\S+|\S+@\S+',' link ',s)
    s=re.sub(r'\d+',' 0 ',s)
    return ' '.join(''.join(ch if unicodedata.category(ch)[0] in 'LMN' else ' ' for ch in s if unicodedata.category(ch)!='Cf').split())

def add(t,y,family,lang,source,labels=None):
    t=normalize(t)
    if len(t)<5:return
    rows.append(dict(text=t,y=y,group=family,lang=lang,source=source,
                     tags=[int(c in labels) for c in cues] if labels is not None else [-1]*len(cues)))
bank=collections.defaultdict(list)
for line in (ROOT/'ml/phrases.tsv').read_text().splitlines():
    if not line or line.startswith('#'):continue
    kind,cue,*items=line.split('|')
    assert len(items)==len(styles),line
    bank[kind].append((cue,items))
# Each aligned combination and its switched variants stay together.
for l,lang in enumerate(styles):
    for a,(topic,prefix) in enumerate(bank['context']+[('other',['']*10)]):
        for kind in ('safe','ask','pay'):
            for b,(cue,action) in enumerate(bank[kind]):
                variants=[(None,['']*10)] if kind!='pay' else bank['press']
                for c,(tag,pressure) in enumerate(variants):
                    family=f'{kind}-{a}-{b}-{c}'
                    labels={cue,tag,topic}
                    for mode in range(1 if not l else 2):
                        q=prefix[l]; t=action[l]; p=pressure[l]
                        if mode:
                            if q and (a+b+c)%2: q=prefix[0]
                            elif p and b%2: p=pressure[0]
                            elif q or p: t=action[0]
                            else:continue
                        pieces=[q,p,t] if tag!='isolation' else [q,t,p]
                        add(' '.join(pieces),int(kind!='safe'),family,lang if not mode else lang+'+en','composed',labels)
        # Explicit negatives for ordinary contact, real urgency and informational alerts.
        if prefix[l]:
            add(prefix[l],0,f'context-{a}',lang,'composed',{topic})
            for b,i in enumerate([3,4,7,8]):
                action=bank['safe'][i][1][l]
                p=bank['press'][b%2][1][l]
                add(' '.join([prefix[l],p,action]),0,f'safe-{a}-{i}-0',lang,'composed',{topic,'urgency'})
    for j,(cue,s) in enumerate(bank['pay']):
        # A routine request on its own is not evidence of impersonation.
        add(s[l],0,f'routine-{j}',lang,'composed',{cue})
# Rotate and remove the small set of boilerplate greetings before splitting.
src=list(csv.DictReader(next((DATA/'calls').glob('*.csv')).open()))
prefix=r"^(?:(?:hello|namaste) (?:ji|sir|ma'am)|ji namaskar|ji haan suniye|madam ek minute|sir ek minute suniye|dhyan se suniye|aap sun rahe hain[?., ]*)\s*"
seen=set()
for r in src:
    s=re.sub(prefix,'',r['text'].lower().strip())
    s=re.sub(r'^.{0,45}?bol raha hoon[.]\s*','',s)
    s=normalize(s)
    if s in seen:continue
    seen.add(s)
    add(s,int(r['label']),'calls-'+s[-38:],'hinglish','ysangam')
# Spam also covers ordinary advertising. Never treat this source's spam as fraud.
# Only de-identified, generic service notices with explicit confirmation or advice enter training.
for r in csv.DictReader(next((DATA/'sms').glob('*.csv')).open()):
    s=r['text'].lower()
    if r['label']!='ham' or len(s)>220 or re.search(r'@|www|https?|\d{5,}|dear [a-z]+ [a-z]+',s): continue
    if not re.search(r'never share|do not share|successfully|credited|received|delivered|confirmed',s):continue
    add(s,0,'sms-'+normalize(s)[:24],'en','carnageiron')
# Union exact overlaps, including cross-source matches. Remove label conflicts.
def digest(s): return hashlib.sha256(s.encode()).hexdigest()
parents={}
def root(x):
    while x!=parents.setdefault(x,x):
        parents[x]=parents[parents[x]]
        x=parents[x]
    return x
unique={}
bad=set()
for row in rows:
    t=row['text']
    if t in unique:
        other=unique[t]
        if other['y']!=row['y']: bad.add(t)
        parents[root(row['group'])]=root(other['group'])
    else: unique[t]=row
kept=[]
for t,r in unique.items():
    if t in bad:continue
    r['group']=digest(root(r['group']))
    rank=int(r['group'][:8],16)%100
    r['split']='train' if rank<70 else 'val' if rank<85 else 'test'
    kept.append(r)
R.shuffle(kept)
for k in ('train','val','test'):
    subset=[r for r in kept if r['split']==k]
    (DATA/(k+'.jsonl')).write_text(''.join(json.dumps(r,ensure_ascii=False)+'\n' for r in subset))
    print(k,len(subset),collections.Counter((r['source'],r['y']) for r in subset))
print('public rows, unique texts, after prefix removal:',len(src),len({r['text'] for r in src}),len(seen))
print('cross-label duplicates dropped',len(bad))
