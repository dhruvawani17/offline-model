"""Export the fitted character model as a checked, fixed-order Android table."""
import json,math,struct
from v21_data import V,ROOT
def export(source='char.json',path=ROOT/'research/assets/saath21.bin'):
    d=json.load((V/source).open())
    features=sorted(d['vocabulary'],key=d['vocabulary'].get)
    assert len(features)==len(d['idf'])==len(d['weight'])
    assert all(math.isfinite(f) for f in d['idf']+d['weight']+[d['bias']])
    path.parent.mkdir(parents=True,exist_ok=True)
    with path.open('wb') as stream:
        stream.write(struct.pack('>IId',0x53413231,len(features),d['bias']))
        for key,idf,w in zip(features,d['idf'],d['weight']):
            b=key.encode()
            stream.write(struct.pack('>B',len(b))+b+struct.pack('>ff',idf,w))
    print(path,path.stat().st_size)
if __name__=='__main__': export()
