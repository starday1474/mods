"""Build the 13 greatbow models and textures.

Usage: python3 tools/greatbows/build.py [--out ASSETS_DIR] [--sheet FILE.png]
Each function draws one bow after the boss (or plain material) it is crafted from; no other mod's texture is copied.
"""
import argparse,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[2]))
from tools.greatbows import render
from tools.greatbows.kit import *
ASSETS=Path(__file__).resolve().parents[2]/'mod/src/main/resources/assets/goddessrpg'
STEEL=('23262f 454b58 6d7584 98a1ae d3dae0','plate');LEATHER=('2c1a16 4a2c20 6d4530 8f6243 b58a5f','wrap');STR=('8d8878 b5b09c d2cdb8 e6e2d0 fbf8ea','wrap')
BONE=('6b5a48 9c8767 c6b38e e2d3b0 f7eed2','bone')
def grip(b,wrap='wrap',col='metal',h=6.4,w=2):
    b.box(8,0,w,h,w+.2,wrap)
    b.b(0,8,h/2,w+.9,.9,w+1.1,col)
def ash():
    b=Bow({'wood':('2f1c16 54331f 7d5029 a5733a cda05a','wood'),'wrap':LEATHER,'bone':BONE,'hide':('3d2a20 65472f 8d6845 b18c60 d6b787','fur'),'metal':STEEL,'string':STR});grip(b)
    J=b.limb(0,8,3.4,[(5,-22.5,2.5,2.7),(5.5,0,2.3,2.5),(5.5,22.5,1.9,2.1),(3.6,45,1.4,1.7)],'wood')
    for i,t in((0,.6),(1,.5),(2,.15),(2,.75)): x,y,a=at(J,i,t);b.b(0,x,y,2.9-.3*i,1.3,3-.3*i,'wrap',a)
    for i,t in((0,.1),(0,.35)): x,y,a=at(J,i,t);b.b(0,x+1.5,y,1.1,2.4,2.5,'hide',-45)
    for i,t in((1,.1),(1,.9)): x,y,a=at(J,i,t);b.b(1,x+1.2,y,1,2.6,1.6,'bone',a)
    for i,t,L in((1,.0,3.2),(1,.55,2.8),(2,.2,2.4)): x,y,_=at(J,i,t);b.curl(1,x+1,y,-67.5,L/3,22.5,3,1.3,.5,'bone')
    x,y,a=at(J,1,.5);b.b(-1,x+1.1,y,1.4,4.6,2.8,'hide',0)
    x,y,a=J[-1];b.curl(0,x,y,22.5,1.5,-22.5,3,1.5,.7,'bone');b.string(x+.4,y+.4)
    x,y,a=at(J,1,.05);b.b(-1,x+1.3,y+.4,.5,4,.5,'wrap',22.5,z=9.2);b.b(-1,x+2.4,y-2,1.1,2.4,.6,'hide',22.5,z=9.2);return b
def iron():
    b=Bow({'iron':STEEL,'dark':('14161c 262a34 3a404d 525a69 7c8696','plate'),'wrap':LEATHER,'brass':('4a3018 7a5526 ad8036 d9ae55 f6dc92','plate'),'edge':('5b6675 8995a3 b4bfc9 dbe3e8 ffffff','bone'),'string':STR,'metal':STEEL});grip(b,col='brass')
    J=b.limb(0,8,3.4,[(3.6,-45,3,3.2),(6.5,0,2.4,3),(8,22.5,2,2.6),(4,45,1.6,2)],'dark')
    for i,t,w,h,d in((0,.6,4,3.4,3.7),(1,.35,3.4,3.3,3.6),(1,.85,3.2,3.2,3.4),(2,.3,2.9,3.3,3.1),(2,.72,2.6,3.2,2.9)): x,y,a=at(J,i,t);b.b(0,x+.55,y,w,h,d,'iron',a)
    x,y,a=J[1];b.b(0,x+.3,y,3,3,4.3,'brass',45);b.b(0,x+.3,y,1.4,1.4,4.9,'dark',0)
    x,y,a=J[2];b.b(0,x,y,2.4,2.4,3.9,'brass',45)
    for i,t,L in((1,.2,5),(2,.05,5)): x,y,a=at(J,i,t);b.seg(-1,x+2.3,y,L,a,1.2,1,'edge')
    x,y,a=at(J,1,.1);b.seg(1,x+2.4,y+.4,4.4,0,1.1,2,'iron');b.b(1,x+3,y+4.6,1.6,.9,2.4,'brass')
    x,y,a=J[-1];b.b(0,x,y,2,1.6,2.2,'brass',0);b.string(x+.3,y);return b
def reed():
    b=Bow({'cane':('33401d 566b27 82983a b1bf5c dfe193','bone'),'node':('2b2a18 5a5528 8b8240 b9ad66 e6dca0','plate'),'wrap':('3a2716 60431f 8c6a34 b59150 dcbf80','wrap'),'leaf':('173422 27573a 3f8252 6cae6d a9d795','feather'),'plume':('5b2f1c 8f4a22 c8742c eda54a ffdc91','feather'),'metal':('2b2a18 5a5528 8b8240 b9ad66 e6dca0','plate'),'string':STR});grip(b)
    J=b.limb(0,8,3.4,[(4.6,-22.5,1.7,1.7),(5.6,0,1.6,1.6),(5.6,22.5,1.5,1.5),(4.6,45,1.2,1.2)],'cane')
    K=b.limb(0,9.7,3.2,[(4.4,-22.5,1.4,1.4),(5,0,1.3,1.3),(4.4,22.5,1.1,1.1)],'cane',fit=b.fit)
    for i,t in((0,.45),(1,.1),(1,.75),(2,.35),(3,.1),(3,.7)): x,y,a=at(J,i,t);b.b(0,x,y,2.2-.2*i,.7,2.2-.2*i,'node',a)
    for i,t in((0,.9),(1,.55),(2,.15)): x,y,a=at(K,i,t);b.b(0,x-.8,y,3.8-.3*i,1.5,2.5,'wrap',a)
    for i,t,L,a in((0,.8,5,-45),(1,.3,5.6,-45),(1,.8,5,-22.5),(2,.3,4.2,-22.5)): x,y,_=at(K,i,t);b.plume(1,x+.6,y,L*1.25,a,2,.5,'plume',z=8.5,bend=22.5);b.plume(1,x+.6,y+.4,L*.85,a-22.5,1.7,.5,'leaf',z=7.4)
    for i,t,L,a in((1,.2,4.4,-45),(1,.75,3.8,-22.5),(2,.4,3.2,-22.5)): x,y,_=at(K,i,t);b.plume(-1,x+.6,y,L*1.2,a,1.9,.5,'leaf',z=8.3,bend=22.5)
    x,y,a=J[-1];b.b(0,x,y,1.8,1,1.8,'node',0);b.plume(1,x,y,3.6,-22.5,1.4,.4,'plume');b.string(x+.2,y);return b
def volt():
    b=Bow({'cop':('4a2018 7c3a26 b05c38 d98a58 f8c398','plate'),'pat':('1f4a46 2f6f66 4a9a88 74c0a6 b4e4cc','plate'),'dark':('17171f 292a36 40424f 5b5e6c 8a8e99','plate'),'zap':('8a5a10 d99a18 ffd23c fff08a ffffff','glow'),'wrap':LEATHER,'metal':('4a2018 7c3a26 b05c38 d98a58 f8c398','plate'),'string':STR});grip(b)
    J=b.limb(0,8,3.4,[(5.4,-22.5,2.6,2.8),(5.6,0,2,2.2),(6.4,45,1.9,2.1)],'dark')
    x,y,a=at(J,0,.55);b.b(0,x+.5,y,3.6,3.6,3.7,'cop',a);b.b(0,x+.9,y,1.6,1.6,4.3,'zap',a+45)
    for k in range(4): x,y,a=at(J,1,.12+k*.25);b.b(0,x,y,3.4,.75,3.6,'cop' if k%2 else 'pat',0)
    b.b(0,*at(J,1,.5)[:2],2.3,5,2.4,'zap')
    for k in range(3): x,y,a=at(J,2,.2+k*.26);b.b(0,x,y,2.9,.8,3.1,'cop',a)
    x,y,a=J[-1];b.ring(0,x,y,2.3,.8,1.5,'pat');b.b(0,x,y,1.7,1.7,2.4,'cop',45)
    x2,y2=x,y;x,y,a=J[2];X,Y=b.seg(0,x+.4,y,4.6,-22.5,.9,.9,'cop');b.b(0,X,Y,1.7,1.7,1.7,'zap',45)
    x,y,a=J[1];b.curl(1,x+1.4,y,-67.5,1.5,45,2,.9,.6,'zap');b.curl(1,x+1.6,y+2.6,-22.5,1.5,-45,2,.8,.5,'zap');b.string(x2-.2,y2);return b
def ember():
    b=Bow({'bone':('2b1f1c 4c3930 6f574d 92796a bda592','bone'),'horn':('140f10 2a1f1e 44322d 654c42 8c6e5e','horn'),'scale':('2b0f10 551a16 84291c b5432a e07648','scale'),'lava':('a02808 e0520c ff8a1c ffc648 fff3b0','glow'),'tooth':BONE,'wrap':LEATHER,'metal':('17100f 2f2220 4a3733 6b534b 957a6c','plate'),'string':('8a4a22 c07a3c e2a75e f5cc8c fff0c4','wrap')});grip(b)
    J=b.limb(0,8,3.4,[(4,-45,2.8,3.1),(5.6,-22.5,2.8,3.1),(5.6,22.5,2.4,2.7),(5.2,45,1.9,2.2)],'horn')
    for i in(1,2,3): x,y,a=at(J,i,.5);b.b(0,x-.15,y,1.1,4.2-.4*i,3.5-.35*i,'lava',a)
    for i,n in((0,2),(1,3),(2,3),(3,2)):
        for k in range(n): x,y,a=at(J,i,(k+.45)/n);b.b(0,x+1.35-.1*i,y,1.9-.2*i,2.5,4-.45*i,'scale',a-22.5)
    for i in(1,2,3): x,y,a=J[i];b.b(0,x,y,3.7-.4*i,1,4.1-.45*i,'metal',a)
    for k,(i,t) in enumerate(((1,.35),(1,.85),(2,.35),(2,.85),(3,.4))): x,y,a=at(J,i,t);b.curl(-1 if k<2 else 0,x+1.7,y,-67.5+k*11.25//22.5*22.5,1.5-.12*k,22.5,3,1.5-.15*k,.6,'bone')
    x,y,a=at(J,1,.45);x+=1.2                                   # dragon skull, looking along the arrow
    b.b(1,x+1,y+.4,3.6,3.4,4.2,'bone',-22.5);b.b(1,x+2.1,y+1.8,3.4,1,4.6,'horn',-45)
    b.b(1,x+4.1,y+.1,3.8,1.9,3,'bone',22.5);b.b(1,x+5.6,y+.1,1.2,1.3,2.4,'horn',22.5);b.b(1,x+3.3,y-2.1,4,.9,2.7,'bone',45)
    for z in(5.75,10.25): b.b(1,x+2.2,y+.7,1.3,1,.5,'lava',-22.5,z=z)
    for k in range(3):
        for z in(6.8,9.2): b.b(1,x+3.3+k*.95,y-1-.3*k,.5,1.3,.45,'tooth',0,z=z)
    b.b(1,x+3,y-1.3,2,.7,1.5,'lava',45)
    for z in(6,10): b.curl(1,x+.2,y+2,-22.5,2,22.5,4,1.5,.6,'horn',z=z)
    x,y,a=J[-1];b.b(0,x,y,2,1.1,2.3,'metal',0);b.curl(0,x,y,0,1.3,-22.5,3,1.4,.6,'tooth');b.string(x,y);return b
def tide():
    b=Bow({'skin':('36101a 641c24 962a2c c4453c e98468','skin'),'suck':('7d4a44 b57e6c d8ad92 f0d3b8 fff2dc','gem'),'iron':('16171c 2a2c33 43464e 646a70 9aa39f','plate'),'wood':('2b1d14 4a3320 6e4f2f 957143 c09a62','wood'),'gold':('6a4310 a6721c dba530 f7d463 fff4b4','gem'),'tooth':BONE,'wrap':LEATHER,'metal':('16171c 2a2c33 43464e 646a70 9aa39f','plate'),'string':STR});grip(b,'wrap')
    J=b.limb(0,8,3.4,[(4.4,-22.5,2.7,3),(5,0,2.3,2.6),(5.4,22.5,1.9,2.2),(4.6,45,1.6,1.8)],'wood')
    for i in(1,2,3): x,y,a=J[i];b.b(0,x,y,3.4-.35*i,1.2,3.7-.35*i,'iron',a)
    for side,k in((1,1),(-1,.85)):
        b.coil(side,J,.1,1.9,4,1.7,'skin',3.5,3.3,'suck')
        x,y,a=at(J,1,.85);T=b.curl(side,x+1.2,y,-67.5,1.9*k,22.5,3,2.1*k,1.8*k,'skin',d=1.1);x,y,a=T[-1];T+=b.curl(side,x,y,0,1.8*k,-45,6,1.7*k,.7,'skin',d=1.1)[1:]
        for i,(X,Y,A) in enumerate(T[1:-1]): r=math.radians(A);w=1.1-.09*i;b.b(side,X+math.cos(r)*(1.1-.09*i),Y+math.sin(r)*(1.1-.09*i),.6,w,w,'suck',A)
    b.box(10.2,0,1.6,3.4,3.4,'iron');b.box(11,0,1,2.2,3.6,'gold',45);b.box(11.1,0,1.2,1.7,.7,'iron')
    for i,t in((2,.3),(2,.75),(3,.3)): x,y,a=at(J,i,t);b.curl(0,x-.9,y,67.5,1.1,-22.5,2,.9,.5,'tooth')
    x,y,a=J[-1];b.b(0,x,y,2,1,2.1,'iron',0);b.string(x+.1,y);return b
def frost():
    b=Bow({'fur':('5f8fa4 93bccb c4e2ea e4f5f8 ffffff','fur'),'hide':('08163a 0f2f62 1b5488 3a80b0 7db6d4','scale'),'ant':('3a2a22 5e4636 87694f b0906e d6bc98','horn'),'ice':('155a96 2f8fd0 5fc2f0 a4e6ff f0fdff','gem'),'eye':('b07a10 f0c020 ffee50 fffbb0 ffffff','glow'),'mouth':('3e1016 6e2227 9c3b3b c86257 f0a08c','skin'),'tooth':BONE,'metal':STEEL,'wrap':LEATHER,'string':('7fb4c8 a9d3e0 cdeaf2 e6f7fb ffffff','wrap')});grip(b)
    J=b.limb(0,8,3.4,[(4.6,-22.5,2.8,3.1),(5.6,-22.5,2.6,2.9),(5.6,22.5,2.2,2.5),(4.8,45,1.7,2)],'hide')
    for i,n in((0,3),(1,3),(2,3),(3,1)):
        for k in range(n):
            x,y,a=at(J,i,(k+.4)/n);b.b(-1 if i==1 else 0,x+1.5-.15*i,y,1.9-.2*i,2.7-.2*i,4.2-.5*i-.4*(k%2),'fur',a-22.5 if k%2 else a-45)
            if i<2: b.b(0,x-1.3,y,.9,2,2.8,'fur',a+22.5)
    x,y,a=at(J,1,.3);x+=2.8                                   # the beast's face on the upper limb
    b.b(1,x,y+.3,5,5.6,4.8,'fur',0);b.b(1,x+.9,y+.1,4.2,3.4,5.2,'hide',0);b.b(1,x+.7,y+2.3,4.8,1.3,5.5,'fur',22.5)
    b.b(1,x+1.6,y-1.7,3.6,1.7,5.4,'mouth',0);b.b(1,x+1.2,y-3.3,3.8,1.6,5,'fur',0);b.b(1,x+.6,y-4.5,2.2,1.4,3.4,'fur',0)
    for z in(5.25,10.75):
        b.b(1,x+1.5,y+.7,1.7,.9,.5,'eye',-22.5,z=z)
        for dx,h in((.4,1),(1.5,.8),(2.7,1.5)): b.b(1,x+dx,y-1.2,.6,h,.5,'tooth',0,z=z)
    for z,q in((5.9,-1),(10.1,1)):
        T=b.curl(1,x+.4,y+2.2,-45,2,22.5,4,1.5,.9,'ant',z=z);b.curl(1,*T[1][:2],-67.5,1.7,22.5,2,1,.6,'ant',z=z+q*.4);b.curl(1,*T[2][:2],-45,1.7,22.5,2,.9,.5,'ant',z=z+q*.4)
    for i,t,L,w,a in((0,.7,4,2.3,-67.5),(1,.35,4.6,2.4,-67.5),(1,.95,4.2,2.1,-45),(2,.55,3.4,1.7,-45)): x,y,_=at(J,i,t);X,Y=b.seg(-1,x+1.2,y,L*.75,a,w,w,'ice');X,Y=b.seg(-1,X,Y,1.7,a+22.5,w*.65,w*.65,'ice');b.seg(-1,X,Y,1.3,a+45,w*.35,w*.35,'ice')
    for i,t in((2,.65),(3,.3)): x,y,_=at(J,i,t);X,Y=b.seg(0,x+1,y,2.2,-22.5,1.3,1.3,'ice');b.seg(0,X,Y,1.3,-22.5,.7,.7,'ice')
    x,y,a=J[3];b.b(0,x,y,2.9,1,3.2,'metal',45)
    x,y,a=J[-1];b.b(0,x,y,2,1.1,2.2,'metal',0);b.curl(0,x,y,0,1.5,-22.5,2,1.3,.7,'ice');b.string(x+.1,y);return b
def thorn():
    b=Bow({'vine':('1c1f12 35340f 50541f 767a38 a5a75c','horn'),'leaf':('14290c 26460f 3f6a1c 65912e 9fc257','feather'),'pet':('5b1240 9a2468 d2479a f27fc0 ffc6e4','feather'),'thorn':('2b0430 55133f 7e2f78 ab6fbc e2bdf0','gem'),'core':('a04a10 e08a24 ffc658 ffe9a0 fffbe0','glow'),'wrap':('1b2a12 32481a 4e6b26 758f3c a9b968','wrap'),'metal':('2b0430 55133f 7e2f78 ab6fbc e2bdf0','plate'),'string':('6c8a4a 92ae66 b4cb88 d3e2ae f0f6d8','wrap')});grip(b,col='vine')
    J=b.limb(0,8,3.4,[(4.8,-22.5,2.4,2.6),(4.4,-45,2.2,2.4),(4.8,22.5,2,2.2),(4.6,45,1.6,1.8),(2.6,22.5,1.2,1.4)],'vine')
    for i,n in((0,2),(1,2),(2,3),(3,2)):                        # second vine wound round the first
        for k in range(n): x,y,a=at(J,i,(k+.5)/n);b.b(0,x,y,3.4-.3*i,.95,3-.25*i,'wrap',a+(45 if k%2 else 22.5))
    for i,t,L,a in((0,.4,2.6,-90),(1,.9,3,-67.5),(2,.35,2.8,-67.5),(2,.8,2.4,-45),(3,.4,2,-45)): x,y,_=at(J,i,t);X,Y=b.seg(-1,x+.8,y,L*.6,a,1.4,1.4,'thorn');b.seg(-1,X,Y,L*.6,a+22.5,.7,.7,'thorn')
    for i,t in((2,.55),(3,.2),(3,.8)): x,y,_=at(J,i,t);b.curl(1,x+.8,y,-67.5,1.3,22.5,2,1.2,.6,'thorn')
    for i,t,s,a in((0,.6,1,-67.5),(2,.5,0,45),(3,.4,0,67.5),(1,.4,-1,-22.5)): x,y,_=at(J,i,t);b.plume(s,x,y,4.2,a,2.4,.5,'leaf',z=9);b.plume(s,x,y,3.4,a-22.5,2,.5,'leaf',z=7)
    x,y,a=J[2];x+=.6                                             # void blossom in full bloom
    for k in range(8): 
        for q in(1,-1): b.plume(1,x,y,5.2 if k%2 else 4.1,k*45,2.8,.6,'pet',z=8+q*(1.4 if k%2 else 2.1))
    b.b(1,x,y,2.2,2.2,5.4,'core',45);b.b(1,x,y,2.6,2.6,4.8,'thorn',0)
    x,y,a=J[2];b.b(-1,x+.7,y,2.6,2.6,3,'pet',45);b.b(-1,x+1.5,y+.7,1.7,1.7,2.2,'thorn',45)
    x,y,a=J[-1];b.curl(0,x,y,0,1.3,-45,3,1.1,.5,'thorn');b.string(x,y-.3);return b
def moth():
    b=Bow({'rib':('0c0d20 1d1a3c 322b60 50458c 7d74bc','horn'),'pet':('1b1746 322579 4a3fa0 6b6cc4 a5c8ec','feather'),'pale':('3f5f96 6c8abc 98bade c8e2f6 ffffff','feather'),'moon':('4a7ac0 80b4ea b8e0ff e4f7ff ffffff','glow'),'vein':('3a1a48 6a2c70 a04a96 d27fba f6bfe0','glow'),'wrap':('1a1330 32244f 4c3a72 6f5b98 a08dc4','wrap'),'metal':('3a4668 5f7096 8b9dbe b9c9e0 eef5ff','plate'),'string':('7a86c0 9eabdb c0cdf0 dde6fb ffffff','wrap')});grip(b)
    J=b.limb(0,8,3.4,[(4.6,-45,2.4,2.6),(4.8,0,2.2,2.4),(4.8,22.5,2,2.2),(5.4,45,1.6,1.8)],'rib')
    for i in range(4): x,y,a=at(J,i,.5);b.b(0,x,y,.7,3.8,2.9-.25*i,'vein',a)
    # crescent of layered petals
    for k,(i,t,L,a) in enumerate(((0,.5,4.4,-90),(1,.05,5.6,-67.5),(1,.55,6.2,-45),(2,.05,6,-45),(2,.55,5.2,-22.5),(3,.1,4.6,-22.5),(3,.55,3.6,0))):
        x,y,_=at(J,i,t);b.plume(0,x+.4,y,L*1.15,a,3.3-.2*k,.7,'pet',z=8+(.7 if k%2 else -.7),bend=22.5);b.plume(0,x+.4,y,L*.7,a,1.7-.1*k,2.4,'pale',z=8,bend=22.5)
    x,y,a=J[1];b.ring(1,x,y,2.7,.8,1.6,'metal');b.b(1,x,y,2.7,2.7,3.5,'moon',45);b.b(1,x,y,1.1,1.7,4,'rib',0)
    b.b(-1,x,y,2.5,2.5,3.2,'metal',45);b.b(-1,x,y,1.4,1.4,3.8,'moon',45)
    x,y,a=J[-1];b.curl(0,x,y,22.5,1.5,-45,4,1.2,.5,'rib');b.b(0,x+.2,y,1.7,1.7,2,'metal',45);b.string(x,y);return b
def sun():
    b=Bow({'wood':('1c120e 38221a 5a3826 7f5438 aa7a52','wood'),'mask':('8a7a62 b9a888 ddd0b2 f4ecd6 ffffff','bone'),'gold':('6b3c0c a8681a dea032 f8d05c fff3ae','plate'),'red':('561a10 8a2c14 b84a1e dc7432 f7ab62','feather'),'cream':('9a7a40 c9a860 e8d090 f8ebc0 fffcec','feather'),'sun':('c06010 f09820 ffcc40 fff08d ffffff','glow'),'black':('0c0b0d 1c1a1d 302c2f 4a4446 6e6666','plate'),'wrap':LEATHER,'metal':('6b3c0c a8681a dea032 f8d05c fff3ae','plate'),'string':STR});grip(b)
    J=b.limb(0,8,3.4,[(4.8,-22.5,2.6,2.8),(5,0,2.4,2.6),(5.2,22.5,2,2.2),(5,45,1.6,1.8)],'wood')
    for i,t in((0,.2),(1,.95),(2,.5),(3,.1),(3,.65)): x,y,a=at(J,i,t);b.b(0,x,y,3.3-.35*i,1,3.5-.35*i,'gold',a)
    x,y,a=at(J,1,.2);x+=.5
    for k,ang in enumerate((-135,-112.5,-90,-67.5,-45,-22.5,0)): b.plume(1,x,y,8 if k%2 else 7,ang,2.4,.6,'red' if k%2 else 'cream',z=8+(.5 if k%2 else -.5))
    b.ring(1,x,y,3.1,1,2.2,'gold')
    for dy,w,h,d in((1.7,5,1.5,3.8),(.3,4.2,1.7,4),(-1.2,3,1.6,3.8),(-2.6,1.9,1.5,3.6),(-3.8,1,1.3,3.2)): b.b(1,x+.4,y+dy,w,h,d,'mask',0)
    b.b(1,x+.4,y+2.8,3.4,.9,4.2,'gold',0);b.b(1,x+.4,y-.2,.7,5.4,4.4,'black',0)
    for z in(5.9,10.1):
        for q in(-1,1): b.b(1,x+.4+1.25*q,y+.6,1.7,.7,.5,'black',22.5*q,z=z);b.b(1,x+.4+1.2*q,y+.6,.6,.35,.8,'sun',22.5*q,z=z);b.b(1,x+.4+1.1*q,y-.8,.5,1.3,.5,'red',-22.5*q,z=z)
    for i,t,L,a in((0,.7,4,-90),(1,.2,5,-67.5),(1,.7,5,-45),(2,.2,4.4,-45),(2,.7,3.6,-22.5)): xx,yy,_=at(J,i,t);b.plume(-1,xx+.6,yy,L*1.2,a,2.3,.6,'red',bend=22.5);b.plume(-1,xx+.6,yy,L*.75,a,1.3,1.6,'cream',bend=22.5)
    for i,t in((2,.3),(2,.8),(3,.35)): xx,yy,_=at(J,i,t);b.plume(1,xx+.6,yy,4,-45,1.9,.6,'red',bend=22.5)
    x,y,a=J[1];b.b(-1,x+.4,y,2.6,2.6,3.6,'gold',45);b.b(-1,x+.4,y,1.3,1.3,4.2,'sun',45)
    x,y,a=J[-1];b.b(0,x,y,2,1.2,2.2,'gold',0);b.b(0,x+.1,y+1.1,1.2,1.2,1.2,'sun',45);b.string(x+.1,y);return b
def reef():
    b=Bow({'stone':('26262c 40424a 5f6269 84888d b4babb','plate'),'shell':('5d5644 82745c a99474 cdb794 efdcb8','scale'),'or':('5e231c 97412f cf6a48 f09a66 ffd3a0','skin'),'pk':('4e1230 83204a b83266 e4628a ffaebc','skin'),'polyp':('a86a54 dba078 ffd0a0 fff0d0 ffffff','gem'),'aqua':('0f4c58 1f7f88 40b8b4 86e4d4 dffff4','glow'),'wrap':('123038 1f4c54 306f74 4c9894 84c4b8','wrap'),'metal':('26262c 40424a 5f6269 84888d b4babb','plate'),'string':STR});grip(b)
    J=b.limb(0,8,3.4,[(4.2,-45,3,3.3),(5.2,0,2.7,3),(5.8,22.5,2.2,2.5),(4.8,45,1.7,2)],'stone')
    for i,n in((0,1),(1,2),(2,2),(3,1)):
        for k in range(n): x,y,a=at(J,i,(k+.5)/n);b.b(0,x+.7,y,2.7-.35*i,2.3,3.8-.4*i,'shell' if (i+k)%2 else 'stone',a+(22.5 if k%2 else -22.5))
    for i in(0,1,2): x,y,a=at(J,i,.92);b.b(0,x,y,3-.4*i,.8,3.6-.4*i,'aqua',a)
    def coral(side,x,y,a,L,m,z=8,w=1.4):
        T=b.curl(side,x,y,a,L,22.5,3,w,w*.7,m,z=z);b.b(side,*T[-1][:2],w*.95,w*.95,w*.95,'polyp',45,z=z)
        q=b.curl(side,*T[1][:2],a-22.5,L*.85,0,2,w*.75,w*.6,m,z=z);b.b(side,*q[-1][:2],w*.8,w*.8,w*.8,'polyp',45,z=z)
    for args in((1,.1,-90,2.3,'or',8.6,1.6),(1,.7,-67.5,2.6,'pk',7.4,1.6),(2,.35,-45,2.2,'or',8.5,1.35),(2,.9,-45,1.6,'pk',7.7,1.1)): i,t,a,L,m,z,w=args;x,y,_=at(J,i,t);coral(1,x+1,y,a,L,m,z,w)
    for args in((0,.8,-90,1.9,'pk',8.5,1.5),(1,.6,-67.5,1.9,'or',7.5,1.3),(2,.4,-45,1.6,'pk',8.4,1.1)): i,t,a,L,m,z,w=args;x,y,_=at(J,i,t);coral(-1,x+1,y,a,L,m,z,w)
    x,y,a=J[-1];b.b(0,x,y,2.2,1.6,2.4,'stone',0);b.b(0,x,y,1.2,1.2,2.9,'aqua',45);b.string(x+.1,y);return b
def eclipse():
    b=Bow({'scale':('08080c 16151d 262430 3d3a4c 676280','scale'),'bone':('1a1822 34303f 555064 7c778c b0abc0','horn'),'web':('1c0c2c 401c64 6a319a 9850cc c890f0','web'),'eye':('7a18b0 b83af0 e07cff f6c4ff ffffff','glow'),'metal':('0d0c12 201e29 383544 575267 8a849c','plate'),'wrap':('150c1a 281a30 40294a 5d416a 87669a','wrap'),'claw':('3a3644 625d70 918ca0 c2bece f2f0f8','bone'),'string':('5a3a78 8258a6 a67ccc c8a4e6 ecd8fb','wrap')});grip(b)
    J=b.limb(0,8,3.4,[(4.6,-45,2.8,3.1),(5.4,-22.5,2.6,2.9),(5.8,22.5,2.2,2.5),(5.4,45,1.8,2),(2,0,1.4,1.6)],'scale')
    for i,n in((0,2),(1,3),(2,3),(3,3)):
        for k in range(n): x,y,a=at(J,i,(k+.4)/n);b.b(0,x-.5,y,2.7-.25*i,2.3,3.8-.4*i,'scale',a+22.5);
    # wing: finger bones with torn membrane between them, folded back along the limb
    for side,s in((1,1),(-1,.82)):
        root=[(0,.8),(1,.45),(1,.95),(2,.5),(2,.95)];ang=[-90,-67.5,-45,-22.5,0];ln=[5,6.6,7,6.2,4.6]
        for k,((i,t),a,L) in enumerate(zip(root,ang,ln)):
            x,y,_=at(J,i,t);X,Y=b.seg(side,x+.8,y,L*s,a,.95,1.2,'bone');b.curl(side,X,Y,a+22.5,1.1,22.5,2,.8,.45,'claw')
            if k<4:
                for q in(0,1): b.seg(side,x+1.1+q*1.2,y+.9+q*.9,L*s*(.9-.2*q),a+22.5*q*(1 if k%2 else .99999)//22.5*22.5,2.2,.35,'web',z=8+.15*q)
    x,y,a=J[1];b.b(1,x+1,y,3.2,3,4.2,'scale',-22.5);b.b(1,x+3.2,y-.5,2.6,1.8,3,'scale',0);b.b(1,x+3,y-1.7,2.6,.7,2.6,'metal',22.5)  # dragon head
    for z in(5.8,10.2): b.b(1,x+1.8,y+.4,1.7,.7,.5,'eye',22.5,z=z);b.curl(1,x-.2,y+1.2,22.5,1.5,22.5,3,1.1,.5,'claw',z=z)
    b.b(-1,x+.6,y,2.4,2.4,3.8,'metal',45);b.b(-1,x+.6,y,1.2,1.2,4.4,'eye',45)
    x,y,a=at(J,3,.98);b.b(0,x,y,2.2,1,2.4,'metal',45);x,y,a=J[-1];b.curl(0,x,y-.4,-22.5,1.2,-45,2,1.1,.5,'claw');b.string(x+.1,y-.6);return b
def aurora():
    b=Bow({'sea':('151623 2a3050 40455d 5a7a86 9fc0bc','scale'),'brz':('1c3a3c 36605f 5e918d 88bbbe d2f0ea','plate'),'pale':('698786 8aa6a4 aac1c0 cddcdb f4fbfa','plate'),'snake':('1b2a56 2f479a 4c63ab 6f90de b0ccff','scale'),'bolt':('3a68d0 64a7ec 99d4fb d4f2ff ffffff','glow'),'eye':('1c9a80 4cd8b8 8ff1d7 d4fff2 ffffff','glow'),'wrap':('151623 262a44 3d4462 5a6688 8898b4','wrap'),'metal':('1c3a3c 36605f 5e918d 88bbbe d2f0ea','plate'),'tooth':BONE,'string':('5fa0d8 8cc4f0 b4defc d8f0ff ffffff','wrap')});grip(b)
    J=b.limb(0,8,3.4,[(4.4,-22.5,2.7,3),(5.2,-22.5,2.5,2.8),(5.8,22.5,2.1,2.4),(5.2,45,1.7,2)],'sea')
    for i,t in((0,.55),(1,.6),(2,.45),(3,.4)): x,y,a=at(J,i,t);b.b(0,x+.4,y,3.2-.35*i,2.6,3.5-.35*i,'pale' if i%2 else 'brz',a);b.b(0,x+.4,y,1,1.5,4-.35*i,'bolt',a)
    # storm serpents rising from the limbs, jaws forward
    for side,k,i,t in((1,1,1,.7),(-1,.85,0,.95)):
        b.coil(side,J,.1 if side>0 else 1.2,1.6 if side>0 else 3,3,1.6,'snake',3.5,3.4,'bolt')
        x,y,a=at(J,i,t);T=b.curl(side,x+1,y,-90,1.6*k,22.5,4,2*k,1.7*k,'snake');x,y,a=T[-1];T+=b.curl(side,x,y,-22.5,1.5*k,-22.5,2,1.7*k,1.7*k,'snake')[1:]
        for X,Y,A in T[1:]: r=math.radians(A);b.b(side,X-math.cos(r)*1.0*k,Y-math.sin(r)*1.0*k,1,.9,.5,'bolt',A+45)
        x,y,a=T[-1];b.b(side,x+.7,y+.2,3*k,2.3*k,3*k,'snake',0);b.b(side,x+2.9*k,y+.6,2.5*k,1.2*k,2.3*k,'snake',0);b.b(side,x+2.5*k,y-1.1,2.6*k,.8*k,2.1*k,'snake',22.5)
        for z in(8-1.6*k,8+1.6*k): b.b(side,x+1.1,y+.8,1.1*k,.7*k,.4,'eye',0,z=z)
        for z in(7.3,8.7): b.b(side,x+3.7*k,y-.3,.45,1.3*k,.45,'tooth',0,z=z)
        b.b(side,x-.7,y+1.2,1.4,1,3.4,'bolt',45)
    x,y,a=J[2];b.ring(1,x-.4,y,2.6,.7,1.3,'brz');b.b(1,x-.4,y,2,2,3.4,'eye',45)
    b.b(-1,x-.2,y,2.4,2.4,3.5,'brz',45);b.b(-1,x-.2,y,1.1,1.1,4,'eye',45)
    x,y,a=at(J,3,.05)
    for k in range(4): b.b(-1,x+1.5+(k%2)*.1,y-1.2-1.3*k,1.1 if k%2 else .5,1.6,.5 if k%2 else 1.1,'brz',0)              # Ceraunus chain
    x,y,a=J[-1];b.b(0,x,y,2,1.2,2.2,'brz',0);X,Y=b.seg(0,x,y,2,-22.5,1.2,1.2,'bolt');b.seg(0,X-.2,Y,1.5,22.5,.7,.7,'bolt');b.string(x+.1,y);return b
ALL=[ash,iron,reed,ember,tide,frost,thorn,volt,moth,sun,reef,eclipse,aurora]
# Size in the hand grows with the grade.
SIZE=dict(ash=.84,iron=.84,reed=.86,ember=.88,tide=.88,frost=.9,thorn=.9,volt=.9,moth=.92,sun=.92,reef=.92,eclipse=.94,aurora=.94)
def display(scale):
    hand={'translation':[0,-2.08,0],'scale':[scale]*3};first={'rotation':[0,67,-8],'translation':[0,1,-2],'scale':[.56]*3}
    return {'gui':{'rotation':[0,-18,-32],'translation':[.4,-.2,0],'scale':[.4]*3},'ground':{'translation':[0,5,0],'scale':[.36]*3},'fixed':{'scale':[.38]*3},
        'thirdperson_lefthand':{'rotation':[0,-90,0],**hand},'firstperson_lefthand':first,'thirdperson_righthand':{'rotation':[0,90,0],**hand},'firstperson_righthand':first}
def main():
    a=argparse.ArgumentParser();a.add_argument('--out',type=Path,default=ASSETS);a.add_argument('--sheet');a=a.parse_args()
    for d in('models/item','textures/item'): (a.out/d).mkdir(parents=True,exist_ok=True)
    for f in ALL: f().save(a.out,f.__name__+'_bow',display(SIZE[f.__name__]))
    if a.sheet: render.sheet([f.__name__+'_bow' for f in ALL],a.out,a.sheet,7,(290,560),12)
if __name__=='__main__': main()
