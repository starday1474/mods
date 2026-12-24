"""Software renderer for item model JSON: contact sheets without starting the game."""
import json,sys,math
import numpy as np
from PIL import Image,ImageDraw
def rot(ax,a):
    c,s=math.cos(a),math.sin(a)
    return np.array({'x':[[1,0,0],[0,c,-s],[0,s,c]],'y':[[c,0,s],[0,1,0],[-s,0,c]],'z':[[c,-s,0],[s,c,0],[0,0,1]]}[ax])
F={'north':[(1,1,0),(0,1,0),(0,0,0),(1,0,0)],'south':[(0,1,1),(1,1,1),(1,0,1),(0,0,1)],'west':[(0,1,0),(0,1,1),(0,0,1),(0,0,0)],
'east':[(1,1,1),(1,1,0),(1,0,0),(1,0,1)],'up':[(0,1,0),(1,1,0),(1,1,1),(0,1,1)],'down':[(0,0,1),(1,0,1),(1,0,0),(0,0,0)]}
def render(mp,tp,px=14,yaw=25,size=(420,640),bg=(74,80,92)):
    j=json.load(open(mp)); tex=Image.open(tp).convert('RGBA'); T=np.array(tex); th,tw=T.shape[:2]
    V=rot('x',math.radians(8))@rot('y',math.radians(yaw)); W,H=size
    img=np.zeros((H,W,3),np.uint8);img[:]=bg; Z=np.full((H,W),-1e9)
    for e in j['elements']:
        a=np.array(e['from'],float);b=np.array(e['to'],float);r=e.get('rotation')
        for n,f in e['faces'].items():
            P=np.array([[ (b if k else a)[i] for i,k in enumerate(c)] for c in F[n]])
            if r:
                o=np.array(r['origin'],float);P=(P-o)@rot(r['axis'],math.radians(r['angle'])).T+o
            Q=(P-8)@V.T; s=Q[:,:2]*[px,-px]+[W/2,H/2]
            nrm=np.cross(Q[1]-Q[0],Q[3]-Q[0]); 
            if np.linalg.norm(nrm)<1e-9: continue
            nrm/=np.linalg.norm(nrm); shade=.62+.38*abs(nrm@np.array([.35,.55,.76]))
            u0,v0,u1,v1=f.get('uv',[0,0,16,16]); e1=s[1]-s[0];e2=s[3]-s[0];d=e1[0]*e2[1]-e1[1]*e2[0]
            if abs(d)<1e-6: continue
            x0,y0=np.floor(s.min(0)).astype(int);x1,y1=np.ceil(s.max(0)).astype(int)
            x0,y0=max(x0,0),max(y0,0);x1,y1=min(x1,W-1),min(y1,H-1)
            if x1<x0 or y1<y0: continue
            X,Y=np.meshgrid(np.arange(x0,x1+1),np.arange(y0,y1+1));dx,dy=X+.5-s[0][0],Y+.5-s[0][1]
            p=(dx*e2[1]-dy*e2[0])/d;q=(e1[0]*dy-e1[1]*dx)/d
            z=Q[0][2]+p*(Q[1][2]-Q[0][2])+q*(Q[3][2]-Q[0][2])
            U=np.clip(((u0+(u1-u0)*p)/16*tw).astype(int),0,tw-1);Vv=np.clip(((v0+(v1-v0)*q)/16*th).astype(int),0,th-1)
            C=T[Vv,U]; m=(p>=0)&(p<=1)&(q>=0)&(q<=1)&(z>Z[y0:y1+1,x0:x1+1])&(C[...,3]>40)
            Z[y0:y1+1,x0:x1+1][m]=z[m]; img[y0:y1+1,x0:x1+1][m]=(C[...,:3][m]*shade).astype(np.uint8)
    return Image.fromarray(img)
def sheet(names,root,out,cols=7,cell=(230,420),px=9):
    rows=-(-len(names)//cols);o=Image.new('RGB',(cols*cell[0],rows*(cell[1]+16)),(74,80,92));d=ImageDraw.Draw(o)
    for i,n in enumerate(names):
        o.paste(render(f'{root}/models/item/{n}.json',f'{root}/textures/item/{n}.png',px,25,cell),((i%cols)*cell[0],i//cols*(cell[1]+16)+16))
        d.text(((i%cols)*cell[0]+6,i//cols*(cell[1]+16)+3),n,fill=(255,240,200))
    o.save(out)
if __name__=='__main__':
    sheet(sys.argv[3].split(','),sys.argv[1],sys.argv[2])
