"""Fresh negative control after ASR adaptation. Exclude all earlier prompts and voice-training examples."""
from v21_data import V,DATA,R,digest
from sources import LANGS
import json,io,tarfile,soundfile as sf,pyarrow.parquet as pq
from pathlib import Path
def controls():
    out=V/'control'
    manifest={}
    for lang in LANGS:
        dst=out/lang;dst.mkdir(exist_ok=True,parents=True)
        src=DATA/'fleurs/data'/(lang+'_in')
        previous=json.loads((DATA/'bench'/lang/'reference.json').read_text())
        rows=[l.split('\t') for l in (src/'dev.tsv').read_text().splitlines()]
        exclude={r[0] for r in rows if r[1][:-4] in previous}
        avail={}
        for r in sorted(rows,key=lambda r:digest('v21-'+r[1])):
            if r[0] not in exclude and 6*16000<=int(r[-2])<=12*16000:avail.setdefault(r[0],r)
        chosen={r[1]:r[3] for r in list(avail.values())[40:52]}
        assert len(chosen)==12
        with tarfile.open(src/'audio/dev.tar.gz','r|gz') as tar:
            for item in tar:
                name=Path(item.name).name
                if item.isfile() and name in chosen:
                    x,rate=sf.read(io.BytesIO(tar.extractfile(item).read()),dtype='float32')
                    assert rate==16000 and x.ndim==1
                    x.astype('<f4').tofile(dst/(name[:-4]+'.pcm'))
        assert len(list(dst.glob('*.pcm')))==12
        manifest[lang]=sorted(chosen)
        print(lang,len(chosen),flush=True)
    dst=out/'hi-en';dst.mkdir(exist_ok=True)
    q=pq.ParquetFile(next((DATA/'audio/data').glob('*.parquet')))
    candidates=[]
    import hashlib
    for batch in q.iter_batches(batch_size=64):
        for row in batch.to_pylist():
            if not 0.15<=float(row['ratio_english_words'])<=.85:continue
            b=row['audio']['bytes'];samples,rate=sf.read(io.BytesIO(b),dtype='float32')
            if rate==16000 and 5*rate<=len(samples)<=12*rate and samples.ndim==1:
                candidates.append((hashlib.sha256(b).hexdigest()[:16],samples))
    names=[]
    for key,x in sorted(candidates,key=lambda p:p[0])[24:36]:
        x.astype('<f4').tofile(dst/(key+'.pcm'));names.append(key)
    assert len(names)==12
    manifest['hi-en']=names
    payload=json.dumps(manifest,sort_keys=True)
    (R/'control-input.json').write_text(json.dumps({'sha256':digest(payload),'n':108,'selection':manifest},indent=2)+'\n')
if __name__=='__main__':controls()
