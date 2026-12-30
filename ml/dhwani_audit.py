"""Generate reference margins on reused voice regression clips. No downloads."""
import hashlib
from pathlib import Path
import numpy as np
import onnxruntime as ort

base = Path(__file__).resolve().parents[1]/'.local-build/ml'
folder = base/'dhwani'
model = folder/'best_model.onnx'
with model.open('rb') as f:
    assert hashlib.file_digest(f,'sha256').hexdigest() == 'd1c232bf4d7990526804b375c15804c0ee4e9b566478b908c5a57431491b7342'
opt = ort.SessionOptions()
opt.intra_op_num_threads = 2
opt.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_BASIC
session = ort.InferenceSession(str(model), opt, providers=['CPUExecutionProvider'])
assert session.get_inputs()[0].type == 'tensor(float)'
assert session.get_outputs()[0].shape == [1,2]
print('Metadata keys',list(session.get_modelmeta().custom_metadata_map))
with (folder/'reference.tsv').open('w') as out:
    for group in ['hi','mix','maya','natural','elevenlabs','f5-tts','fish-speech','xtts-v1','xtts-v2','your-tts']:
        margins = []
        for i,path in enumerate(sorted((base/'v31/test').glob(group+'_*.pcm'))[:8 if group in ('hi','mix','maya') else 3]):
            start = 24000*(i%2)
            y = np.fromfile(path,dtype='<i2')[start:start+48000].astype(np.float32)/32768
            active = (np.mean(y.reshape(-1,320)**2,axis=1)>1e-5).sum()
            if active<35:
                print(path.name,start,'NaN',sep='\t',file=out)
                continue
            y = (y-np.mean(y))/np.sqrt(np.var(y)+1e-5)
            logits = session.run(None,{'input':y.reshape(1,48000)})[0][0].astype('float64')
            probs = np.exp(logits)/np.exp(logits).sum()
            margin = logits[1]-logits[0]
            np.testing.assert_allclose(probs[1],1/(1+np.exp(-margin)),atol=1e-12)
            print(path.name,start,margin,sep='\t',file=out)
            margins.append(margin)
        a = np.array(margins)
        print(group,len(a),int((a>0).sum()),int((a>=3).sum()),flush=True)
