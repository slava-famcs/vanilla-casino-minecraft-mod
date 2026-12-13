from pathlib import Path
import os,json,zipfile
os.environ['OPENBLAS_NUM_THREADS']='1'
import numpy as np
from PIL import Image,ImageFilter
from shapely.geometry import Polygon
from collections import defaultdict
os.chdir(Path(__file__).parent)
root=Path('pack/assets/casino')
atlas=np.array(Image.open(root/'textures/item/workshop.png'))
out=Path('previews')
out.mkdir(exist_ok=True)
def read(p):return json.loads(p.read_text(encoding='utf8'))
def elems(k):return read(root/f'models/item/{k}.json')['elements']
def mesh(es):
    axes={'south':(1,-2),'north':(-1,-2),'east':(-3,-2),'west':(3,-2),'up':(1,3),'down':(1,-3)}
    for index,e in enumerate(es):
        a,b=np.array(e['from']),np.array(e['to'])
        assert min(a)>=-16 and max(b)<=32 and min(b-a)>0
        R=np.eye(3)
        p=np.zeros(3)
        if 'rotation' in e:
            r=e['rotation']
            assert abs(r['angle']) in [22.5,45]
            p=np.array(r['origin'])
            t=np.radians(r['angle'])
            i='xyz'.index(r['axis'])
            R=np.roll(np.array([[1,0,0],[0,np.cos(t),-np.sin(t)],[0,np.sin(t),np.cos(t)]]),(i,i),(0,1))
        for side,f in e['faces'].items():
            u,v=[np.eye(3)[abs(i)-1]*np.sign(i) for i in axes[side]]
            n=np.cross(v,u)
            pts=np.array([(a+b)/2+(b-a)*(n+u*s+v*t)/2 for s,t in [(-1,-1),(1,-1),(1,1),(-1,1)]])
            uv=np.array(f['uv'])*16
            assert np.all(uv>=0) and np.all(uv<=256) and np.all(uv[2:]>uv[:2])
            if f.get('rotation')==180:pts=np.roll(pts,2,axis=0)
            yield (pts-p)@R.T+p,R@n,uv,index,side
def check(name):
    es=elems(name)
    bb=read(Path(f'blockbench/{name}.bbmodel'))
    assert len(bb['elements'])==len(es)
    parts=read(Path(f'pivots/{name}.json'))
    faces=list(mesh(es))
    j=0
    for part,p in parts.items():
        for pts,n,uv,i,s in mesh(elems(name+'/'+part)):
            assert np.allclose(pts+np.array(p)-8,faces[j][0],atol=1e-6)
            j+=1
    assert j==len(faces)
    planes=defaultdict(list)
    for pts,n,uv,i,s in faces:
        key=tuple(np.round([*n,n@pts[0]],5))
        poly=Polygon(np.delete(pts,np.argmax(abs(n)),axis=1))
        for other,k in planes[key]:
            assert poly.intersection(other).area<1e-5,(name,i,k,s,'overlap')
        planes[key].append((poly,i))
    print(name,len(faces),'faces',np.ptp(np.concatenate([f[0] for f in faces]),axis=0)/16)
    return faces
def unit(v):return v/np.linalg.norm(v)
def view(d):
    z=unit(np.array(d))
    x=unit(np.cross([0,1,0],z))
    return np.array([x,np.cross(x,z),z]).T
def raster(faces,V,N,center,scale):
    for pts,n,uv,i,s in faces:
        if n@V[:,2]<1e-6:continue
        xy=(pts-center)@V*scale+N/2
        a,b=np.maximum(0,np.floor(xy[:,:2].min(0)).astype(int))
        A,B=np.minimum(N,np.ceil(xy[:,:2].max(0)).astype(int))
        if a>=A or b>=B:continue
        y,x=np.ogrid[b:B,a:A]
        u,v=xy[1]-xy[0],xy[3]-xy[0]
        inv=np.linalg.inv(np.array([u[:2],v[:2]]).T)
        X,Y=x+.5-xy[0,0],y+.5-xy[0,1]
        l=inv[0,0]*X+inv[0,1]*Y
        m=inv[1,0]*X+inv[1,1]*Y
        mask=(l>=0)&(m>=0)&(l<1)&(m<1)
        yy,xx=np.nonzero(mask)
        l,m=l[mask],m[mask]
        yield yy+b,xx+a,xy[0,2]+u[2]*l+v[2]*m,uv[0]+l*(uv[2]-uv[0]),uv[1]+m*(uv[3]-uv[1]),n
def render(name,faces,label,d):
    N=1152
    V=view(d)
    cloud=np.concatenate([f[0] for f in faces])
    bounds=cloud@V
    scale=N*.86/max(np.ptp(bounds,axis=0)[:2])
    center=(bounds.max(0)+bounds.min(0))/2@V.T
    z=np.full((N,N),-1e4)
    im=np.full((N,N,3),[242,235,224],dtype=np.float32)
    light=view(V@[-.55,-.9,.8]+np.array([0,.6,0]))
    shadow=np.full_like(z,-1e4)
    for y,x,h,*_ in raster(faces,light,N,center,scale*.76):
        shadow[y,x]=np.maximum(shadow[y,x],h)
    for y,x,h,u,v,n in raster(faces,V,N,center,scale):
        ok=h>z[y,x]
        y,x,h=y[ok],x[ok],h[ok]
        z[y,x]=h
        color=atlas[v[ok].astype(int),u[ok].astype(int)]
        f=.66+.12*n[1]+.43*max(0,n@light[:,2])
        im[y,x]=color*f
    y,x=np.nonzero(z>-1e4)
    pos=(np.stack([x+.5,y+.5,z[y,x]],1)-N/2)@V.T@light*.76+N/2
    X,Y,H=pos.T
    shade=shadow[Y.astype(int).clip(0,N-1),X.astype(int).clip(0,N-1)]>H+2
    im[y[shade],x[shade]]*=.76
    # Short-range ambient occlusion in screen space
    occ=np.zeros_like(z,dtype='float32')
    for radius in [5,14,32]:
        for a in np.arange(8)*np.pi/4:
            delta=np.roll(z,(round(radius*np.cos(a)),round(radius*np.sin(a))),(0,1))-z
            occ+=np.clip(delta/radius-.4,0,1)*np.clip(2-delta/scale/3,0,1)
    im*=1-occ[:,:,None]*.024
    image=Image.fromarray(np.uint8(im.clip(0,255))).resize((900,900),Image.Resampling.LANCZOS)
    image.save(out/f'{name}_{label}.png')
    return image
with zipfile.ZipFile('Vanilla-Casino-26.3.zip') as archive:
    assert not archive.testzip()
    for path in archive.namelist():
        if path.endswith(('.json','.mcmeta')):json.loads(archive.read(path))
        if '/items/' in path:
            k=json.loads(archive.read(path))['model']['model'].split(':')[1]
            assert 'assets/casino/models/'+k+'.json' in archive.namelist()
sheet=Image.new('RGB',(1800,600))
for i,name in enumerate(['slot','roulette','wheel']):
    faces=check(name)
    if os.getenv('CHECK_ONLY'):continue
    for label,d in dict(iso=[1,1,1],hero=[.62,.85 if i==1 else .48,1],front=[0,0,1],side=[1,0,0],back=[0,0,-1]).items():
        im=render(name,faces,label,d)
        if label=='hero':sheet.paste(im.resize((600,600)),(i*600,0))
if not os.getenv('CHECK_ONLY'):sheet.save(out/'all.png')



if not os.getenv('CHECK_ONLY'):
    views=Image.new('RGB',(1600,1200))
    for i,n in enumerate(['slot','roulette','wheel']):
        for j,v in enumerate(['front','side','back','iso']):
            views.paste(Image.open(out/f'{n}_{v}.png').resize((400,400)),(400*j,400*i))
    views.save(out/'views.png')
