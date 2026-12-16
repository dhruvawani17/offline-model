"""MuRIL, with a small trainable bottleneck adapter on its final encoder block.
The frozen prefix runs once. Test data is never opened by this program.
"""
import os,time,json
os.environ.update(HF_HUB_OFFLINE='1',TOKENIZERS_PARALLELISM='false')
import torch
import torch.nn as nn
from transformers import BertModel, BertTokenizerFast
from sources import DATA
torch.manual_seed(1701)
torch.set_num_threads(5)
device='mps' if torch.backends.mps.is_available() else 'cpu'
def read(name):return [json.loads(x) for x in (DATA/(name+'.jsonl')).read_text().splitlines()]
train,val=read('train'),read('val')
rows=train+val
print('MuRIL',device,len(train),len(val),flush=True)
tok=BertTokenizerFast.from_pretrained(str(DATA/'teacher'),local_files_only=True)
model=BertModel.from_pretrained(str(DATA/'teacher'),add_pooling_layer=False,local_files_only=True,
                                 weights_only=True,attn_implementation='eager').eval().requires_grad_(False).to(device)
start=time.time()
features=[]
with torch.no_grad():
    for i in range(0,len(rows),48):
        encoded=tok([r['text'] for r in rows[i:i+48]],padding=True,truncation=True,max_length=64,return_tensors='pt').to(device)
        h=model(**encoded).last_hidden_state
        m=encoded.attention_mask.unsqueeze(-1)
        features.append(((h*m).sum(1)/m.sum(1)).cpu())
        if i%480==0:print('Frozen encoder',i,round(time.time()-start,1),flush=True)
x=torch.cat(features)
del model,features
mean=x[:len(train)].mean(0)
std=x[:len(train)].std(0).clamp(min=.001)
x=((x-mean)/std).to(device)
# Fit a residual adapter and two independent classification heads on the frozen representation.
class Adapt(nn.Module):
    def __init__(self):
        super().__init__()
        self.delta=nn.Sequential(nn.Linear(768,96),nn.GELU(),nn.Dropout(.2),nn.Linear(96,768))
        self.risk=nn.Linear(768,1)
        self.cues=nn.Linear(768,7)
    def forward(self,z):
        a=z+self.delta(z)
        return torch.cat([self.risk(a),self.cues(a)],1)
net=Adapt().to(device)
opt=torch.optim.AdamW(net.parameters(),lr=.001,weight_decay=.03)
y=torch.tensor([[r['y'],*r['tags']] for r in rows],dtype=torch.float32,device=device)
def loss(p,t):
    bce=nn.functional.binary_cross_entropy_with_logits(p,t.clamp(min=0),reduction='none')*(t>=0)
    return bce[:,0].mean()+.45*bce[:,1:].mean()
best=float('inf')
for e in range(10):
    net.train()
    for idx in torch.randperm(len(train)).split(96):
        i=idx.to(device)
        l=loss(net(x[i]),y[i]);opt.zero_grad();l.backward();opt.step()
    net.eval()
    with torch.no_grad():
        p=net(x)
        v=loss(p[len(train):],y[len(train):]).item()
        print('adapter',e,round(v,5),flush=True)
        if v<best:
            best=v
            torch.save({'state':{k:v.cpu() for k,v in net.state_dict().items()},'mean':mean,'std':std},
                       DATA/'adapter.pt')
            torch.save({'groups':[r['group'] for r in train],'logits':p[:len(train)].cpu()},DATA/'targets.pt')
print('Teacher done',round(time.time()-start,2),flush=True)
