"""Restore selected Saath checkpoints and optionally download public research inputs."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
PORTABLE = ROOT/'portable'
DATA = ROOT/'.local-build/ml'


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def restore(name, expected, source=None, url=None):
    dest = (DATA/name).resolve()
    dest.relative_to(DATA.resolve())
    if source and digest(source) != expected:
        raise ValueError(f'Checkpoint mismatch: {name}')
    if dest.exists():
        if digest(dest) != expected:
            raise ValueError(f'Preserving different local file: {name}')
        return
    dest.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        path = Path(tmp)/'input'
        if source:
            shutil.copyfile(source, path)
        else:
            subprocess.run(['curl','-fsSL','--proto','=https','--retry','3',url,'-o',str(path)],check=True)
        if digest(path) != expected:
            raise ValueError(f'Unexpected download: {name}')
        dest.hardlink_to(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--research',action='store_true',help='fetch multiple GB of public inputs')
    args = parser.parse_args()
    for line in (PORTABLE/'SHA256SUMS').read_text().splitlines():
        expected,name = line.split('  ',1)
        restore(name,expected,source=PORTABLE/name)
    print('Portable checkpoints verified',flush=True)
    if args.research:
        for name,entry in json.loads((PORTABLE/'public.json').read_text()).items():
            restore(name,entry['sha256'],url=entry['url'])
    def run(*args):
        subprocess.run([sys.executable,*args],cwd=ROOT,check=True)
    run('tools/fetch.py','--vad','--legacy-aasist')
    if args.research:
        run('ml/roadmap.py','--fetch')


if __name__=='__main__':
    main()
