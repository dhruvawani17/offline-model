from paired import evaluate,HEADER
from tempfile import NamedTemporaryFile
def run(rows):
    with NamedTemporaryFile(mode='w+') as f:
        f.write(','.join(HEADER)+'\n'+'\n'.join(rows));f.flush()
        return evaluate(f.name)
records=['a,aa,hi,noise,1,yes,yes,warning,none,5000,','b,bb,mr,clean,0,yes,yes,none,review,,1000',
         'c,cc,hi,clean,1,yes,unsupported,review,,1000,','d,dd,en,clean,1,yes,yes,review,warning,1500,2500']
r=run(records)
assert r['paired']['n']==3 and r['paired']['saath_only_correct']==2
assert r['paired']['median_saath_minus_google_ms']==-1000 and r['paired']['mcnemar_two_sided']==.5
assert r['excluded']=={'google_unsupported':1} and run([])['paired'] is None
for extra in [records[0],'e,ee,en,clean,1,yes,no,warning,none,2000,','e,ee,en,clean,1,yes,yes,warning,none,,']:
    try:run(records+[extra])
    except ValueError:continue
    raise AssertionError('Bad pairing accepted')
print('Pairing, unsupported detection, missing results, delay, exact test and duplicate checks passed')
