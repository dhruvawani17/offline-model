"""One model per process. Validation threshold fixed before test inference."""
import hashlib,json,resource,sys,time
from pathlib import Path
import numpy as np
import onnxruntime as ort

root=Path(__file__).resolve().parents[1]
data=root/'.local-build/ml'
work=data/'dhwani/benchmark'
out=root/'reports/roadmap/voice'
out.mkdir(exist_ok=True,parents=True)
models={'aasist':root/'detector/src/main/assets/aasist.onnx','v31':data/'v31/voice.onnx',
        'dhwani':data/'dhwani/best_model.onnx','q4':data/'dhwani/dhwani-q4.onnx'}
name=sys.argv[1]
model=models[name]
dhwani=name in ('dhwani','q4')
length=48000 if dhwani else 64600
def sha(path):
    with path.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def freeze(path,obj):
    text=json.dumps(obj,indent=2,sort_keys=True)+'\n'
    if path.exists():
        if path.read_text()!=text:raise ValueError(f'Frozen data changed: {path}')
    else:path.write_text(text)
def rss():
    return resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/(1048576 if sys.platform=='darwin' else 1024)
lock=work/'lock.json'
rows=json.loads(lock.read_text())
assert len(rows)==len(set(r['key'] for r in rows))==208
pin=dict(model=sha(model),split=sha(lock))
if name=='dhwani':assert pin['model']=='d1c232bf4d7990526804b375c15804c0ee4e9b566478b908c5a57431491b7342'
options=ort.SessionOptions()
options.intra_op_num_threads=2
options.inter_op_num_threads=1
options.enable_cpu_mem_arena=False
options.enable_mem_pattern=False
options.graph_optimization_level=ort.GraphOptimizationLevel.ORT_ENABLE_BASIC
base=rss()
start=time.perf_counter()
session=ort.InferenceSession(str(model),options,providers=['CPUExecutionProvider'])
load_ms=(time.perf_counter()-start)*1000
key=session.get_inputs()[0].name
def score(x):
    if dhwani:x=(x-x.mean())/np.sqrt(x.var()+1e-5)
    y=session.run(None,{key:x[None,:]})[0][0]
    assert np.isfinite(y).all()
    return float(y[1]-y[0] if dhwani else y[0]-y[1])
score(np.random.default_rng(12).standard_normal(length).astype('f')*.05)
def run(split):
    scores=[]
    ms=[]
    for r in rows:
        if r['split']!=split:continue
        p=work/(r['key']+'.pcm')
        assert sha(p)==r['key']
        x=np.fromfile(p,'<i2').astype('f')/32768
        # Same speech gate and start for both architectures.
        if (np.mean(x[:48000].reshape(-1,320)**2,axis=1)>1e-5).sum()<35:
            scores.append((r['group'],None))
            continue
        start=time.perf_counter()
        s=score(x[:length])
        ms.append((time.perf_counter()-start)*1000)
        scores.append((r['group'],s))
        if len(scores)%20==0:print(split,len(scores),flush=True)
    return scores,ms
def stats(scores,t):
    result={}
    for g,s in scores:
        rec=result.setdefault(g,dict(n=0,scored=0,flagged=0))
        rec['n']+=1
        if s is not None:
            rec['scored']+=1
            rec['flagged']+=int(s>=t)
    tn=tp=fp=fn=0
    for g,r in result.items():
        if g.endswith('human'):
            fp+=r['flagged'];tn+=r['scored']-r['flagged']
        else:
            tp+=r['flagged'];fn+=r['scored']-r['flagged']
    return dict(groups=result,tp=tp,tn=tn,fp=fp,fn=fn,accuracy=(tp+tn)/(tp+tn+fp+fn),
                fpr=fp/(fp+tn),recall=tp/(tp+fn))
val,_=run('val')
candidates=[s for _,s in val if s is not None]
candidates.append(float(np.nextafter(max(candidates),np.inf)))
def objective(t):
    a=stats(val,t)
    return (a['fpr']<=.05,a['recall']-a['fpr'],-a['fpr'],t)
threshold=max(candidates,key=objective)
cal=dict(**pin,threshold=threshold,validation=stats(val,threshold))
freeze(out/(name+'-calibration.json'),cal)
print('locked',threshold,flush=True)
test,ms=run('test')
report=dict(**pin,threshold=threshold,test=stats(test,threshold),original=stats(test,3),
            bytes=model.stat().st_size,load_ms=load_ms,peak_mib=rss(),baseline_mib=base,
            p50_ms=float(np.median(ms)),p95_ms=float(np.percentile(ms,95)),runtime=ort.__version__)
(out/(name+'.json')).write_text(json.dumps(report,indent=2,sort_keys=True)+'\n')
print(name,report['test'],report['p50_ms'],report['peak_mib'])
