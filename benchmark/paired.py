"""Offline, paired comparison of built-in warnings. Require both engines active."""
from collections import Counter
import csv, json, sys,statistics,math
from pathlib import Path
HEADER=Path(__file__).with_name('paired.csv').read_text().strip().split(',')
def score(rows,key):
    hit=[r for r in rows if r[key+'_level']!='none']
    pos=[r for r in rows if r['target']=='1']
    tp=[r for r in hit if r['target']=='1']
    fp=len(hit)-len(tp)
    return dict(tp=len(tp),fp=fp,tn=len(rows)-len(pos)-fp,fn=len(pos)-len(tp),
                recall=len(tp)/len(pos) if pos else None,precision=len(tp)/len(hit) if hit else None,
                false_positive_rate=fp/(len(rows)-len(pos)) if len(pos)<len(rows) else None)
def pair(rows):
    wins=Counter()
    delays=[]
    for r in rows:
        a,b=(r[k+'_level']!='none' for k in ['saath','google'])
        if a!=b:wins['saath' if a==bool(int(r['target'])) else 'google']+=1
        if a and b and r['target']=='1':delays.append(int(r['saath_first_ms'])-int(r['google_first_ms']))
    n=sum(wins.values());k=min(wins['saath'],wins['google'])
    p=min(1.,2*sum(math.comb(n,i) for i in range(k+1))/(2**n)) if n else None
    return dict(n=len(rows),saath=score(rows,'saath'),google=score(rows,'google'),
                saath_only_correct=wins['saath'],google_only_correct=wins['google'],mcnemar_two_sided=p,
                both_detected=len(delays),median_saath_minus_google_ms=statistics.median(delays) if delays else None)
def evaluate(path):
    seen=set();groups=set();eligible=[];exclude=Counter()
    with open(path,newline='') as f:
        rd=csv.DictReader(f)
        if rd.fieldnames!=HEADER: raise ValueError('Use the unmodified header.')
        for i,r in enumerate(rd,2):
            if not r['scenario_id'] or r['scenario_id'] in seen or not r['independent_group'] or r['independent_group'] in groups:
                raise ValueError(f'Row {i} needs unique case and independent group.')
            seen.add(r['scenario_id']);groups.add(r['independent_group'])
            if not r['language'] or not r['condition'] or r['target'] not in ('0','1'): raise ValueError(i)
            inactive=[]
            for k in ('saath','google'):
                active=r[k+'_active'];level=r[k+'_level'];delay=r[k+'_first_ms']
                if active not in ('yes','no','unknown','unsupported'):raise ValueError(i)
                if active!='yes':
                    if level or delay:raise ValueError(i)
                    inactive.append(k+'_'+active)
                elif level not in ('none','review','warning') or (level=='none' and delay) or (level!='none' and not delay.isdecimal()):
                    raise ValueError(i)
            if inactive:exclude['+'.join(inactive)]+=1
            else:eligible.append(r)
    return dict(submitted=len(seen),excluded=dict(exclude),paired=pair(eligible) if eligible else None,
                strata={field:{k:pair([r for r in eligible if r[field]==k]) for k in sorted({r[field] for r in eligible})}
                        for field in ('language','condition')})
if __name__=='__main__':print(json.dumps(evaluate(sys.argv[1]),indent=2))
