"""Add inventory/hand views and a separate ball, leaving artist exports intact."""
from pathlib import Path
import json, zipfile, hashlib
root = Path(__file__).parent
pack = root/'pack'
assets = pack/'assets/casino'

def put(path, obj):
    (assets/path).parent.mkdir(parents=True,exist_ok=True)
    (assets/(path+'.json')).write_text(json.dumps(obj,indent=2)+'\n',encoding='utf8')

for name,source in [('slot_machine','slot'),('roulette','roulette'),('fortune_wheel','wheel')]:
    key='devices/'+name
    def pose(rot, y, scale):
        return dict(rotation=rot, translation=[0,y,0], scale=[scale]*3)
    table=source=='roulette'
    display={'gui':pose([38 if table else 22,-32,0],0 if table else -2.6,.47 if table else .48),
             'ground':pose([0,0,0],2,.24),
             'fixed':pose([0,180,0],0 if table else -3,.5)}
    for side in ['right','left']:
        display['firstperson_'+side+'hand']=pose([12,-32,0],0 if table else -1,.34)
        display['thirdperson_'+side+'hand']=pose([15,180,0],2,.29)
    put('models/item/'+key,dict(parent='casino:item/'+source,display=display))
    put('items/'+key,dict(model=dict(type='minecraft:model',model='casino:item/'+key)))
key='roulette/ball'
# A small ivory cube, centered on its own pivot.
tex=dict(texture='#0',uv=[0,0,16,16])
put('models/item/'+key,dict(textures={'0':'casino:item/ball','particle':'#0'},
    elements=[{'from':[7.4]*3,'to':[8.6]*3,'faces':dict.fromkeys('up down north south west east'.split(),tex)}]))
put('items/'+key,dict(model=dict(type='minecraft:model',model='casino:item/'+key)))
from PIL import Image
Image.new('RGB',(16,16),'#fff4d6').save(assets/'textures/item/ball.png')
archive=root/'Vanilla-Casino-26.3.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for f in sorted(pack.rglob('*')):
        if f.is_file():
            info=zipfile.ZipInfo(f.relative_to(pack).as_posix(),(2026,1,1,0,0,0))
            z.writestr(info,f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
print('resource-pack-sha1='+hashlib.sha1(archive.read_bytes()).hexdigest())

