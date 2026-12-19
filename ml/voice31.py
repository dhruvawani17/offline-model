"""Fit a small second opinion on frozen AASIST features. No network calls."""
import csv, hashlib, io, json, math, tarfile, os
from collections import Counter
from pathlib import Path
import numpy as np
import onnx
import onnxruntime as ort
import pyarrow.parquet as pq
import soundfile as sf
from scipy.signal import resample_poly
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler

root=Path(__file__).resolve().parents[1]
data=root/'.local-build/ml'
work=data/'v31'
report=root/'reports/v31'
report.mkdir(exist_ok=True,parents=True)
digest=lambda b:hashlib.sha256(b).hexdigest()
frame=64600
N=128000
seen=set()
rows=[]
counts=Counter()


def add(split,kind,blob,label=0,speaker=''):
    x,sr=sf.read(io.BytesIO(blob),dtype='float32')
    if x.ndim==2:x=x.mean(axis=1)
    if sr!=16000:
        g=math.gcd(sr,16000)
        x=resample_poly(x,16000//g,sr//g)
    if len(x)<N:return
    pcm=(x[:N].clip(-1,1)*32767).astype('<i2').tobytes()
    key=digest(pcm)
    if key in seen:return
    seen.add(key)
    path=work/split/(kind+'_'+key[:16]+'.pcm')
    path.parent.mkdir(exist_ok=True)
    path.write_bytes(pcm)
    rows.append(dict(split=split,kind=kind,label=label,speaker=speaker,key=key))
    counts[split,kind]+=1


def prepare():
    previous=json.loads((data/'v30/selection.json').read_text())
    seen.update(v['sha256'] for v in previous.values())
    old={v['id'] for v in previous.values()}
    old.update(p.stem for p in data.rglob('*.pcm') if 'v31' not in p.parts)
    base=data/'fleurs/data/hi_in'
    for split,archive,limit in [('train',base/'audio/dev.tar.gz',50),('test',work/'hindi.tar.gz',32)]:
        with tarfile.open(archive,'r|gz') as a:
            for m in a:
                if m.isfile() and Path(m.name).stem not in old:
                    add(split,'hi',a.extractfile(m).read())
                    if counts[split,'hi']==limit:break
    # Speaker partition locked before scoring. Exclude earlier Saath clip IDs.
    for batch in pq.ParquetFile(data/'audio/data/test-00000-of-00002.parquet').iter_batches(batch_size=16):
        for r in batch.to_pylist():
            if not .15<=r['ratio_english_words']<=.85:continue
            sp=r['speaker_id']
            split='test' if sp in {'318923','408467','388577','137494','124478'} else 'val' if sp in {'478254','323507','347099'} else 'train'
            if counts[split,'mix']>=dict(train=64,val=24,test=32)[split]:continue
            raw=r['audio']['bytes']
            if digest(raw)[:16] not in old:add(split,'mix',raw,speaker=sp)
    for name,split,sha in [('hi','train','f82c0651d099463d4fdbee403e3ebdd525a93049162837693670bfe3582a12ec'),
                           ('hi_test','test','df7af2064922f44a5655702c9091bebe7b2f69f46d7bbbb1c8c0ce3b86b09213')]:
        src=work/(name+'.parquet')
        assert digest(src.read_bytes())==sha
        for batch in pq.ParquetFile(src).iter_batches(batch_size=16):
            for r in batch.to_pylist():
                if counts[split,'maya']<40:add(split,'maya',r['audio']['bytes'],1)
    for split in ['train','val','test']:
        with (work/(split+'.csv')).open() as f:
            labels={r['filename']:int(r['true_target']) for r in csv.DictReader(f)}
        path=work/(split+'.tar')
        # Only complete members from the downloaded byte range. Never unpack paths.
        with tarfile.open(path,'r:') as a:
            for m in a:
                if m.offset_data+m.size>path.stat().st_size:break
                if not m.isfile():continue
                name=Path(m.name).name
                lang,method,_,sp,*_=name.split('_')
                if split=='test' and sp not in ('1','3'):continue
                if split!='test':assert sp not in ('1','3')
                label=labels[name]
                assert label==int(method!='natural')
                limit={'train':24,'val':10,'test':16}[split] if label else 40
                if counts[split,method]<limit:add(split,method,a.extractfile(m).read(),label,lang+sp)
    for split in ('train','val','test'):
        assert {p.name for p in (work/split).glob('*.pcm')}=={r['kind']+'_'+r['key'][:16]+'.pcm' for r in rows if r['split']==split}
    lock=work/'selection.json'
    if lock.exists():assert json.loads(lock.read_text())==rows
    else:lock.write_text(json.dumps(rows,sort_keys=True))
    print(counts,digest(lock.read_bytes()),flush=True)


def features(shard=0,parts=1):
    model=onnx.load(root/'detector/src/main/assets/aasist.onnx')
    assert model.graph.node[-1].input[0]=='/net/Concat_output_0'
    model.graph.output.append(onnx.helper.make_tensor_value_info('/net/Concat_output_0',onnx.TensorProto.FLOAT,[1,160]))
    cfg=ort.SessionOptions()
    cfg.intra_op_num_threads=2
    cfg.enable_cpu_mem_arena=False
    session=ort.InferenceSession(model.SerializeToString(),cfg,providers=['CPUExecutionProvider'])
    cache=work/'features'
    cache.mkdir(exist_ok=True)
    for i in reversed(range(shard,len(rows),parts)):
        r=rows[i]
        dest=cache/(r['key']+'.npy')
        if dest.exists():continue
        pcm=work/r['split']/(r['kind']+'_'+r['key'][:16]+'.pcm')
        x=np.fromfile(pcm,'<i2').astype('f')/32768
        values=[]
        for pos in (0,frame//2):
            s=x[pos:pos+frame]
            if np.sum((s[:64320].reshape(-1,320)**2).mean(1)>1e-5)<35:continue
            logits,emb=session.run(None,{'wav':s[None,:]})
            values.append(np.r_[logits[0,0]-logits[0,1],emb[0]])
        tmp=dest.with_suffix(f'.{os.getpid()}.npy')
        np.save(tmp,np.array(values).reshape(-1,161))
        tmp.replace(dest)
        if i%50==0:print('encoded',i,flush=True)


def load(split):
    records=[r for r in rows if r['split']==split]
    x=[np.load(work/'features'/(r['key']+'.npy')) for r in records]
    assert all(np.isfinite(t).all() for t in x)
    return records,x


def summary(records,x,w,b):
    result={}
    for rec,frames in zip(records,x):
        key=rec['kind']
        row=result.setdefault(key,dict(n=0,scored=0,baseline=0,candidate=0,added=0,removed=0))
        row['n']+=1
        if not len(frames):continue
        row['scored']+=1
        old=bool(frames[:,0].mean()>=3)
        new=bool((frames[:,1:]@w+b).mean()>=3)
        row['baseline']+=old
        row['candidate']+=new
        row['added']+=new and not old
        row['removed']+=old and not new
    return result


def fit():
    train,x=load('train')
    valid,v=load('val')
    X=np.concatenate(x)[:,1:].astype('float64')
    y=np.repeat([r['label'] for r in train],[len(a) for a in x])
    normal=StandardScaler().fit(X)
    classifier=LogisticRegression(C=.05,class_weight='balanced',max_iter=1000,random_state=31)
    classifier.fit(normal.transform(X),y)
    w=classifier.coef_[0]/normal.scale_
    intercept=float(classifier.intercept_[0]-normal.mean_@w)
    # Permit at most one false flag on the validation humans. Balance cutoff
    # between the two highest scores. No test recording determines calibration.
    human=sorted([float((f[:,1:]@w+intercept).mean()) for r,f in zip(valid,v)
                  if r['label']==0 and len(f)],reverse=True)
    threshold=(human[0]+human[1])/2
    b=intercept-threshold+3.0
    w=w.astype('float32')
    b=float(np.float32(b))
    result=dict(selection=digest((work/'selection.json').read_bytes()),weight=w.tolist(),
                bias=b,validation_cutoff=threshold,train_frames=len(y),
                train=summary(train,x,w,b),validation=summary(valid,v,w,b))
    file=report/'head.json'
    if file.exists():assert json.loads(file.read_text())==result
    else:file.write_text(json.dumps(result,indent=2,sort_keys=True)+'\n')
    print('Frozen head',digest(file.read_bytes()),result['validation'])
    export(w,b)


def export(w,b):
    # Fuse standardization and threshold into the final linear layer. Keep
    # the public diagnostic's comparison at 3.0 and its two-logit interface.
    m=onnx.load(root/'.local-build/voice-lite/voice.onnx')
    params={p.name:p for p in m.graph.initializer}
    for name,array in [('net.out_layer.weight',np.stack([w/2,-w/2])),
                       ('net.out_layer.bias',np.array([b/2,-b/2]))]:
        assert list(array.shape)==list(params[name].dims)
        params[name].CopyFrom(onnx.numpy_helper.from_array(array.astype('float32'),name))
    onnx.checker.check_model(m)
    onnx.save(m,work/'voice.onnx')


def evaluate():
    head=report/'head.json'
    frozen=json.loads(head.read_text())
    assert frozen['selection']==digest((work/'selection.json').read_bytes())
    w=np.array(frozen['weight'],dtype='float32')
    b=frozen['bias']
    test,x=load('test')
    result=summary(test,x,w,b)
    for name,row in result.items():print(name,row)
    (report/'test.json').write_text(json.dumps(dict(head=digest(head.read_bytes()),
        model=digest((work/'voice.onnx').read_bytes()),groups=result),indent=2)+'\n')


if __name__=='__main__':
    import sys
    if len(sys.argv)==1:
        prepare()
        features()
    else:
        rows=json.loads((work/'selection.json').read_text())
        {'fit':fit,'test':evaluate}[sys.argv[1]]()
