"""Report nearest training overlap without redistributing any utterances."""
from v21_data import V,R,read,old,scenario
from sklearn.feature_extraction.text import TfidfVectorizer
import numpy as np,json
train=read('train')
test=[r for r in read('test') if r['source'].startswith('bolewara')]
cases={}
for name,data in [('lab',train),('v2',old('train'))]:
    model=TfidfVectorizer(analyzer='char',ngram_range=(3,5))
    x=model.fit_transform([s['text'] for s in data]);y=model.transform([s['text'] for s in test])
    sim=(y@x.T).toarray().max(1)
    cases[name]=dict(max_cosine=float(sim.max()),over_0_8=int((sim>.8).sum()),
        exact=len({r['text'] for r in data}&{r['text'] for r in test}))
for a,b in [('train','val'),('train','test'),('val','test')]:
    cases[a+'_'+b]=dict(common_groups=len({r['group'] for r in read(a)}&{r['group'] for r in read(b)}),
                        same_text=len({scenario(r['text']) for r in read(a)}&{scenario(r['text']) for r in read(b)}))
print(cases)
(R/'overlap.json').write_text(json.dumps(cases,indent=2)+'\n')
