"""Parts kit for the greatbow item models (vanilla JSON: boxes turned in 22.5 degree steps).

The grip centre is (8, 8, 8), the string is on the -x side and the target on the +x side.  Every box face gets its
own pixel tile (PX pixels per model unit, five-colour ramps, lit from the top left); equal tiles are shared.
"""
import json,math,random
from PIL import Image
PX=2
def hx(s): return [tuple(int(c[i:i+2],16) for i in(0,2,4)) for c in s.split()]
def art(ramp,kind,w,h,r):
    """ramp: 5 colours dark to light."""
    im=Image.new('RGBA',(w,h));P=im.load()
    seed=r.randrange(99)
    for y in range(h):
        for x in range(w):
            i=2
            if kind in('scale','plate','bone','horn'):
                if x==0 or y==0: i=3
                if x==w-1 or y==h-1: i=1
                if kind=='scale':
                    if w>3 and h>3 and x==w//2: i=3
                    if y>=h-2 and h>4: i=1 if y==h-2 else 0
                    if x==0 and y==0: i=4
                if kind=='plate':
                    if (x==0 and y==0) or (w>5 and h>5 and (x,y) in((1,1),(w-2,h-2),(1,h-2),(w-2,1))): i=4
                    if x==w-1 and y==h-1: i=0
                    if (x*5+y*3+seed)%23==0: i=1
                if kind in('bone','horn'):
                    if w>3 and x==1: i=4 if kind=='bone' else 3
                    if (y+seed)%5==0 and x>w//2: i=max(0,i-1)
            elif kind=='fur':
                c=(x*7+seed)%5; i=4 if c in(0,3) else 3 if c!=2 else 2
                if (y+c*2+seed)%7==0: i=1
                if y>=h-1: i=max(1,i-1)
            elif kind=='wrap':
                k=(y*2+x+seed)%6; i=[1,1,3,3,2,2][k]
                if x==w-1: i=max(0,i-1)
            elif kind=='gem':
                m=(x+y*.6)/max(1,w+h*.6); i=4 if m<.3 else 3 if m<.55 else 2 if m<.8 else 1
                if w>3 and x==w//2: i=min(4,i+1)
            elif kind=='glow':
                i=4 if abs(x-(w-1)/2)<=w/5 and abs(y-(h-1)/2)<=h/2.6 else 3
                if (x+y*2+seed)%9==0: i=2
            elif kind=='wood':
                k=(x*3+seed)%5; i=[1,2,3,2,2][k]
                if (y+x*4+seed)%11==0: i=0
                if x==0: i=3
            elif kind=='feather':
                q=abs(x-(w-1)/2); i=4 if q<.6 else 3 if x<w/2 else 2
                if q>=w/2-1 and (y+seed)%4==0: i=1
                if y<h//6: i=1
            elif kind=='skin':
                i=2 if (x*3+y*5+seed)%7 else 1
                if x==0: i=3
                if x==w-1: i=1
            elif kind=='cord': i=3 if x==0 else 2
            elif kind=='web':
                i=2 if (y+x//2+seed)%6 else 1
                if y>h-3: i=3 if (x+seed)%3 else 1
            P[x,y]=ramp[i]+(255,)
    return im
class Bow:
    def __init__(s,mats,seed=1):
        s.r=random.Random(seed);s.m={k:(hx(v[0]),v[1]) for k,v in mats.items()};s.e=[];s.tiles={};s.faces=[]
    def _tile(s,mat,w,h):
        w=max(1,min(40,round(w*PX)));h=max(1,min(64,round(h*PX)));k=(mat,w,h)
        if k not in s.tiles: s.tiles[k]=art(*s.m[mat],w,h,s.r)
        return k
    def box(s,x,y,w,h,d,mat,a=0,z=8,front=None,flip=False):
        """Centre x and height y above the grip centre; a = degrees, 0 is upright, positive leans to the string."""
        a=(a+90)%180-90
        if a>45 or a<-45: a=a-90 if a>0 else a+90; w,h=h,w
        f={}
        for n,(p,q) in dict(north=(w,h),south=(w,h),east=(d,h),west=(d,h),up=(w,d),down=(w,d)).items():
            f[n]=s._tile(front if front and n in('north','south') else mat,p,q)
        j=len(s.e)%7*.012
        e={'from':[x-w/2-j,8+y-h/2-j,z-d/2-j],'to':[x+w/2+j,8+y+h/2+j,z+d/2+j],'faces':f,'flip':flip}
        if a: e['rotation']={'angle':a,'axis':'z','origin':[x,8+y,z]}
        s.e.append(e)
    def b(s,side,x,y,w,h,d,mat,a=0,z=8,front=None):
        """side 1 upper, -1 lower, 0 both; y is the distance from the grip."""
        if side>=0: s.box(x,y,w,h,d,mat,a,z,front)
        if side<=0: s.box(x,-y,w,h,d,mat,-a,z,front,True)
    def seg(s,side,x,y,L,a,w,d,mat,z=8,front=None,over=.35):
        r=math.radians(a);nx,ny=x-math.sin(r)*L,y+math.cos(r)*L
        s.b(side,(x+nx)/2,(y+ny)/2,w,L+over,d,mat,a,z,front);return nx,ny
    def limb(s,side,x,y,parts,mat,front=None,end=3.0,fit=None):
        """Limb core. Lengths are refitted so the tip comes back to x = end and the string clears the hand."""
        if fit is None:
            g={k:[-math.sin(math.radians(a))*L if j==0 else math.cos(math.radians(a))*L for L,a,_,_ in parts if (a>0)==k for j in(0,1)] for k in(True,False)}
            px,py,nx,ny=sum(g[True][::2]),sum(g[True][1::2]),sum(g[False][::2]),sum(g[False][1::2])
            det=px*ny-py*nx;tx,ty=end-x,py+ny;fit=((tx*ny-ty*nx)/det,(px*ty-py*tx)/det)
            assert min(fit)>.3,fit
        s.fit=fit;parts=[(L*fit[a<=0],a,w,d) for L,a,w,d in parts]
        J=[(x,y,parts[0][1])]
        for L,a,w,d in parts: x,y=s.seg(side,x,y,L,a,w,d,mat,front=front);J.append((x,y,a))
        return J
    def curl(s,side,x,y,a,L,da,n,w0,w1,mat,z=8,d=1.0,tip=None,tn=0):
        """Tapering chain: horns, claws, tentacles, coral."""
        J=[(x,y,a)]
        for i in range(n):
            w=w0+(w1-w0)*i/max(1,n-1);x,y=s.seg(side,x,y,L,a,w,w*d,tip if tip and i>=n-tn else mat,z);J.append((x,y,a));a+=da
        return J
    def ring(s,side,x,y,r,w,d,mat,z=8,skip=()):
        for k in range(8):
            if k in skip: continue
            t=math.radians(k*45);s.b(side,x+r*math.cos(t),y+r*math.sin(t),w,r*.83+.25,d,mat,k*45,z)
    def string(s,x,y,mat='string'):
        s.m[mat]=(s.m[mat][0],'cord');s.box(x,0,.26,y*2,.26,mat)
        for k in(-1,1): s.box(x,k*(y-1),.55,2,.55,mat)
    def plume(s,side,x,y,L,a,w,d,mat,z=8,bend=0):
        """Feather, leaf or petal: narrow root, broad middle, pointed end."""
        for f,g in((.28,.62),(.4,1),(.22,.68),(.16,.34)):
            x,y=s.seg(side,x,y,L*f,a,w*g,d,mat,z=z,over=.15)
            if f==.4: a+=bend
        return x,y
    def coil(s,side,J,i0,i1,n,w,mat,width,depth,spot=None):
        """Body wound round the limb: slanted bands in front and behind, joined at the sides."""
        for k in range(n):
            u=i0+(i1-i0)*(k+.5)/n;i=min(len(J)-2,int(u));x,y,a=at(J,i,u-i);W=width-(k/n)*.5
            for q in(1,-1):
                s.b(side,x+.15,y+(0 if q>0 else 1),W+.9,w,w*.75,mat,a+22.5*q,z=8+q*depth/2)
                if spot:
                    for m in(-.28,.28): s.b(side,x+W*m,y+(0 if q>0 else 1)+W*m*.41*q,w*.5,w*.5,w*.75+.35,spot,a+22.5*q,z=8+q*depth/2)
            s.b(side,x+W/2+.25,y+.5,w*.8,w*1.35,depth+.4,mat,a)
    def save(s,root,name,display=None,half=21.5):
        def ext(e):
            a=math.radians(e.get('rotation',{}).get('angle',0));c,n=abs(math.cos(a)),abs(math.sin(a));f,t=e['from'],e['to']
            return abs((f[1]+t[1])/2-8)+((t[1]-f[1])*c+(t[0]-f[0])*n)/2
        k=min(1,half/max(map(ext,s.e)))
        for e in s.e:
            for q in('from','to'): e[q]=[8+(c-8)*k for c in e[q]]
            if 'rotation' in e: e['rotation']['origin']=[8+(c-8)*k for c in e['rotation']['origin']]
        W=128;xy={};x=y=rh=0
        for k,t in sorted(s.tiles.items(),key=lambda i:-i[1].height):
            if x+t.width>W: x=0;y+=rh;rh=0
            xy[k]=(x,y);x+=t.width;rh=max(rh,t.height)
        H=64
        while H<y+rh: H*=2
        N=max(W,H);im=Image.new('RGBA',(N,N))
        for k,p in xy.items(): im.paste(s.tiles[k],p)
        out=[]
        for e in s.e:
            f={};glow=s.m[next(iter(e['faces'].values()))[0]][1]=='glow'
            for n,k in e['faces'].items():
                (u,v),t=xy[k],s.tiles[k];uv=[u,v,u+t.width,v+t.height]
                if e['flip']: uv=[uv[0],uv[3],uv[2],uv[1]]
                f[n]={'uv':[round(c*16/N,4) for c in uv],'texture':'#0'}
            g={'from':[round(c,3) for c in e['from']],'to':[round(c,3) for c in e['to']],'faces':f}
            if glow: g['neoforge_data']={'block_light':15,'sky_light':15}
            if 'rotation' in e: g['rotation']={**e['rotation'],'origin':[round(c,3) for c in e['rotation']['origin']]}
            out.append(g)
        lo=[min(e['from'][i] for e in out) for i in range(3)];hi=[max(e['to'][i] for e in out) for i in range(3)]
        with open(f'{root}/models/item/{name}.json','w') as o:
            json.dump({'textures':{'0':f'goddessrpg:item/{name}','particle':'#0'},'elements':out,'display':display or {}},o,separators=(',',':'));o.write('\n')
        im.save(f'{root}/textures/item/{name}.png',optimize=True)
        assert min(lo)>=-16 and max(hi)<=32,(name,lo,hi)
        print(f'{name:12} boxes {len(out):3} texture {N} y {lo[1]:.1f}..{hi[1]:.1f}')
def at(J,i,t): a,b=J[i],J[i+1];return a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,b[2]
