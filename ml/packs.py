"""Build signed .saath packs from verified upstream models. Keep the signing key private."""
import subprocess, hashlib, sys, zipfile, json, shutil
from sources import ROOT, DATA, LANGS, fetch
ASSETS=ROOT/'detector/src/main/assets'
KEY=DATA/'local-pack-signing.pem'
OUT=ROOT/'out/packs'
def provision():
    OUT.mkdir(exist_ok=True,parents=True)
    pub=ASSETS/'packs.der'
    if not KEY.exists():
        if pub.exists(): raise RuntimeError('Missing private key. Provision a new signing identity explicitly.')
        subprocess.run(['openssl','genpkey','-algorithm','EC','-pkeyopt','ec_paramgen_curve:P-256','-out',str(KEY)],check=True)
        KEY.chmod(0o600)
    der=subprocess.check_output(['openssl','pkey','-in',str(KEY),'-pubout','-outform','DER'])
    if pub.exists() and pub.read_bytes()!=der: raise RuntimeError('Signing identity mismatch')
    pub.write_bytes(der)
def build(lang):
    assert lang in LANGS+['hi-en']
    dest=DATA/'ready'/lang
    dest.mkdir(parents=True,exist_ok=True)
    mapping={'model.int8.onnx':lang+'/model.int8.onnx','tokens.txt':'tokens.txt'}
    if lang=='hi-en':
        mapping={n:'hi-hinglish-swift/'+n for n in ['encoder.int8.onnx','decoder.int8.onnx','tokens.txt']}
    manifest='saath-1\n'+lang+'\n'
    for name,path in mapping.items():
        if not (DATA/'asr'/path).is_file(): raise FileNotFoundError(path)
        fetch(('asr',path))
        blob=(DATA/'asr'/path).read_bytes()
        # ORT 1.17 rejects an unused ML opset import emitted by the exporter.
        # Remove only when the sole occurrence is that exact top-level import.
        unused=b'B\x0e\n\nai.onnx.ml\x10\x05'
        if blob.count(b'ai.onnx.ml')==1 and unused in blob[-1500:]:
            blob=blob.replace(unused,b'')
        (dest/name).write_bytes(blob)
        manifest+=f'{name} {len(blob)} {hashlib.sha256(blob).hexdigest()}\n'
    sig=subprocess.check_output(['openssl','dgst','-sha256','-sign',str(KEY)],input=manifest.encode())
    assert sum((dest/n).stat().st_size for n in mapping)<=250000000
    with zipfile.ZipFile(OUT/(lang+'.saath'),'w',compression=zipfile.ZIP_STORED) as pack:
        pack.writestr('manifest',manifest)
        pack.writestr('signature',sig)
        for n in mapping:pack.write(dest/n,n)
    print('Pack:',lang,flush=True)
if __name__=='__main__':
    provision()
    for lang in sys.argv[1:] or LANGS+['hi-en']:build(lang)
