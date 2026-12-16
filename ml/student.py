"""Distill the local MuRIL adapter and export a four-layer mobile intent model."""
import sys, json, os, math, time, collections, shutil, hashlib
import torch
import torch.nn as nn
import numpy as np
from sources import ROOT, DATA
from scipy.optimize import minimize_scalar
from scipy.special import expit
import onnxruntime as ort
from onnxruntime.quantization import quantize_dynamic,QuantType
SUPERVISED='--supervised' in sys.argv
ASSETS=DATA/'supervised' if SUPERVISED else ROOT/'detector/src/main/assets'
ASSETS.mkdir(exist_ok=True)
REPORT=ASSETS if SUPERVISED else ROOT/'reports'
REPORT.mkdir(exist_ok=True,parents=True)
N=40
D=80
torch.manual_seed(1701)
torch.set_num_threads(5)
def grams(t):
    # The Java implementation uses the same Unicode character trigrams.
    s='^'+t+'$'
    return ['='+t]+[s[i:i+3] for i in range(len(t))][:8]
def read(k):
    return [json.loads(x) for x in (DATA/(k+'.jsonl')).read_text().splitlines()]
def ids(text,vocab):
    z=np.zeros((N,9),dtype=np.int64)
    for j,t in enumerate(text.split()[-N:]):
        ix=[vocab[g] for g in grams(t) if g in vocab] or [1]
        z[j,:len(ix)]=ix
    return z
class Block(nn.Module):
    def __init__(self):
        super().__init__()
        self.qkv=nn.Linear(D,3*D)
        self.proj=nn.Linear(D,D)
        self.norm1=nn.LayerNorm(D)
        self.norm2=nn.LayerNorm(D)
        self.ff=nn.Sequential(nn.Linear(D,D*2),nn.GELU(),nn.Dropout(.16),nn.Linear(D*2,D))
        self.drop=nn.Dropout(.12)
    def forward(self,x,mask):
        q,k,v=self.qkv(self.norm1(x)).view(-1,N,3,4,D//4).permute(2,0,3,1,4).unbind(0)
        a=(q @ k.transpose(2,3))/math.sqrt(D//4)+mask
        y=(a.softmax(-1) @ v).transpose(1,2).reshape(-1,N,D)
        x=x+self.drop(self.proj(y))
        return x+self.drop(self.ff(self.norm2(x)))
class Student(nn.Module):
    def __init__(self,n):
        super().__init__()
        self.emb=nn.Embedding(n,D,padding_idx=0)
        self.pos=nn.Parameter(torch.randn(1,N,D)*.04)
        self.stack=nn.ModuleList(Block() for _ in range(4))
        self.out=nn.LayerNorm(D)
        self.risk=nn.Linear(D,1)
        self.tags=nn.Linear(D,7)
    def forward(self,indices):
        present=(indices!=0).float()
        count=present.sum(-1,keepdim=True)
        h=self.emb(indices).sum(-2)/count.clamp(min=1).sqrt()+self.pos
        valid=(count>0).float()
        mask=(valid.transpose(1,2).unsqueeze(1)-1)*10000
        for b in self.stack:h=b(h,mask)
        z=(self.out(h)*valid).sum(1)/valid.sum(1).clamp(min=1)
        return torch.cat((self.risk(z),self.tags(z)),dim=1)

def encode(rows,vocab):
    return torch.from_numpy(np.stack([ids(r['text'],vocab) for r in rows])),torch.tensor([[r['y'],*r['tags']] for r in rows],dtype=torch.float32)
def loss(logits,y):
    bce=nn.functional.binary_cross_entropy_with_logits(logits,y.clamp(min=0),reduction='none')*(y>=0)
    return bce[:,0].mean()+bce[:,1:].mean()*.55
def run(net,x):
    net.eval()
    with torch.no_grad():
        return torch.cat([net(b) for b in x.split(64)]).cpu()
def session(path):
    o=ort.SessionOptions();o.intra_op_num_threads=2;o.inter_op_num_threads=1
    return ort.InferenceSession(str(path),o,providers=['CPUExecutionProvider'])
def infer(s,x):
    # Production is batch one. Dynamic quantization depends on the batch's activation range.
    return np.stack([s.run(None,{'indices':a[None]})[0][0] for a in x.numpy()])
def train():
    train,val=read('train'),read('val')
    target={'groups':[r['group'] for r in train],'logits':torch.zeros(len(train),8)} if SUPERVISED else torch.load(DATA/'targets.pt',weights_only=True)
    assert target['groups']==[r['group'] for r in train]
    freq=collections.Counter(g for r in train for t in r['text'].split() for g in grams(t))
    vocab={g:i+2 for i,(g,n) in enumerate(freq.most_common(16000))}
    x,y=encode(train,vocab)
    vx,vy=encode(val,vocab)
    device='mps' if torch.backends.mps.is_available() else 'cpu'
    net=Student(len(vocab)+2).to(device)
    optimizer=torch.optim.AdamW(net.parameters(),lr=.0025,weight_decay=.025)
    soft=target['logits'].to(device)
    x,y,vx=x.to(device),y.to(device),vx.to(device)
    history=[]
    best=1e6
    start=time.time()
    for epoch in range(14):
        net.train()
        for ids_ in torch.randperm(len(train)).split(96):
            ix=ids_.to(device); b=x[ix]; t=y[ix]
            # Unknown speech and recognizer errors must not imply fraud.
            noisy=b.clone()
            noise=(torch.rand(b.shape[:2],device=device)<.07)&(b[:,:,0]!=0)
            unknown=torch.zeros_like(noisy);unknown[:,:,0]=1
            noisy=torch.where(noise.unsqueeze(-1),unknown,noisy)
            p=net(noisy)
            teach=nn.functional.binary_cross_entropy_with_logits(p/2,(soft[ix]/2).sigmoid())
            l=loss(p,t) if SUPERVISED else .80*loss(p,t)+.20*4*teach
            optimizer.zero_grad();l.backward()
            torch.nn.utils.clip_grad_norm_(net.parameters(),1.)
            optimizer.step()
        v=loss(run(net,vx),vy).item()
        history.append({'epoch':epoch+1,'validation_loss':v})
        print('student',device,epoch+1,round(v,5),round(time.time()-start,1),flush=True)
        if v<best:
            best=v
            torch.save({k:v.cpu() for k,v in net.state_dict().items()},DATA/('supervised.pt' if SUPERVISED else 'student.pt'))
    (REPORT/'training.json').write_text(json.dumps(history,indent=2))
    net.cpu().load_state_dict(torch.load(DATA/('supervised.pt' if SUPERVISED else 'student.pt'),weights_only=True))
    net.eval()
    fp=DATA/'intent-float.onnx'
    torch.onnx.export(net,torch.zeros(1,N,9,dtype=torch.long),str(fp),input_names=['indices'],output_names=['scores'],opset_version=17,dynamo=False)
    quant=ASSETS/'intent.onnx'
    quantize_dynamic(str(fp),str(quant),op_types_to_quantize=['MatMul','Gather'],weight_type=QuantType.QInt8,per_channel=False)
    assert quant.stat().st_size<20000000
    vx=vx.cpu()
    ref=run(net,vx).numpy()
    base=infer(session(fp),vx)
    output=infer(session(quant),vx)
    pred=output[:,0]
    delta=np.abs(expit(pred)-expit(ref[:,0]))
    parity={'float_max_abs_logit':float(abs(ref-base).max()),'int8_mean_abs_risk':float(delta.mean()),
            'int8_p99_abs_risk':float(np.quantile(delta,.99)),'int8_agreement':float(((pred>0)==(ref[:,0]>0)).mean())}
    print('parity',parity,flush=True)
    assert parity['float_max_abs_logit']<.001 and parity['int8_agreement']>=.97
    # Fit temperature on validation only. Prefer a conservative threshold for interruptions.
    true=vy[:,0].numpy().astype(bool)
    temperature=float(minimize_scalar(lambda t: np.logaddexp(0,np.where(true,-pred,pred)/t).mean(),bounds=(.75,6),method='bounded').x)
    scores=expit(pred/temperature)
    high=1.01
    for h in np.arange(.90,1,.005):
        alert=scores>=h
        if alert.any() and true[alert].mean()>=.98 and alert[~true].mean()<=.01:
            high=round(float(h),3);break
    low=.45
    meta={'version':'2.0-dev','temperature':temperature,'warning':high,'review':low,'parity':parity,'bytes':quant.stat().st_size}
    (REPORT/'model.json').write_text(json.dumps(meta,indent=2))
    (ASSETS/'intent.tsv').write_text(f"2.0-dev\t{temperature:.9f}\t{high}\t{low}\n"+'\n'.join(vocab)+'\n')
    (DATA/'vocab.json').write_text(json.dumps(vocab))
    # Save local verification vectors, including all script groups.
    with (DATA/'parity.tsv').open('w') as f:
        for i,r in enumerate(val):
            f.write(r['text']+'\t'+str(float(scores[i]))+'\n')
    print('frozen',meta)
if __name__=='__main__': train()
