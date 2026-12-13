"""Compare default Paper simulation to independent per-item expectations."""
from pathlib import Path
from collections import Counter
import csv, yaml
root=Path(__file__).resolve().parents[1]
s=yaml.safe_load((root/'settings.yml').read_text(encoding='utf8'))
rows=list(csv.DictReader((root/'reports/audit.csv').open()))
assert len(rows)==30
with (root/'reports/volume.csv').open('w',newline='') as f:
    out=csv.writer(f)
    out.writerow(['game','stake','size','reward','expected','observed'])
    ratios=[]
    for row in rows:
        k=row['resource']
        L,a,b,u=s['resources'][k]
        game=row['game']
        n=int(row['stake']); count=int(row['games'])
        expected=Counter()
        observed={p.split('=')[0]:int(p.split('=')[1]) for p in row['all_prizes'][1:-1].split('; ')}
        def pool(name,amount):
            weights={m:w for m,w in s['loot'][name].items() if name!='exchange' or m!=k}
            for m,w in weights.items(): expected[m]+=amount*w/sum(weights.values())
        if game=='slot_machine':
            base=.816+.0288*L
            gift=.0044*L
            size=n
        if game=='roulette':
            base=12/13*(1+.00075*L)
            gift=6/13*.00315*L
            size=2*n
        if game=='fortune_wheel':
            base=(6.7+.012*L)/8
            gift=1.65/8
            size=n
            pool('exchange',max(1,.6*n)/8)
        expected[k]+=base*n
        for group,prob in [('common',1-a),('rare',a*(1-b)),('epic',a*b)]:
            pool(group,prob*gift*(1+(size-1)/u))
        assert not observed.keys()-expected.keys()
        for m,v in expected.items():
            out.writerow([game,k,n,m,round(v*count,4),observed.get(m,0)])
        ratios.append((sum(expected[m] for m in s['resources'])/n,game,k,n))
print('Maximum expected returned count of eligible inputs per unit:',max(ratios))
assert max(ratios)[0]<1

