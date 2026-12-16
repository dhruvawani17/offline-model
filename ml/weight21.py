"""Use per-channel INT8 weight storage with FP32 activations if dynamic quantization fails."""
from capacity21 import V,R,read,session,indices,tokenizer,logits
from pathlib import Path
import onnx, json, hashlib, numpy as np, shutil
from onnx import numpy_helper as nh,helper as oh
from scipy.optimize import minimize_scalar
def export():
    dst=V/'pro'
    if not (dst/'dynamic.json').exists():
        for src,name in [('model.onnx','dynamic.onnx'),('model.json','dynamic.json')]:
            shutil.copyfile(dst/src,dst/name)
    shutil.copyfile(dst/'dynamic.json',R/'pro-dynamic.json')
    meta=json.load((dst/'dynamic.json').open())
    assert meta['validation_agreement']<.97
    m=onnx.load(dst/'float.onnx')
    init=[];prefix=[]
    for w in m.graph.initializer:
        if len(w.dims)!=2 or min(w.dims)<100:
            init.append(w);continue
        a=nh.to_array(w);axis=0 if w.name=='enc.word.weight' else 1
        scale=np.maximum(abs(a).max(axis=1-axis),1e-8)/127
        packed=np.rint(a/np.expand_dims(scale,axis=1-axis)).clip(-127,127).astype('int8')
        names=[]
        for suffix,data in [('q',packed),('s',scale),('z',np.zeros_like(scale,dtype='int8'))]:
            names.append(w.name+'_'+suffix);init.append(nh.from_array(data,names[-1]))
        prefix.append(oh.make_node('DequantizeLinear',names,[w.name],axis=axis))
    del m.graph.initializer[:];m.graph.initializer.extend(init)
    for node in reversed(prefix):m.graph.node.insert(0,node)
    onnx.checker.check_model(m)
    out=dst/'candidate.onnx';onnx.save(m,out)
    val=read('val');ids=indices(tokenizer(dst/'vocab.txt'),val)
    truth=np.array([r['y'] for r in val])
    print('checking first 48',flush=True)
    a=session(out);b=session(dst/'float.onnx')
    p=logits(a,ids[:48]);q=logits(b,ids[:48])
    print('agreement',np.mean((p>0)==(q>0)),np.mean((q>0)==truth[:48]),flush=True)
    scores=logits(a,ids);ref=logits(b,ids)
    agreement=float(np.mean((scores>0)==(ref>0)))
    t=float(minimize_scalar(lambda t:np.logaddexp(0,(1-2*truth)*scores/t).mean(),bounds=(.6,6),method='bounded').x)
    meta.update(bytes=out.stat().st_size,temperature=t,validation_agreement=agreement,
            quantization='weight-only per-channel INT8 with FP32 activations',
            sha256=hashlib.sha256(out.read_bytes()).hexdigest())
    print(meta,flush=True)
    if agreement<.97: raise RuntimeError('Weight-only candidate failed')
    out.replace(dst/'model.onnx')
    for f in (dst/'model.json',R/'pro.json'):f.write_text(json.dumps(meta,indent=2)+'\n')
if __name__=='__main__':export()
