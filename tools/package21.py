"""Package separate debug lab builds. Use only whitelisted model artifacts."""
from pathlib import Path
from zipfile import ZipFile,ZIP_DEFLATED
import hashlib,json,shutil
root=Path(__file__).resolve().parents[1]
out=root/'out/v21';out.mkdir(exist_ok=True,parents=True)
data=root/'.local-build/ml/v21'
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
test=root/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
aar=root/'detector/build/outputs/aar/detector-release.aar'
assets=root/'detector/src/main/assets'
def sha(path):
    with path.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
with ZipFile(apk) as z, ZipFile(aar) as library:
    for asset in assets.iterdir():
        name='assets/'+asset.name
        for bundle in [z,library]:
            with bundle.open(name) as f:
                assert hashlib.file_digest(f,'sha256').hexdigest()==sha(asset)
    for asset in (root/'research/assets').iterdir():
        assert z.read('assets/'+asset.name)==asset.read_bytes()
    assert not any(n.endswith(('.pt','.pem','.pcm','.jsonl','.aiff','.csv','.wav')) for n in z.namelist())
shutil.copyfile(apk,out/'saath-lab-arm64.apk')
shutil.copyfile(test,out/'saath-lab-benchmark.apk')
models=out/'saath-models-21.zip';sdk=out/'saath-lab-sdk.zip'
with ZipFile(models,'w',ZIP_DEFLATED,compresslevel=2) as z:
    for name in ['lite','core','pro']:
        src=data/name
        assert sha(src/'model.onnx')==json.load((src/'model.json').open())['sha256']
        for f in ('model.onnx','vocab.txt','model.json','head.pt'):z.write(src/f,name+'/'+f)
    for f in ['intent.tsv','intent.onnx','third-party-notices.txt']:z.write(assets/f,'nano/'+f)
    for f in ['voice.onnx','asr21.bin']:z.write(data/f,'experimental/'+f)
    for f in (root/'research/assets').iterdir():z.write(f,'lab/'+f.name)
    for f in (root/'ml').iterdir():
        if f.suffix in ('.py','.md','.tsv','.txt'):z.write(f,'ml/'+f.name)
    z.write(root/'vendor/Sherpa-LICENSE','Apache-2.0.txt')
    z.write(root/'V21.md','V21.md')
    for f in (root/'reports/v21').iterdir():
        if f.suffix in ('.csv','.txt','.json','.tsv'):z.write(f,'reports/v21/'+f.name)
with ZipFile(sdk,'w',ZIP_DEFLATED,compresslevel=1) as z:
    z.write(aar,aar.name);z.write(root/'vendor/sherpa.aar','sherpa.aar')
    for f in (root/'vendor').glob('*LICENSE'):z.write(f,'licenses/'+f.name)
    for path in ['SDK.md','V21.md','research/HostDemo.java','tools/phone21.sh','tools/demo21.sh']:
        z.write(root/path,path)
    for folder in ['research','detector/src/main/java','benchmark']:
        for f in (root/folder).rglob('*'):
            if f.is_file() and f.suffix in ('.java','.md','.py','.csv','.bin','.txt') and f.name!='HostDemo.java':
                z.write(f,f.relative_to(root))
for archive in (models,sdk):
    with ZipFile(archive) as z:assert z.testzip() is None
with (out/'SHA256SUMS').open('w') as f:
    for item in [models,sdk,out/'saath-lab-arm64.apk',out/'saath-lab-benchmark.apk']:
        print(sha(item),item.name,sep='  ',file=f)
