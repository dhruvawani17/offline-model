import tempfile
import unittest
import warnings
from pathlib import Path
from zipfile import ZipFile
from package_assets import CORE, LID, verify_assets


class AssetsTest(unittest.TestCase):
    def test_variants(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for ext, lab in [('apk',False),('aab',False),('aar',False),('apk',True)]:
                prefix = 'base/assets/' if ext=='aab' else 'assets/'
                src = {'detector/src/main/assets':CORE}
                if ext!='aar':
                    src['app/src/main/assets'] = LID
                if lab:
                    src['research/assets'] = 'saath21.bin saath21-notice.txt'
                path = root/('sample.'+ext)
                for extra in [None,'aasist.onnx','live/voice.onnx','dhwani/best_model.onnx','intent.tsv']:
                    with ZipFile(path,'w') as z:
                        for folder,names in src.items():
                            for name in names.split():
                                f = root/folder/name
                                f.parent.mkdir(parents=True,exist_ok=True)
                                f.write_bytes(b'fixture')
                                z.write(f,prefix+name)
                        if extra:
                            with warnings.catch_warnings():
                                warnings.simplefilter('ignore',UserWarning)
                                z.writestr(prefix+extra,b'fixture')
                    if extra:
                        with self.assertRaises(ValueError):
                            verify_assets(path,lab,root)
                    else:
                        verify_assets(path,lab,root)
                        (root/'detector/src/main/assets/intent.tsv').write_bytes(b'changed')
                        with self.assertRaises(ValueError):
                            verify_assets(path,lab,root)
