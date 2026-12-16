"""Pinned public inputs. Only the development machine uses the network."""
import json, subprocess, hashlib, sys, concurrent.futures
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
DATA=ROOT/'.local-build/ml'
LANGS='hi mr bn ta te gu kn ml'.split()
SOURCES={
 'independent':('datasets/bolewara/hinglish-scam-text-dataset','743799229923fc80fd7e9f2c764b5e9bd4ab3c9a',['data.json']),
 'seerie':('datasets/seerror-technologies/seerie-dataset','ad6b5f8f31531377b072ded1103b5cb967725163',['test.jsonl','train.jsonl']),
 'calls':('datasets/ysangam/Indian_Cyber_Scam_PhoneCall_Hinglish_Dataset','8e80dd576610feede6a4c456f95fbd6b8ac13c2c',['India_Cyber_Scam_Hinglish_Dataset.csv']),
 'sms':('datasets/carnageiron/scam-ham-india','3034b86e21ec64e13f374be89742cb8b2bebcbbb',['scam_hum_india.csv']),
 'teacher':('google/muril-base-cased','afd9f36c7923d54e97903922ff1b260d091d202f',['config.json','tokenizer_config.json','vocab.txt','special_tokens_map.json','pytorch_model.bin']),
 'audio':('datasets/dianavdavidson/MUCS-Hinglish','3c66ee127a7b0e0a746d4df1002858567135edc1',['data/test-00000-of-00002.parquet']),
 'fleurs':('datasets/google/fleurs','70bb2e84b976b7e960aa89f1c648e09c59f894dd',[f'data/{lang}_in/{file}' for lang in LANGS for file in ('dev.tsv','audio/dev.tar.gz')]),
 'asr':('parismitaglobalsolutions/indicconformer-sherpa-onnx','9721eb71eea141fae0982cfcdb9dd2e3d4953c4a',['tokens.txt']+[f'{lang}/model.int8.onnx' for lang in LANGS]+['hi-hinglish-swift/'+f for f in ['tokens.txt','decoder.int8.onnx','encoder.int8.onnx']]),
 'spoof':('datasets/satwc-reddy/indian-language-deepfake-speech','1fc81c017f89f74cfb399720aff2f7ed8c4c18d8',[]),
}
def fetch(arg):
    name,path=arg
    repo,rev,_=SOURCES[name]
    target=DATA/name/path
    target.parent.mkdir(exist_ok=True,parents=True)
    temp=target.with_suffix(target.suffix+'.part')
    index=DATA/(repo.split('/')[-1]+'.json')
    if not index.exists():
        kind='' if repo.startswith('datasets/') else 'models/'
        subprocess.run(['curl','-fsSL','--retry','2',f'https://huggingface.co/api/{kind}{repo}/revision/{rev}?blobs=true','-o',str(index)],check=True)
    meta=json.loads(index.read_text())
    if meta['sha']!=rev: raise ValueError(repo)
    entry=next(x for x in meta['siblings'] if x['rfilename']==path)
    if not target.exists():
        subprocess.run(['curl','-fsSL','--proto','=https','--retry','5','--retry-all-errors','-C','-','--max-time','1200',f'https://huggingface.co/{repo}/resolve/{rev}/{path}?download=true','-o',str(temp)],check=True)
    local=target if target.exists() else temp
    if 'lfs' in entry:
        with local.open('rb') as f:
            good=hashlib.file_digest(f,'sha256').hexdigest()==entry['lfs']['sha256']
    else:
        b=local.read_bytes()
        good=hashlib.sha1(f'blob {len(b)}\0'.encode()+b).hexdigest()==entry['blobId']
    if not good: raise ValueError(f'Checksum mismatch {target}')
    if local==temp: temp.replace(target)
    print('Verified',name,path,flush=True)
if __name__=='__main__':
    for src in sys.argv[1:]:
        fetch((src,'README.md'))
        with concurrent.futures.ThreadPoolExecutor(4) as pool:
            list(pool.map(fetch,[(src,f) for f in SOURCES[src][2]]))
