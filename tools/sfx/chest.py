"""The treasure chest that unlocks Advanced Armament, out of recordings. The user picked this one: "Treasure chest".

usage: python chest.py <folder with the sources listed in SOURCES.md> <output folder>   (needs numpy, scipy and ffmpeg)

The file starts on the tick the chest appears. The times are those of ChestArt: change both or neither.
"""
from punch import *

U=G+'ui-audio/'; RP=G+'rpg-audio/'; CA=G+'casino-audio/'; IF=G+'interface-sounds/'; Z=L+'zu/80-cc0-rpg-sfx/80-CC0-RPG-SFX_0/'; Z1=L+'zu/100-cc0-sfx/100-CC0-SFX_0/'
WM=L+'zu/100-cc0-metal-and-wood-sfx/100-CC0-wood-metal-SFX/'; BF=L+'zu/75-cc0-breaking-falling-hit-sfx/sfx_breaking_and_falling/'
SLAM=6; FIX=(7,8.5,10,11.5); BREAK=(21,32,43,61); STRAIN=(46,50,53.5,56,58,59.6); BOOM=66; OUT=148; END=161
TK=.05; T_=lambda t:t*TK
rng=np.random.RandomState(5)
def pitch(p,a=.02,b=.3):
    y=clip(p)[int(a*R):int(b*R)]; S=abs(np.fft.rfft(y*np.hanning(len(y)),8*R)); f=np.arange(len(S))/8; S[f<150]=0; return f[S.argmax()]
def note(p,hz,length=1.2,t=.45,**k): # a struck bell moved to a real note
    base=pitch(p); r=hz/base; return decay(clip(p,rate=r,length=length,**k),t)
def pour(t0,t1,n,g,src):
    l=[]
    for i in range(n):
        u=i/n; t=t0+(t1-t0)*u+rng.uniform(-.03,.03); p=src[rng.randint(len(src))]; l.append((t,clip(p,rate=rng.uniform(.84,1.12),lo=300),g*(1-.55*u**2)*rng.uniform(.6,1)))
    return l
COINS=[Z+'item_coins_01.ogg',Z+'item_coins_02.ogg',Z+'item_coins_03.ogg',RP+'handleCoins.mp3',RP+'handleCoins2.mp3']; BIG=Z+'item_coins_04.ogg'
def thump(at,g,r=1.0): return [(at,decay(clip(K+'impactPlate_heavy_001.mp3',rate=.62*r,hi=2600),.10),.55*g),(at,decay(clip(O+'ground_slam-4.mp3',rate=.7*r,hi=900),.11),.8*g)]
def chest_sound():
    bell=K+'impactBell_heavy_001.mp3'; N=(261.6,311.1,392.0,523.3); l=[]; b=T_(BOOM); sl=T_(SLAM); out=T_(OUT)
    # heaved up, slammed down
    l+=[(0,clip(Z+'chain_01.ogg',rate=.85,hi=6500),.34),(.05,clip(RP+'creak2.mp3',rate=.7,hi=2600,length=.3),.22),*thump(sl,1.0,.9),(sl,decay(clip(WM+'wood_slam_01.ogg',rate=.7,hi=3200),.16),.95),(sl+.02,clip(Z+'chain_02.ogg',rate=.9,hi=6500),.30)]
    for i,t in enumerate(FIX): l.append((T_(t),clip(Z+'lock_0%d.ogg'%(1+i%3),rate=.8+.05*i,length=.25,hi=6500),.36))
    for i,t in enumerate(BREAK): # the key, the lock, the bell, the lock on the floor
        t=T_(t); last=i==3
        l+=[(t-.34,clip(WM+'keys_0%d.ogg'%(2+i),rate=.9,length=.30,hi=6000),.20),(t,clip(O+'unlock-4.mp3',rate=.72-.03*i,hi=5500),.75),(t,clip(WM+'lock_open_01.ogg',rate=.8,hi=6000,length=.35),.45),
            (t,note(bell,N[i],1.9 if not last else 1.2,.55 if not last else .30),.85+.08*i),(t,note(O+'chime-1.mp3',N[i]*4,1.0,.25),.15),*thump(t,.7+.28*last)]
        if not last: l+=[(t+.10,clip(Z+'chain_0%d.ogg'%(1+i),rate=.9,hi=5500,length=.5),.20),(t+.62,decay(clip(BF+'bfh1_metal_falling_0%d.ogg'%(1+i),rate=.8,hi=4500),.18),.15)]
    for n,t in enumerate(STRAIN): # the lid straining on the last lock, closer and closer together
        l+=[(T_(t),clip(RP+('creak3.mp3' if n%2 else 'creak1.mp3'),rate=.66+.035*n,hi=2600,length=.26),.075+.022*n),*thump(T_(t),.15+.05*n,.8+.03*n),(T_(t),clip(WM+'wood_cracking_0%d.ogg'%(1+n%4),rate=.8,hi=3500,length=.14),.045+.012*n)]
    # a held breath, then everything
    l+=[(b,decay(clip(FS+'firework-4.mp3',rate=.62,length=1.4,hi=3600),.30),1.25),(b,decay(clip(O+'ground_slam-4.mp3',rate=.55),.22),1.15),(b,decay(clip(WM+'wood_slam_03.ogg',rate=.62,hi=3000),.15),.8),(b+.02,clip(Z+'chain_03.ogg',rate=.9,hi=6000),.30),
        (b,decay(clip(Z1+'gong_02.ogg',rate=.62),.8),.75),(b,note(bell,130.8,2.4,.9),.9)]
    for i,hz in enumerate((1046.5,1244.5,1568,2093,2489,3136)): l.append((b+.16+i*.07,note(O+'chime-1.mp3',hz,1.5,.5),.26))
    l+=[(b+.10,clip(BIG,rate=.74),.85),(b+.85,clip(BIG,rate=.82),.7),(b+1.7,clip(BIG,rate=.78),.45)]+pour(b+.1,b+3.1,30,.38,COINS)+pour(b+3.15,b+4.0,5,.10,COINS)
    # the lid comes down, the chest goes
    s=out+.12; l+=[(s-.10,clip(RP+'creak1.mp3',rate=.9,hi=2600,length=.14),.16),(s,decay(clip(WM+'wood_slam_02.ogg',rate=.72,hi=3200),.15),.85),*thump(s,.6),(s,clip(RP+'metalLatch.mp3',rate=.72,length=.3,hi=5000),.3),(out+.28,clip(Z+'chain_01.ogg',rate=.8,hi=5000,length=.45,fade=.2),.16)]
    return l
if __name__=='__main__':
    y=mix(T_(END)+.35,*chest_sound()); t=np.arange(len(y))/R; h0=T_(BREAK[3])+.10; b=T_(BOOM)
    duck=np.where((t>h0)&(t<b-.002),1-.86*np.clip((t-h0)/.09,0,1),1.0) # a held breath before the lid
    y=level(drive(y*duck/abs(y).max()*1.35,1.15),-12.5)
    subprocess.run(['ffmpeg','-y','-v','error','-f','f32le','-ar',str(R),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',sys.argv[2].rstrip('/')+'/chest.ogg'],input=y.astype('<f4').tobytes(),check=True)
    print('chest %.2f s, %d recordings'%(len(y)/R,len(USED)))
