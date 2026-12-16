import json
from sources import DATA,ROOT
test=[json.loads(s) for s in (DATA/'test.jsonl').read_text().splitlines()]
if (ROOT/'ml/challenge.tsv').exists():
    test.extend(dict(text=s.split('\t')[2]) for s in (ROOT/'ml/challenge.tsv').read_text().splitlines())
with (DATA/'text-input.tsv').open('w') as f:
    for i,r in enumerate(test):
        print(i,r['text'],sep='\t',file=f)
