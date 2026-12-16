"""Extract a deterministic speech-only benchmark. Never label public readings as calls."""
import tarfile, hashlib, sys, io, json, subprocess, pathlib
from sources import DATA,LANGS
OUT=DATA/'bench'
def select(lang):
    out=OUT/lang
    out.mkdir(parents=True,exist_ok=True)
    refs={}
    if lang!='hi-en':
        dr=DATA/'fleurs/data'/(lang+'_in')
        source=dr/'audio/dev.tar.gz'
        if not source.exists():raise FileNotFoundError(source)
        rows=[l.split('\t') for l in (dr/'dev.tsv').read_text().splitlines()]
        items={}
        for row in rows:
            if len(row)>=7 and 5*16000<=int(row[-2])<=12*16000:
                items.setdefault(row[0],row)
        chosen=sorted(items.values(),key=lambda x:hashlib.sha256(x[1].encode()).hexdigest())[:12]
        names={r[1]:r[3] for r in chosen}
        with tarfile.open(source,'r|gz') as tar:
            for f in tar:
                basename=pathlib.Path(f.name).name
                if f.isfile() and basename in names:
                    name=basename[:-4]
                    refs[name]=names[basename]
                    subprocess.run(['ffmpeg','-loglevel','error','-y','-i','pipe:0','-f','f32le','-ac','1','-ar','16000',str(out/(name+'.pcm'))],input=tar.extractfile(f).read(),check=True)
    else:
        import pyarrow.parquet as pq
        import soundfile as sf
        q=pq.ParquetFile(next((DATA/'audio/data').glob('*.parquet')))
        candidates=[]
        for batch in q.iter_batches(batch_size=64):
            for row in batch.to_pylist():
                if not 0.15<=float(row['ratio_english_words'])<=.85:continue
                raw=row['audio']['bytes']
                samples,rate=sf.read(io.BytesIO(raw),dtype='float32')
                if rate==16000 and 5*rate<=len(samples)<=12*rate and samples.ndim==1:
                    candidates.append((hashlib.sha256(raw).hexdigest()[:16],row['transcript'],samples))
        for name,t,x in sorted(candidates)[12:24]:
            refs[name]=t
            x.astype('<f4').tofile(out/(name+'.pcm'))
    if len(refs)!=12:raise ValueError((lang,len(refs)))
    (out/'reference.json').write_text(json.dumps(refs,ensure_ascii=False))
    print(lang,len(refs),flush=True)
if __name__=='__main__':
    for l in sys.argv[1:] or LANGS+['hi-en']: select(l)
