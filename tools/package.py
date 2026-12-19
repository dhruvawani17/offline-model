"""Collect Android outputs and verify that both contain the exact local model files."""
import hashlib
import shutil
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED

from package_abis import verify_phone_abis

root = Path(__file__).resolve().parents[1]
out = root/'out'
out.mkdir(exist_ok=True)
apk = out/'saath-test-arm64.apk'
aar = root/'detector/build/outputs/aar/detector-release.aar'
sdk = out/'saath-sdk.zip'
benchmark = out/'saath-benchmark.apk'
app_debug = root/'app/build/outputs/apk/debug/app-debug.apk'
with ZipFile(app_debug) as check:
    if 'assets/saath21.bin' in check.namelist():
        raise ValueError('Lab build detected. Use tools/package21.py or rebuild without -Psaath21=true.')
for abi in verify_phone_abis(app_debug, root/'vendor/sherpa.aar'):
    print('Verified native runtime libraries for', abi)
shutil.copyfile(root/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk',benchmark)
shutil.copyfile(app_debug,apk)
def digest(stream):
    h=hashlib.sha256()
    for block in iter(lambda: stream.read(1024*1024),b''):
        h.update(block)
    return h.hexdigest()
for bundle in [apk,aar]:
    with ZipFile(bundle) as z:
        for model in (root/'detector/src/main/assets').iterdir():
            with model.open('rb') as a, z.open('assets/'+model.name) as b:
                if digest(a)!=digest(b):
                    raise ValueError('Asset mismatch '+model.name)
        print('Verified bundled assets in',bundle.name)
with ZipFile(sdk,'w',ZIP_STORED) as z:
    z.write(aar,aar.name)
    z.write(root/'vendor/sherpa.aar','sherpa.aar')
    z.write(root/'V2-RESULTS.md','RESULTS.md')
    for name in ['SDK.md','ml/README.md','ml/host-tests.tsv','reports/evaluation.json','reports/model.json','reports/training.json','tools/phone-benchmark.sh','tools/test-clips.sh','app/src/androidTest/java/org/saath/app/OfflineBenchmark.java']:
        z.write(root/name,name)
    for f in sorted((root/'vendor').glob('*LICENSE')):
        z.write(f,'licenses/'+f.name)
    for f in sorted((root/'detector/src/main/java').rglob('*.java')):
        z.write(f,Path('src')/f.relative_to(root/'detector/src/main/java'))
with ZipFile(sdk) as z:
    if z.testzip() is not None:
        raise ValueError('Broken SDK archive')
artifacts=[apk,sdk,benchmark,*sorted((out/'packs').glob('*.saath'))]
weights=root/'.local-build/ml'
if all((weights/f).exists() for f in ('student.pt','adapter.pt','intent-float.onnx','vocab.json')):
    training=out/'saath-training.zip'
    with ZipFile(training,'w',ZIP_STORED) as z:
        for name in ('student.pt','adapter.pt','intent-float.onnx','vocab.json'):
            z.write(weights/name,'weights/'+name)
        for name in ('intent.onnx','intent.tsv','third-party-notices.txt'):
            z.write(root/'detector/src/main/assets'/name,'weights/'+name)
        for directory in ('ml','reports'):
            for f in sorted((root/directory).iterdir()):
                if f.is_file() and f.suffix in {'.py','.tsv','.json','.txt','.md'}:
                    z.write(f,f.relative_to(root))
        z.write(root/'V2-RESULTS.md','RESULTS.md')
    with ZipFile(training) as z:
        if z.testzip() is not None:raise ValueError('Broken training archive')
    artifacts.append(training)
with (out/'SHA256SUMS').open('w') as manifest:
    for f in artifacts:
        with f.open('rb') as stream:
            print(digest(stream),f.relative_to(out),sep='  ',file=manifest)
