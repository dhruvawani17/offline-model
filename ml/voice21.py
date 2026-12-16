"""Generator transfer stress test. Research diagnostics only, never an identity decision."""
from sources import DATA, ROOT, LANGS
from v21_data import R,V,digest
from report import rate
import numpy as np, torch, torch.nn as nn, soundfile as sf
from scipy.signal import resample_poly
import json, audioop, io, tarfile, ctypes as C, espeakng_loader as es, onnxruntime as ort
from pathlib import Path
torch.set_num_threads(4); torch.manual_seed(246)
FRAME=64600
lib=C.CDLL(es.get_library_path())
sr=lib.espeak_Initialize(2,0,es.get_data_path().encode(),0)
assert sr>0
blocks=[]
@C.CFUNCTYPE(C.c_int,C.POINTER(C.c_short),C.c_int,C.c_void_p)
def receive(w,n,events):
    if w and n:blocks.append(np.ctypeslib.as_array(w,shape=(n,)).copy())
    return 0
lib.espeak_SetSynthCallback(receive)
def render(lang,s):
    blocks.clear()
    if lib.espeak_SetVoiceByName(lang.encode()):raise ValueError(lang)
    b=s.encode()
    if lib.espeak_Synth(b,len(b)+1,0,1,0,1,None,None):raise ValueError(lang)
    return resample_poly(np.concatenate(blocks).astype('f')/32768,16000,sr).clip(-1,1)
def pairs(lang):
    src=DATA/'fleurs/data'/(lang+'_in')
    refs=json.loads((DATA/'bench'/lang/'reference.json').read_text())
    ids=set()
    rows=[t.split('\t') for t in (src/'dev.tsv').read_text().splitlines()]
    for r in rows:
        if r[1][:-4] in refs:ids.add(r[0])
    available={}
    for r in sorted(rows,key=lambda r:digest('v21-'+r[1])):
        if r[0] not in ids and 6*16000<=int(r[-2])<=12*16000:
            available.setdefault(r[0],r)
    chosen={r[1]:(r[3],'fit' if i<32 else 'validation') for i,r in enumerate(list(available.values())[:40])}
    assert len(chosen)==40
    with tarfile.open(src/'audio/dev.tar.gz','r|gz') as tar:
        for item in tar:
            n=Path(item.name).name
            if item.isfile() and n in chosen:
                b=tar.extractfile(item).read()
                x,rate=sf.read(io.BytesIO(b),dtype='float32')
                assert rate==16000 and x.ndim==1
                text,split=chosen[n]
                yield split,x,render(lang,text)
    for key,text in refs.items():
        yield 'test',np.fromfile(DATA/'bench'/lang/(key+'.pcm'),dtype='<f4'),render(lang,text)
def codec(x):
    down=(resample_poly(x,1,2).clip(-1,1)*32767).astype('<i2')
    up=np.frombuffer(audioop.ulaw2lin(audioop.lin2ulaw(down.tobytes(),2),2),dtype='<i2').astype('f')/32768
    return resample_poly(up,2,1).clip(-1,1)
def sample(x):
    x=torch.as_tensor(x[:FRAME].copy()).float()
    x=x/x.square().mean().sqrt().clamp(min=1e-5)
    z=torch.stft(x,512,160,400,torch.hann_window(400),center=False,return_complex=True).abs()[1:]
    # 64 log bands and 100 40-ms timesteps.
    return torch.nn.functional.avg_pool2d((z[:,:400]+.001).log()[None],(4,4))[0]
def net():
    return nn.Sequential(nn.Conv1d(64,40,5,padding=2),nn.BatchNorm1d(40),nn.GELU(),
        nn.Conv1d(40,32,3,padding=1),nn.BatchNorm1d(32),nn.GELU(),nn.AdaptiveAvgPool1d(1),
        nn.Flatten(),nn.Linear(32,1))
def summarize(y,p):
    y=np.array(y);p=np.array(p);valid=np.isfinite(p);yes=p>=.5
    a=int((yes & (y==0)).sum());b=int((yes & (y==1)).sum())
    return dict(n=len(y),scored=int(valid.sum()),false_flags=a,human=int((y==0).sum()),caught=b,synthetic=int((y==1).sum()),
                human_fpr=rate(a,int(((y==0)&valid).sum())),recall_including_short=rate(b,int((y==1).sum())))
def run():
    rows=[]
    def add(group,lang,y,x):
        x=x.clip(-1,1)
        if len(x)<FRAME:
            if group not in ['fit','validation']:rows.append((group,lang,y,None,None))
        else:rows.append((group,lang,y,sample(x),x[:FRAME].copy() if group not in ('fit','validation') else None))
    for lang in LANGS:
        for g,h,s in pairs(lang):
            if g in ('fit','validation') and min(len(h),len(s))<FRAME:continue
            for cls,x in enumerate([h,s]):
                add(g,lang,cls,x)
                if g=='fit':add(g,lang,cls,codec(x))
                if g=='test':add('codec',lang,cls,codec(x))
        print('rendered',lang,len(rows),flush=True)
    for group in ('mixed','fresh'):
        for f in sorted((DATA/group).glob('*.pcm')):
            x=np.fromfile(f,dtype='<f4')
            add('unseen','hi-en',1,x);add('unseen_codec','hi-en',1,codec(x))
    for f in sorted((DATA/'bench/hi-en').glob('*.pcm')):
        x=np.fromfile(f,dtype='<f4')
        add('unseen','hi-en',0,x);add('unseen_codec','hi-en',0,codec(x))
    for f in sorted((DATA.parent/'speech').glob('*.pcm')):
        if f.stem in ['hi','other_hi','safe_hi','ta','te','bn','kn']:
            add('unseen','indic',1,np.fromfile(f,dtype='<f4'))
    def tensor(k):
        rs=[r for r in rows if r[0]==k]
        return torch.stack([r[3] for r in rs]),torch.tensor([r[2] for r in rs],dtype=torch.float)
    fit,y=tensor('fit');val,t=tensor('validation')
    model=net();opt=torch.optim.AdamW(model.parameters(),lr=.003)
    best=1e9
    for epoch in range(16):
        model.train()
        for b in torch.randperm(len(y)).split(48):
            loss=nn.functional.binary_cross_entropy_with_logits(model(fit[b]).flatten(),y[b])
            opt.zero_grad();loss.backward();opt.step()
        model.eval()
        with torch.no_grad():
            v=nn.functional.binary_cross_entropy_with_logits(model(val).flatten(),t).item()
            if v<best:
                best=v;torch.save(model.state_dict(),V/'voice.pt')
    model.load_state_dict(torch.load(V/'voice.pt',weights_only=True));model.eval()
    torch.onnx.export(model,fit[:1],str(V/'voice.onnx'),input_names=['features'],opset_version=17,dynamo=False)
    options=ort.SessionOptions();options.intra_op_num_threads=3;options.inter_op_num_threads=1
    old=ort.InferenceSession(str(ROOT/'detector/src/main/assets/aasist.onnx'),options)
    new=ort.InferenceSession(str(V/'voice.onnx'),options)
    result={'train_including_codec':len(y),'validation':len(t),'bytes':(V/'voice.onnx').stat().st_size}
    for split in ('unseen','unseen_codec','test','codec'):
        labels=[];baseline=[];pred=[];langs=[]
        for group,lang,cls,z,x in rows:
            if group!=split:continue
            labels.append(cls);langs.append(lang)
            if x is None:
                baseline.append(np.nan);pred.append(np.nan);continue
            a=old.run(None,{'wav':x[None,:]})[0][0]
            baseline.append(float(a[0]-a[1]>=3))
            pred.append(float(new.run(None,{'features':z.numpy()[None]})[0][0,0]>=0))
        result[split]={'cnn':summarize(labels,pred),'aasist':summarize(labels,baseline)}
        print(split,result[split],flush=True)
        for lang in sorted(set(langs)):
            take=np.array(langs)==lang
            result[split][lang]={'cnn':summarize(np.array(labels)[take],np.array(pred)[take]),
                                 'aasist':summarize(np.array(labels)[take],np.array(baseline)[take])}
        (R/'voice.json').write_text(json.dumps(result,indent=2)+'\n')
if __name__=='__main__':run()
