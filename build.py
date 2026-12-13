"""Vanilla Casino • run with Python 3.11+"""
from pathlib import Path
from PIL import Image,ImageDraw
from math import *
import os,json,base64,uuid,random,zipfile
import numpy as np
os.chdir(Path(__file__).parent)
pack=Path('pack')
assets=pack/'assets/casino'
def save(p,obj):
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
save(pack/'pack.mcmeta',dict(pack=dict(min_format=[97,1],max_format=[97,1],description='Vanilla Casino  •  Java 26.3')))
rng=random.Random(631)
atlas=Image.new('RGB',(256,256))
tiles={}
def tile(name,im):
    x,y=len(tiles)%8*32,len(tiles)//8*32
    assert y<256
    tiles[name]=(x,y,*im.size)
    atlas.paste(im,(x,y))
def rgb(c,d=0):
    return tuple(min(255,max(0,int(c[i:i+2],16)+int(d))) for i in (0,2,4))
for name,c in zip('oak beam trim dark plank iron steel tin gold brass copper red wine coal felt ivory'.split(),
                  '744024 623119 95522a 402117 804523 79716e 484344 b6a899 edaa38 b26b26 bd6040 96251e 621c1c 24191b 39241c edd5af'.split()):
    im=Image.new('RGB',(32,32))
    wood=name in ('oak','beam','trim','dark','plank')
    for j in range(32):
        for i in range(32):
            d=rng.randrange(-7,8)
            if wood:
                d+=(-12,5,0,1)[j%4]+8*sin(i*.75+j*31)
            elif name not in ('coal','felt'):
                d+=5*sin(i*.8+j*.9)+3*cos(i-j*.6)
            im.putpixel((i,j),rgb(c,d))
    tile(name,im)
    if wood:tile(name+'v',im.transpose(Image.Transpose.TRANSPOSE))
def sprite(key,rows,colors):
    im=Image.new('RGB',(len(rows[0]),len(rows)))
    for y,row in enumerate(rows):
        for x,t in enumerate(row): im.putpixel((x,y),rgb(colors[int(t,16)],rng.randint(-4,4)))
    tile(key,im)
sprite('lamp',['011110','152251','123421','124321','152251','011110'],'512813 8e4716 ffad30 fffac6 ffe479 ffda73'.split())
sprite('jewel',['01110','12341','13541','14441','01110'],'27302a 095530 8fffb2 39dd76 11a455 1dca64'.split())
for i in range(1,7):
    im=Image.new('RGB',(9,9),'#ffdfae')
    dr=ImageDraw.Draw(im)
    dr.rectangle((0,0,8,8),outline='#c89966')
    for n in {1:[4],2:[0,8],3:[0,4,8],4:[0,2,6,8],5:[0,2,4,6,8],6:[0,2,3,5,6,8]}[i]:
        x,y=1+3*(n%3),1+3*(n//3)
        dr.rectangle((x,y,x+1,y+1),fill='#48231a')
    tile('die'+str(i),im)
icons=[
['....12.3','....123.','.444444.','45655554','46555554','45555574','.457774.','..4444..'],
['.....88.','....8998','..889aa8','.899aab8','89aaa88.','8abb8...','.888....','........'],
['...cc...','..cdec..','.cdeefc.','.cdeefc.','.ceeffc.','.cefffc.','..cffc..','...cc...'],
['.444444.','.466654.','.4..54..','...454..','..454...','..454...','..454...','..444...']]
for i,rows in enumerate(icons):
    sprite('icon'+str(i),['0000000000']+['0'+s.replace('.','0')+'0' for s in rows]+['0000000000'],
       'ffe9c6 592816 9e471e 438f2b 931b11 df2b12 ff8564 b51c10 a75611 fffbad ffd428 e89108 095734 a0ffd1 29dd73 0da552'.split())
for name,n in [('rainbow',24),('track',32)]:
    im=Image.new('RGB',(n,n))
    for y in range(n):
        for x in range(n):
            u,v=x+.5-n/2,y+.5-n/2
            r=hypot(u,v)
            a=atan2(u,-v)/tau%1
            if name=='rainbow':
                c='efac19 88a827 11857e 334395 762987 c23982 b22620 e36b11'.split()[int((a*8+.5)%8)]
                d=-max(0,r-9)*9
            else:
                k=int((a*25-9.5)%25)
                c='492718' if r<8 else 'e6b874' if r<9 or r>=14 else '268243' if k==0 else 'be3924' if k%2 else '2c2020'
                d=12 if 11<r<12 else 0
            im.putpixel((x,y),rgb(c,d+rng.randrange(-7,8)))
    tile(name,im)
tex=assets/'textures/item/workshop.png'
tex.parent.mkdir(exist_ok=True,parents=True)
from faces import mark
mark(atlas,tiles)
atlas.save(tex)
atlas.crop((tiles['lamp'][0],tiles['lamp'][1],tiles['lamp'][0]+6,tiles['lamp'][1]+6)).resize((96,96),0).save(pack/'pack.png')
dirs=dict(south=(0,1),north=(0,1),east=(2,1),west=(2,1),up=(0,2),down=(0,2))
def part(key,p=(8,8,8)):
    global group
    group=key
    parts[key]=(p,[])
def box(x,y,z,X,Y,Z,m,rot=None,**faces):
    dims=X-x,Y-y,Z-z
    assert min(dims)>0
    e={'from':[x,y,z],'to':[X,Y,Z],'faces':{}}
    if rot:
        axis,angle,origin=rot
        e['rotation']=dict(axis=axis,angle=angle,origin=list(origin))
    for side,(a,b) in dirs.items():
        t=faces.get(side,m)
        if t==None:continue
        if isinstance(t,tuple):t,xx,yy,w,h=t
        else:
            xx=yy=0
            if tiles[t][2:]==(32,32) and t!='track':
                w,h=dims[a],dims[b]
                xx,yy=rng.randint(0,int(32-w)),rng.randint(0,int(32-h))
            else:w,h=tiles[t][2:]
        u,v=tiles[t][:2]
        e['faces'][side]=dict(uv=[q/16 for q in (u+xx,v+yy,u+xx+w,v+yy+h)],texture='#0')
    parts[group][1].append(e)
def lamp(x,y,z,w=3):
    box(x,y,z,x+w,y+w,z+.35,'dark',south='lamp')
def base(y,h,z=14):
    box(0,y,2,16,y+1,z,'oak')
    box(2,y+1,2,14,h-1,z-.5,'beam')
    for x in [0,14]:
        box(x,y+1,2,x+2,h-1,z,'beamv')
        box(x-.1,h-2,1.9,x+2.1,h-.9,z+.1,'copper')
    box(-.2,h-1,1.8,16.2,h,z+.2,'trim')
    for x in [2.5,10.5]:lamp(x,y+1.5,z-.5)
    box(6,y+.75,z-.5,10,h-.4,z+.25,'gold')
    box(6.4,y+1.15,z+.25,9.6,h-.35,z+.35,'red')
    box(6.75,y+.25,z-.45,9.25,y+1.15,z+.3,'brass')
    box(7.1,y+.58,z+.3,8.9,y+1.2,z+.4,'red')
    box(3,y+1.35,1.8,13,h-1.3,2,'dark')
    box(3.4,y+1.65,1.7,12.6,h-1.6,1.8,'plank')
    box(7.5,h-3,1.5,8.5,h-2,1.7,'brass')

def slot():
    part('body')
    for x in [.5,12.5]:
        for z in [1.5,11.5]:box(x,0,z,x+3,2,z+3,'iron')
    box(0,2,1,16,3,15,'oak')
    box(1.5,3,1.5,14.5,10,11,'steel')
    for x in [0,14.5]:
        for z in [1,13.5]:box(x,3,z,x+1.5,10,z+1.5,'beamv')
        box(x+.12,3,2.5,x+1.38,10,13.5,'iron')
        box(x-.05,9,13.4,x+1.55,10.06,15.1,'brass')
    for x in [1.5,11]:
        box(x,3,11,x+3.5,10,14.5,'iron')
        box(x+.7,5,14.5,x+2.8,7.1,14.8,'dark',south='jewel')
    box(5,7,11,11,10,14.5,'iron')
    box(5,3,11,11,7,11.2,'coal')
    box(5.25,3,11.2,10.75,3.55,15.35,'steel')
    for x in [4.5,10.75]:box(x,3,14.51,x+.75,7.2,15.36,'tin')
    box(4.5,7.2,14.5,11.5,7.9,15.4,'tin')
    box(-.15,10,.85,16.15,11.5,12,'plank')
    box(-.15,10,12,6.5,11.5,15.6,'plank')
    box(9.5,10,12,16.15,11.5,15.6,'plank')
    box(6.5,10,14,9.5,11.5,15.6,'plank')
    box(6.5,10,12,9.5,10.1,14,'coal')
    for z in [11.55,14]:box(6,11.5,z,10,11.72,z+.45,'tin')
    for x in [6,9.5]:box(x,11.5,12,x+.5,11.72,14,'iron')
    box(2,11.5,1.2,14,23,4,'dark')
    box(2,12.5,1,14,22,1.2,'iron')
    for y in [14,15.5,17]:box(5,y,.8,11,y+.55,1,'steel')
    for x in [0,14]:
        box(x,11.5,1,x+2,23,3,'beamv')
        box(x+.2,11.5,3,x+1.8,23,9.5,'iron')
        box(x,11.5,9.5,x+2,23,11,'oakv')
        box(x+.3,12,11,x+1.7,22,11.45,'steel')
        for y in [12,21]:box(x+.15,y,11.45,x+1.85,y+1,11.65,'tin')
    box(2,11.5,4,14,13,11,'oak')
    box(2,21.5,4,14,23,11,'iron')
    for x in [2,5.9,9.9,13.8]:box(x,13,4,x+.2,21.5,10.6,'dark')
    box(-.15,23,.85,16.15,24.5,11.3,'plank')
    box(.65,24.5,1.6,15.35,26,10.6,'iron')
    for x in [1,11]:
        box(x,24.5,10.6,x+4,26.5,11.4,'oak',south='oak')
        box(x+1.15,24.65,11.4,x+2.85,26.35,11.56,'dark',south='jewel')
    box(5.5,24.5,10.65,10.5,28.5,11.55,'beam')
    box(5.5,26,2,10.5,28.5,10.65,'oak')
    box(5,28.5,1.75,11,29.5,11.85,'trim')
    part('light',(8,26.5,11.7))
    lamp(6.25,24.75,11.55,3.5)
    part('mount')
    box(15.8,14,5,16.6,18,9,'steel')
    box(16.6,15,6,17.4,17,8,'tin')
    p=(18,16,7)
    part('lever',p)
    box(17.4,15.2,6.2,18.6,16.8,7.8,'brass')
    box(17.55,16,6.55,18.45,22.2,7.45,'trimv',('x',-45,p))
    box(17,22.2,6,19,24.2,8,'tin',('x',-45,p))
    for i in range(3):
        x=4+4*i
        p=(x,17.25,7.3)
        part('reel_'+str(i+1),p)
        # Eight tangent faces around the X axle.
        r=3.12
        h=r*tan(pi/8)
        for k in range(8):
            angle=k%2*45
            side=['south','down','north','up'][k//2]
            a,b=17.25,7.3
            lo,hi={'south':((-h,r-.32),(h,r)),'north':((-h,-r),(h,-r+.32)),
                   'up':((r-.32,-h),(r,h)),'down':((-r,-h),( -r+.32,h))}[side]
            t='icon'+str((i+k//2)%4) if k%2==0 else 'ivory'
            box(x-1.74,a+lo[0],b+lo[1],x+1.74,a+hi[0],b+hi[1],'dark',
                ('x',angle,p) if angle else None,**{side:t},east=None,west=None)
            if side=="north":parts[group][1][-1]["faces"][side]["rotation"]=180
        box(x-1.65,15.3,5.35,x+1.65,19.2,9.25,'coal')

def disc(r,d,depth,vertical,material,pattern=None):
    # Merge equal-width scan lines into cuboids.
    widths=[round(sqrt(r*r-(j+.5-r)**2)) for j in range(2*r)]
    start=0
    while start<2*r:
        w=widths[start]
        end=start+1
        while end<2*r and widths[end]==w:end+=1
        scale=6
        patch={} if not pattern else {('south' if vertical else 'up'):(pattern,scale*(r-w),scale*start,2*scale*w,scale*(end-start))}
        if vertical:box(8-w,16+r-end,d,8+w,16+r-start,d+depth,material,**patch)
        else:box(8-w,d,8-r+start,8+w,d+depth,8-r+end,material,**patch)
        start=end
def roulette():
    part('body')
    box(-3,0,-3,19,1,19,'beam')
    box(-2.6,.96,-2.6,18.6,6.94,18.6,'oakv')
    for x in [-3,15]:
        for z in [-3,15]:
            box(x,1,z,x+4,7,z+4,'beamv')
            box(x-.1,6,z-.1,x+4.1,7.2,z+4.1,'trim')
            box(x+.5,1.8,z-.11,x+3.5,4.8,z+4.11,'dark',south='lamp',north='lamp')
    for x in [-2.9,18.6]:
        box(x,1.6,3,x+.3,5.6,13,'dark')
        for z in [4.4,8.35]:box(x-.08,2,z,x+.38,5.3,z+3.3,'beam',east='lamp',west='lamp')
    box(-3.2,7.2,-3.2,19.2,8.3,19.2,'plank')
    box(-2.6,6.94,-2.6,18.6,7.24,18.6,'beam')
    for z in [-3.6,18.61]:
        box(2,1.5,z,14,8.32,z+.99,'gold')
        box(2.6,1.45,z-.05,13.4,8.34,z+1.04,'red')
        box(4.5,.7,z,11.5,1.45,z+.98,'brass')
    box(6.45,3.2,19.7,9.55,6.3,22.8,'ivory',south='die5',east='die3',up='die1',down='die6',west='die4',north='die2')
    part('rotor',(8,8.7,8))
    disc(10,8.3,.65,False,'dark')
    disc(8,8.95,.1,False,'felt','track')
    for i in range(16):
        # Rim rails just outside the patterned disk.
        a=i*22.5
        if a>=180:a-=360
        side=round(a/90)
        angle=a-side*90
        w=8.79*tan(pi/16)
        u,v=[(0,9.4),(9.4,0),(0,-9.4),(-9.4,0)][side%4]
        dx,dz=(w,.6) if not u else (.6,w)
        box(8+u-dx,8.95,8+v-dz,8+u+dx,10,8+v+dz,'oak' if i%2 else 'plank',
            ('y',angle,(8,9,8)) if angle else None)
    part('beacon',(8,9,8))
    box(6.25,9.05,6.25,9.75,11.35,9.75,'iron')
    box(6.05,11.35,6.05,9.95,11.8,9.95,'tin')
    box(7.5,11.8,7.5,8.5,13,8.5,'beamv')
    lantern(8,13,8)
def lantern(x,y,z):
    for h in [0,2.7]:box(x-1.3,y+h,z-1.3,x+1.3,y+h+.45,z+1.3,'steel')
    box(x-1.12,y+.45,z-1.12,x+1.12,y+2.7,z+1.12,'gold',**dict.fromkeys(['north','east','south','west'],'lamp'))
    box(x-.65,y+3.15,z-.65,x+.65,y+3.6,z+.65,'copper')
def wheel():
    part('body')
    base(0,6)
    box(1,6,3,15,25,7,'dark')
    box(1,7,2.7,15,24,3,'oakv')
    for y in [8,21]:box(.75,y,2.5,15.25,y+1,2.7,'trim')
    for x in [-2,15]:
        box(x,4.9,3,x+3,6.06,7.5,'copper')
        box(x,6.06,2.8,x+3,25,7.5,'beamv')
        box(x-.1,5.94,2.6,x+3.1,8,7.7,'trim')
        box(x+.45,8,7.5,x+2.55,23,7.75,'oakv')
        box(x-.5,23,2.5,x+3.5,25.08,13,'copper')
        cx=x+1.5
        box(cx-.23,19.6,11.25,cx+.23,23,11.75,'steel')
        for y in [20,21.5]:box(cx-.48,y,11.1,cx+.48,y+.65,11.9,'iron')
        lantern(cx,16,11.5)
    box(-1,25,2.6,17,26,10,'plank')
    box(1,26,3,15,27,9.6,'beam')
    box(3,27,4,13,28,9,'trim')
    for x,X,y,Y in [(2,5,24,27),(5,11,25,28.5),(11,14,24,27)]:
        box(x,y,10,X,Y,11,'gold')
        box(x+.35,y+.42,11,X-.35,Y-.42,11.12,'red')
    box(7.4,15.4,7,8.6,16.6,8,'steel')
    box(6,6,10,10,7,14,'iron')
    box(7,7,11,9,7.5,13,'gold')
    part('dial',(8,16,9))
    disc(8,8,1.2,True,'brass')
    disc(7,9.2,.25,True,'gold')
    disc(6,9.45,.12,True,'dark','rainbow')
    box(6.85,14.85,9.57,9.15,17.15,10.25,'copper')
    box(7.4,15.4,10.25,8.6,16.6,10.65,'gold')
    part('pointer',(8,24,10.5))
    for j in range(3):
        w=1.5-.5*j
        box(8-w,23-j,10,8+w,24-j,11.25,'gold')


import copy
def uid(s):
    return str(uuid.uuid5(uuid.NAMESPACE_URL,'casino/'+s))
def export(name):
    bb=dict(meta=dict(format_version='4.10',model_format='java_block',box_uv=False),
            name=name,resolution=dict(width=16,height=16),elements=[],outliner=[],
            textures=[dict(name='workshop.png',id='0',namespace='casino',folder='item',uuid=uid('texture'),
                      mode='bitmap',internal=True,source='data:image/png;base64,'+base64.b64encode(tex.read_bytes()).decode())])
    def model(key,elems):
        save(assets/f'models/item/{key}.json',dict(textures={'0':'casino:item/workshop','particle':'#0'},
             display=dict(gui=dict(rotation=[25,-35,0],translation=[0,-2,0],scale=[.43]*3)),elements=elems))
        save(assets/f'items/{key}.json',dict(model=dict(type='minecraft:model',model='casino:item/'+key)))
        commands.append(f'/give @s minecraft:paper[minecraft:item_model="casino:{key}"]')
    def summon(key,p,tag):
        where=' '.join(f'~{v/16:g}' for v in (p[0]-8,p[1],p[2]-8))
        return f'/summon minecraft:item_display {where} {{Tags:["vc_{name}_{tag}"],item_display:"none",item:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"casino:{key}"}}}}}}'
    commands.extend(['',f'## {name}','','Целиком, основание на уровне ног','~~~mcfunction',summon(name,(8,8,8),'whole'),'~~~','','Предметы','~~~mcfunction'])
    model(name,[e for _,es in parts.values() for e in es])
    separate=[]
    pivots={}
    for key,(p,es) in parts.items():
        pivots[key]=p
        children=[]
        bb['outliner'].append(dict(name=key,origin=p,uuid=uid(name+key),children=children))
        local=copy.deepcopy(es)
        for i,e in enumerate(local):
            id=uid(name+key+str(i))
            children.append(id)
            el=copy.deepcopy(e)
            r=el.pop('rotation',{})
            el.update(name=f'{key}_{i}',uuid=id,type='cube',box_uv=False,origin=r.get('origin',p),
                      rotation=[r.get('angle',0) if r.get('axis')==a else 0 for a in 'xyz'])
            for side in dirs:
                if side in el['faces']:el['faces'][side]['texture']=0
                else:el['faces'][side]=dict(uv=[0,0,0,0],texture=None)
            bb['elements'].append(el)
            for vec in [e['from'],e['to']]+([e['rotation']['origin']] if 'rotation' in e else []):
                for j in range(3):vec[j]=round(vec[j]+8-p[j],7)
        model(name+'/'+key,local)
        separate.append(summon(name+'/'+key,p,key))
    save(Path('blockbench')/(name+'.bbmodel'),bb)
    save(Path('pivots')/(name+'.json'),pivots)
    commands.extend(['~~~','','По частям, не двигайтесь между командами','~~~mcfunction',*separate,'~~~'])
    print(name,len(bb['elements']))
commands=['# Minecraft Java 26.3','', 'Включите ZIP в меню наборов ресурсов. Выполняйте команды в мире с читами. Фасад смотрит на юг (+Z). Выберите один способ установки на точку, иначе поверхности совпадут.']
for make in (slot,roulette,wheel):
    parts={}
    make()
    export(make.__name__)
Path('commands.md').write_text('\n'.join(commands)+'\n',encoding='utf8')
import devices  # build item views and final ZIP

