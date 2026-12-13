"""Sample the world-facing UVs from the actual resource-pack ZIP."""
import json,zipfile,io,math
from pathlib import Path
from PIL import Image

pack=zipfile.ZipFile(Path(__file__).resolve().parents[1]/'Vanilla-Casino-26.3.zip')
atlas=Image.open(io.BytesIO(pack.read('assets/casino/textures/item/workshop.png')))
def load(key):
    return json.loads(pack.read('assets/casino/models/item/'+key+'.json'))['elements']

# Rotate the cylinder so the winning face normal becomes +Z.
symbols=[(160,96),(192,96),(224,96),(0,128)]
sides=['south','down','north','up']
for i in range(3):
    es=load('slot/reel_'+str(i+1))
    for target in range(4):
        angle=(i-target)*math.pi/2
        k=max(range(4),key=lambda j:math.cos(angle+j*math.pi/2))
        face=es[2*k]['faces'][sides[k]]
        assert tuple(v*16 for v in face['uv'][:2])==symbols[target]
        assert face.get('rotation',0)==(180 if k==2 else 0)

def sample(name,side,point):
    for e in load(name):
        f=e['faces'][side]
        u,v,U,V=[a*16 for a in f['uv']]
        if v<160 or 'rotation' in e:continue
        axis=2 if side=='up' else 1
        x,y=point
        a,b=e['from'],e['to']
        if a[0]<=x<=b[0] and a[axis]<=y<=b[axis]:
            s=(x-a[0])/(b[0]-a[0])
            t=(y-a[axis])/(b[axis]-a[axis])
            if side=='south':t=1-t
            return atlas.getpixel((int(u+(U-u)*s),int(v+(V-v)*t)))
    raise AssertionError((name,point))

for n in range(13):
    a=math.tau*n/13
    r,g,b=sample('roulette/rotor','up',(8+5.12*math.sin(a),8+5.12*math.cos(a)))
    assert (g>r if n==0 else r>150 if n%2 else r<80),n
for n,c in enumerate(['efac19','88a827','11857e','334395','762987','c23982','b22620','e36b11']):
    a=math.tau*n/8
    color=sample('wheel/dial','south',(8+2.7*math.sin(a),8+2.7*math.cos(a)))
    assert max(abs(p-q) for p,q in zip(color,bytes.fromhex(c)))<12,n
print('PASS: 12 reel UVs, 13 ball locations and 8 pointer locations')
