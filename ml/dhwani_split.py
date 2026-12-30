"""Freeze clip-disjoint controls before looking at model outputs."""
import hashlib,io,json,math,tarfile
from pathlib import Path
import numpy as np
import soundfile as sf
import pyarrow.parquet as pq
from scipy.signal import resample_poly
from collections import Counter

data=Path(__file__).resolve().parents[1]/'.local-build/ml'
work=data/'dhwani/benchmark'
prior=data/'v31'
digest=lambda b:hashlib.sha256(b).hexdigest()
seen=set()
ids=set()
for p in data.rglob('*.pcm'):
    if work in p.parents:continue
    ids.add(p.stem)
    if p.stat().st_size>=96000:
        with p.open('rb') as f:seen.add(digest(f.read(96000)))
ids.update(r['id'] for r in json.loads((data/'v30/selection.json').read_text()).values())
counts=Counter()
rows=[]
def add(split,group,blob,speaker=''):
    x,sr=sf.read(io.BytesIO(blob),dtype='float32')
    if x.ndim!=1:return False
    if sr!=16000:
        g=math.gcd(sr,16000)
        x=resample_poly(x,16000//g,sr//g)
    if len(x)<64600:return False
    x=(np.clip(x[:64600],-1,1)*32767).astype('<i2')
    prefix=digest(x[:48000].tobytes())
    if prefix in seen:return False
    seen.add(prefix)
    key=digest(x.tobytes())
    (work/(key+'.pcm')).write_bytes(x.tobytes())
    rows.append(dict(split=split,group=group,key=key,speaker=speaker))
    counts[split,group]+=1
    return True

for split,n in [('val',20),('test',32)]:
    for f in sorted((work/'tts').glob(split+'-*.aiff')):
        add(split,'mix_tts',f.read_bytes(),'Lekha')
    src=prior/('hi.parquet' if split=='val' else 'hi_test.parquet')
    for batch in pq.ParquetFile(src).iter_batches(batch_size=16,columns=['audio']):
        for r in batch.to_pylist():
            if counts[split,'hi_tts']<n:add(split,'hi_tts',r['audio']['bytes'],'Maya')
        if counts[split,'hi_tts']==n:break

with tarfile.open(prior/'hindi.tar.gz','r|gz') as archive:
    for i,m in enumerate(archive):
        if i<160 or not m.isfile() or Path(m.name).stem in ids:continue
        split='val' if counts['val','hi_human']<20 else 'test'
        add(split,'hi_human',archive.extractfile(m).read())
        if counts['test','hi_human']==32:break

speakers=['656144','791308','921151','508088','521245','598753','847066','628028','834022','656852','610773','957491']
used=Counter()
for batch in pq.ParquetFile(data/'dhwani/mix.parquet').iter_batches(batch_size=16):
    for r in batch.to_pylist():
        sp=str(r['speaker_id'])
        if sp not in speakers or not .15<=r['ratio_english_words']<=.85:continue
        split='val' if sp in speakers[:4] else 'test'
        if used[sp]<(5 if split=='val' else 4) and add(split,'mix_human',r['audio']['bytes'],sp):used[sp]+=1
print(counts,used)
assert len(counts)==8 and all(n==(20 if k[0]=='val' else 32) for k,n in counts.items())
path=work/'lock.json'
content=json.dumps(rows,sort_keys=True)
if path.exists():assert path.read_text()==content
else:path.write_text(content)
print(digest(path.read_bytes()))
