"""Check packaged assets against explicit source files before distribution."""
import hashlib
import os
import subprocess
import sys
import re
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
CORE = 'base-decoder.int8.onnx base-encoder.int8.onnx base-tokens.txt intent.onnx intent.tsv packs.der third-party-notices.txt'
LID = 'lid/LICENSE lid/README.md lid/lid-ecapa-voxlingua107.int8.onnx lid/lid-labels.txt'


def digest(stream):
    h = hashlib.sha256()
    for block in iter(lambda: stream.read(1024*1024), b''):
        h.update(block)
    return h.digest()


def check_runner(tree, lab=False, *, application=False):
    """Read only attributes belonging to the expected aapt2 XML tree nodes."""
    target = 'org.saath.app.lab' if lab else 'org.saath.app'
    android = 'http://schemas.android.com/apk/res/android:'
    expected = {
        ('manifest', 'package'): target+'.test',
        ('instrumentation', android+'name(0x01010003)'): 'org.saath.app.OfflineBenchmark',
        ('instrumentation', android+'targetPackage(0x01010021)'): target,
    }
    required_nodes = [('manifest',2),('instrumentation',6)]
    if application:
        expected = {('manifest','package'):target}
        required_nodes = [('manifest',2)]
    current = None
    nodes = []
    for line in tree.splitlines():
        stripped = line.lstrip()
        indent = len(line)-len(stripped)
        if stripped.startswith('E: '):
            current = stripped[3:].split(' ', 1)[0]
            depth = indent
            if current in ('manifest','instrumentation'):
                nodes.append((current, depth))
        elif current in ('manifest','instrumentation') and stripped.startswith('A: '):
            key, _, value = stripped[3:].partition('=')
            if key == 'package' or key.startswith((android+'name(',android+'targetPackage(')):
                wanted = expected.pop((current,key), None)
                if not wanted or indent != depth+2 or value not in (
                        f'"{wanted}"', f'"{wanted}" (Raw: "{wanted}")'):
                    raise ValueError('Unexpected benchmark manifest attribute')
    if expected or nodes != required_nodes:
        raise ValueError('Missing or ambiguous APK identity')


def build_tool(name):
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    root = Path(sdk) if sdk else Path.home()/'Library/Android/sdk'
    return root/'build-tools/35.0.0'/name


def verified_signer(path):
    """Local debug builds have one signer. Verify the APK before comparing certificates."""
    output = subprocess.check_output(
        [build_tool('apksigner'), 'verify', '--print-certs', path], text=True, timeout=90)
    records = [line.strip() for line in output.splitlines()
               if line.strip().startswith('Signer #') and 'certificate SHA-256 digest:' in line]
    if len(records) != 1:
        raise ValueError('Expected exactly one debug APK signing certificate')
    match = re.fullmatch(r'Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]{64})', records[0])
    if not match:
        raise ValueError('Invalid debug APK certificate digest')
    return match.group(1).lower()


def benchmark_tree(path):
    tool = build_tool('aapt2')
    return subprocess.check_output([tool, 'dump', 'xmltree', path, '--file', 'AndroidManifest.xml'],
                                   text=True, timeout=30)


def verify_benchmark(path, lab=False):
    """Only the standard or lab instrumentation harness may be distributed."""
    with ZipFile(path) as z:
        names = [e.filename for e in z.infolist() if not e.is_dir()]
        allowed = re.compile(r'AndroidManifest\.xml|resources\.arsc|classes(?:[2-9]|[1-9][0-9]+)?\.dex')
        if (len(set(names)) != len(names) or
                not {'AndroidManifest.xml','classes.dex'}.issubset(names) or
                any(not allowed.fullmatch(n) for n in names)):
            raise ValueError('Unexpected benchmark APK contents. Rebuild without fixtures.')
    check_runner(benchmark_tree(path), lab)


def verify_pair(apk, test, lab=False):
    verify_benchmark(test, lab)
    with ZipFile(apk) as z:
        if z.namelist().count('AndroidManifest.xml') != 1:
            raise ValueError('Missing or duplicate app manifest')
    check_runner(benchmark_tree(apk), lab, application=True)
    if verified_signer(apk) != verified_signer(test):
        raise ValueError('App and benchmark APK signing certificates differ')


def verify_assets(path, lab=False, root=ROOT):
    path = Path(path)
    prefix = {'.aab':'base/assets/', '.apk':'assets/', '.aar':'assets/'}[path.suffix]
    expected = {prefix+n:root/'detector/src/main/assets'/n for n in CORE.split()}
    if path.suffix != '.aar':
        expected.update({prefix+n:root/'app/src/main/assets'/n for n in LID.split()})
    if lab and path.suffix == '.apk':
        for n in ('saath21.bin','saath21-notice.txt'):
            expected[prefix+n] = root/'research/assets'/n
    with ZipFile(path) as z:
        names = [e.filename for e in z.infolist() if not e.is_dir() and
                 (e.filename.startswith('assets/') or '/assets/' in e.filename)]
        if len(names) != len(set(names)) or set(names) != set(expected):
            raise ValueError(f'{path.name}: duplicate or unexpected asset inventory, differences {sorted(set(names)^set(expected))}')
        for name, source in expected.items():
            with source.open('rb') as a, z.open(name) as b:
                if digest(a) != digest(b):
                    raise ValueError(f'{path.name}: asset mismatch {name}')


if __name__ == '__main__':
    if not sys.argv[1:]:
        raise SystemExit('Specify APK, AAB or AAR paths')
    for arg in sys.argv[1:]:
        verify_assets(arg)
        print('Verified', Path(arg).name)
