"""Offline comparison of pruned MuRIL prefixes with trainable attention pooling and distillation."""
import os
os.environ.update(HF_HUB_OFFLINE='1',TOKENIZERS_PARALLELISM='false')
from v21_data import V,R,DATA,read
from transformers import BertModel,BertTokenizerFast
from tokenizers import BertWordPieceTokenizer
import numpy as np,torch,torch.nn as nn,torch.nn.functional as F
import json,collections,time,sys,math,hashlib
from onnxruntime.quantization import quantize_dynamic,QuantType
import onnxruntime as ort
from scipy.optimize import minimize_scalar
torch.set_num_threads(5)
SEED=2117
LEN=48
SPECS={'lite':(0,5200,896),'core':(1,8640,1152),'pro':(6,8200,1152)}
def indices(tokenizer,rows):
    texts=[r['text'] for r in rows]
    return torch.tensor([e.ids for e in tokenizer.encode_batch(texts)],dtype=torch.long)
def tokenizer(path):
    tok=BertWordPieceTokenizer(str(path),lowercase=False,strip_accents=False)
    tok.enable_padding(length=LEN);tok.enable_truncation(max_length=LEN)
    return tok
def head_features(h,mask):
    return (h*mask.unsqueeze(-1)).sum(1)/mask.sum(1,keepdim=True).clamp(min=1)
def fit_teacher(base,rows,n,y):
    tok=tokenizer(DATA/'teacher/vocab.txt')
    ids=indices(tok,rows)
    with torch.no_grad():
        parts=[]
        for i,b in enumerate(ids.split(64)):
            length=int(b.ne(0).sum(1).max())
            x=b[:,:length];m=x.ne(0).long()
            h=base(input_ids=x,attention_mask=m).last_hidden_state
            parts.append(head_features(h,m))
            if i%20==0: print('teacher batch',i,flush=True)
    z=torch.cat(parts)
    z=(z-z[:n].mean(0))/z[:n].std(0).clamp(min=.001)
    teacher=nn.Sequential(nn.Linear(768,192),nn.GELU(),nn.Dropout(.25),nn.Linear(192,1))
    opt=torch.optim.AdamW(teacher.parameters(),lr=.001)
    best=math.inf
    for epoch in range(9):
        teacher.train()
        for b in torch.randperm(n).split(96):
            loss=F.binary_cross_entropy_with_logits(teacher(z[b]).flatten(),y[b])
            opt.zero_grad();loss.backward();opt.step()
        with torch.no_grad():
            teacher.eval();p=teacher(z).flatten()
            score=F.binary_cross_entropy_with_logits(p[n:],y[n:]).item()
            if score<best:
                best=score;torch.save(p[:n],V/'soft.pt')
    print('teacher validation bce',best,flush=True)
class Encoder(nn.Module):
    def __init__(self,base,keep,depth):
        super().__init__()
        e=base.embeddings
        self.word=nn.Embedding.from_pretrained(e.word_embeddings.weight[keep])
        self.register_buffer('pos',e.position_embeddings.weight[:LEN]+e.token_type_embeddings.weight[:1])
        self.norm=e.LayerNorm
        self.layers=nn.ModuleList(base.encoder.layer[:depth])
    def forward(self,ids):
        h=self.norm(self.word(ids)+self.pos[:ids.size(1)])
        m=(ids==0).float()[:,None,None,:]*-10000.
        for layer in self.layers:h=layer(h,attention_mask=m)[0]
        return h
class Readout(nn.Module):
    def __init__(self,width):
        super().__init__()
        self.norm=nn.LayerNorm(768)
        self.proj=nn.Linear(768,width)
        self.att=nn.Linear(width,1)
        self.drop=nn.Dropout(.22)
        self.out=nn.Linear(width,1)
    def forward(self,h,ids):
        z=F.gelu(self.proj(self.norm(h)))
        a=self.att(z).squeeze(-1)+(ids==0).float()*-10000.
        v=(a.softmax(-1).unsqueeze(-1)*z).sum(1)
        return self.out(self.drop(v)).reshape(-1)
class Model(nn.Module):
    def __init__(self,enc,head):
        super().__init__();self.enc=enc;self.head=head
    def forward(self,ids):return self.head(self.enc(ids),ids)
def session(p):
    o=ort.SessionOptions();o.intra_op_num_threads=2;o.inter_op_num_threads=1
    return ort.InferenceSession(str(p),o,providers=['CPUExecutionProvider'])
def logits(sess,ids):
    return np.array([float(sess.run(None,{'ids':b.numpy()[None,:]})[0].flat[0]) for b in ids])
def train(name,base,rows,n,y,soft):
    torch.manual_seed(SEED)
    depth,size,width=SPECS[name]
    out=V/name;out.mkdir(exist_ok=True)
    vocab=(DATA/'teacher/vocab.txt').read_text().splitlines()
    raw=tokenizer(DATA/'teacher/vocab.txt')
    seen=set(indices(raw,rows[:n]).flatten().tolist()) | set(range(107))
    # Add frequent English and Indic subwords to back off on unknown spelling.
    for i,w in enumerate(vocab):
        if len(seen)>=size:break
        if w.strip('#').isascii() or any(0x600<=ord(c)<=0xdff for c in w):seen.add(i)
    assert len(seen)==size
    keep=sorted(seen)
    (out/'vocab.txt').write_text(''.join(vocab[i]+'\n' for i in keep))
    tok=tokenizer(out/'vocab.txt')
    ids=indices(tok,rows)
    assert ids.max()<size
    enc=Encoder(base,keep,depth).eval().requires_grad_(False)
    # Cache prefix output in memory. Gradients train only the attention readout.
    with torch.no_grad():
        vec=[]
        for batch in ids.split(80):
            length=int(batch.ne(0).sum(1).max())
            vec.append(F.pad(enc(batch[:,:length]),(0,0,0,LEN-length)).half())
        hidden=torch.cat(vec);del vec
    print(name,'cached',flush=True)
    head=Readout(width)
    opt=torch.optim.AdamW(head.parameters(),lr=.0013,weight_decay=.02)
    weights=torch.tensor([.55 if r['source']=='composed' else 1.5 for r in rows])
    best=math.inf;history=[]
    for epoch in range(9):
        head.train()
        for b in torch.randperm(n).split(112):
            limit=int(ids[b].ne(0).sum(1).max())
            a=head(hidden[b,:limit].float(),ids[b,:limit])
            labels=F.binary_cross_entropy_with_logits(a,y[b],reduction='none')
            distill=F.binary_cross_entropy_with_logits(a/2,(soft[b]/2).sigmoid(),reduction='none')
            loss=((.8*labels+.8*distill)*weights[b]).mean()
            opt.zero_grad();loss.backward();nn.utils.clip_grad_norm_(head.parameters(),1.);opt.step()
        with torch.no_grad():
            head.eval()
            pred=torch.cat([head(hidden[b].float(),ids[b]) for b in torch.arange(n,len(rows)).split(128)])
            score=F.binary_cross_entropy_with_logits(pred,y[n:]).item()
            history.append(round(score,6))
            if score<best:
                best=score;torch.save(head.state_dict(),out/'head.pt')
    del hidden
    head.load_state_dict(torch.load(out/'head.pt',weights_only=True))
    full=Model(enc,head).eval()
    fp=out/'float.onnx';quant=out/'model.onnx'
    torch.onnx.export(full,ids[:1],str(fp),input_names=['ids'],output_names=['logit'],opset_version=17,dynamo=False)
    quantize_dynamic(str(fp),str(quant),op_types_to_quantize=['MatMul','Gather','Gemm'],weight_type=QuantType.QInt8)
    truth=y[n:].numpy()
    val=logits(session(quant),ids[n:])
    ref=logits(session(fp),ids[n:])
    t=float(minimize_scalar(lambda t:np.logaddexp(0,(1-2*truth)*val/t).mean(),bounds=(.6,6),method='bounded').x)
    meta=dict(model=name,depth=depth,vocab=size,width=width,trainable=sum(z.numel() for z in head.parameters()),epochs=history,
             bytes=quant.stat().st_size,fp32_bytes=fp.stat().st_size,temperature=t,validation_agreement=float(((val>0)==(ref>0)).mean()),
             sha256=hashlib.sha256(quant.read_bytes()).hexdigest())
    print(meta,flush=True)
    (out/'model.json').write_text(json.dumps(meta,indent=2)+'\n')
    (R/(name+'.json')).write_text(json.dumps(meta,indent=2)+'\n')
if __name__=='__main__':
    torch.manual_seed(SEED)
    rows=read('train');n=len(rows);rows+=read('val')
    y=torch.tensor([r['y'] for r in rows],dtype=torch.float32)
    base=BertModel.from_pretrained(str(DATA/'teacher'),add_pooling_layer=False,local_files_only=True,
                weights_only=True,attn_implementation='eager').eval().requires_grad_(False)
    if '--resume' not in sys.argv:fit_teacher(base,rows,n,y)
    soft=torch.load(V/'soft.pt',weights_only=True)
    for name in SPECS:
        if '--resume' in sys.argv and (V/name/'model.json').exists():continue
        train(name,base,rows,n,y,soft)
