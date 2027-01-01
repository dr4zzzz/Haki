"""Builds the punch and the looks at the hand out of recordings. No generated tones: those sounded like a cartoon.

usage: python punch.py <folder with the sources listed in SOURCES.md> <output folder>   (needs numpy, scipy and ffmpeg)

The punch file starts on PunchPose.SWING, the wind-up on PunchPose.WIND, a hand file with the look itself.
Everything in one scene lives in one file, so its parts can never drift apart. Seconds count from that start.
"""
import functools, glob, subprocess, sys
import numpy as np
from scipy import signal
from scipy.ndimage import maximum_filter1d as mx

R = 48000
L = sys.argv[1].rstrip("/") + "/"
def load(p,sr=R):
    o=subprocess.run(['ffmpeg','-v','error','-nostdin','-i',p,'-ac','1','-ar',str(sr),'-f','f32le','-'],capture_output=True).stdout
    return np.frombuffer(o[:len(o)//4*4],'<f4').astype(float)
G=L+'gse/package/public/sounds/'; O=G+'opengameart/'; K=G+'impact-sounds/'; S_=G+'sci-fi-sounds/'; FS=G+'freesound/'; W=L+'zu/100-cc0-metal-and-wood-sfx/100-CC0-wood-metal-SFX/'; B=glob.glob(L+'zu/75*')[0]+'/'; M=L+'mg/repo/skills/sound-effects/sfx/'; OW=L+'zu/sound-effects-pack/Owlish Media Sound Effects/'
USED={}
def find(p):
    c=glob.glob(p) or glob.glob(B+'**/'+p,recursive=True) or glob.glob(L+'zu/sound-effects-pack/**/'+p,recursive=True) or glob.glob(W.rstrip('/')+'/**/'+p,recursive=True) or glob.glob(L+'zu/100-cc0-metal*/**/'+p,recursive=True) or glob.glob(L+'zu/ingame*/**/'+p,recursive=True)
    assert c,p; return sorted(c)[0]
@functools.lru_cache(None)
def raw(p):
    f=find(p); USED[f[len(L):]]=1; y=load(f); return y/abs(y).max()
def onset(y,th=.12):
    """Start on the real blow: the sharpest jump in energy, not the swish or handling noise before it."""
    p=signal.sosfilt(signal.butter(2,120,'highpass',fs=R,output='sos'),y)**2; c=np.cumsum(np.concatenate([[0],p])); a,b=int(.008*R),int(.022*R); m=min(len(y),int(1.6*R)); n=np.arange(b,max(b+1,m-a))
    if len(n)<50: return 0
    after=(c[n+a]-c[n])/a; before=(c[n]-c[n-b])/b; score=after*np.minimum(40,after/(before+1e-4*after.max()+1e-12)); first=(c[a]-c[0])/a
    k=n[score.argmax()]
    if first*40>=score.max(): return 0
    return max(0,k-int(.0015*R))
def clip(p,rate=1.0,start=None,length=None,lo=None,hi=None,fade=.03,th=.12,order=2):
    """A recording from its first edge. rate<1 slows it down, which drops the pitch and adds size."""
    y=raw(p); i=onset(y,th) if start is None else int(start*R); y=y[i:]
    if length: y=y[:int(length*rate*R)]
    if rate!=1: n=int(len(y)/rate); y=np.interp(np.arange(n)*rate,np.arange(len(y)),signal.sosfiltfilt(signal.butter(6,min(.98,rate*.98) if rate<1 else .95/rate,output='sos'),y) if rate>1 else y)
    if lo: y=signal.sosfilt(signal.butter(order,lo,'highpass',fs=R,output='sos'),y)
    if hi: y=signal.sosfilt(signal.butter(order,hi,'lowpass',fs=R,output='sos'),y)
    f=int(fade*R); 
    if len(y)>f: y[-f:]*=np.linspace(1,0,f)
    return y/(abs(y).max()+1e-9)
def decay(y,t,hold=0.0): n=np.arange(len(y))/R; return y*np.exp(-np.maximum(0,n-hold)/t)
def swell(y,p=2): return y*np.linspace(0,1,len(y))**p
def mix(length,*layers):
    y=np.zeros(int(length*R))
    for at,x,g in layers:
        i=int(at*R); j=0
        if i<0: j=-i; i=0
        n=min(len(x)-j,len(y)-i)
        if n>0: y[i:i+n]+=g*x[j:j+n]
    return y
def drive(y,k): return np.tanh(k*y)/np.tanh(k)
def eq(y,f,db,q=1.0):
    a=10**(db/40); w=2*np.pi*f/R; al=np.sin(w)/(2*q); c=np.cos(w); b0,b1,b2=1+al*a,-2*c,1-al*a; a0,a1,a2=1+al/a,-2*c,1-al/a
    return signal.lfilter([b0/a0,b1/a0,b2/a0],[1,a1/a0,a2/a0],y)
def limit(y,ceil=.96):
    pk=signal.lfilter([1],[1],abs(y)); n=int(.0015*R); need=np.minimum(1,ceil/np.maximum(mx(abs(y),2*n+1),1e-9)); g=np.empty_like(need); c=1.0; rel=np.exp(-1/(.07*R)); att=np.exp(-1/(.0005*R))
    for i,v in enumerate(need): c=v+(c-v)*(att if v<c else rel); g[i]=c
    return np.clip(y*g,-ceil,ceil)
def loud(y):
    o=subprocess.run(['ffmpeg','-hide_banner','-f','f32le','-ar',str(R),'-ac','1','-i','-','-af','ebur128','-f','null','-'],input=np.concatenate([np.zeros(R),y,np.zeros(R)]).astype('<f4').tobytes(),capture_output=True).stderr.decode()
    return max(float(l.split('M:')[1].split('S:')[0]) for l in o.splitlines() if 'M:' in l and 'S:' in l)
def level(y,target=-13.0):
    y=signal.sosfilt(signal.butter(2,28,'highpass',fs=R,output='sos'),y); y=y/abs(y).max()
    for _ in range(5): z=limit(y); d=target-loud(z); y=y*10**(np.clip(d,-12,4)/20)
    z=limit(y); f=int(.08*R); z[-f:]*=np.linspace(1,0,f); return z

H=.16; BL=H+.075   # contact, then the shockwave as the ink frame lifts
hit=lambda n,**k: clip(L+'oga/audio/oga-hits-punches/hits/hit%02d.mp3.flac'%n,**k)
def whoosh(g=.1,rate=1.0,lo=180,hi=5000): # a real pass-by, its loudest point a hair before the fist lands
    y=clip(O+'whoosh-3.mp3',start=1.02,length=.34,rate=rate,lo=lo,hi=hi,fade=.004); n=int(.155*R); k=abs(signal.convolve(abs(y),np.ones(900)/900,'same')).argmax(); y=y[max(0,k-n):k+60]; y=swell(y/abs(y).max(),1.6); y[-180:]*=np.linspace(1,0,180); return (H-.006-len(y)/R,y,g)
def gate(y,cuts): 
    for a,b in cuts: i,j=int(a*R),int(b*R); y[i:j]*=.03
    return y
def zap(at,g,rate=1.0,hi=9000): return (at,decay(clip(O+'gunshot-3.mp3',rate=rate,lo=500,hi=hi),.014),g)
CLOTH=OW+'Cloth, Rustle/320144__owlstorm__blanket-movement-6.wav'
def clench(): return [(.03,decay(hit(17,rate=.8,hi=1500),.05),.12),(.04,decay(clip('wood_cracking_04.ogg',rate=.8,lo=300,hi=5000),.02),.10),(.075,decay(clip('wood_cracking_02.ogg',rate=.9,lo=300,hi=5000),.015),.07),(.02,clip(CLOTH,length=.16,hi=4000),.04)]
def arcs(at,length,g,rate=.8,fall=.9):
    e=clip(O+'electric-1.mp3',start=2.4,length=min(length,2.4*rate/rate),rate=rate,hi=7500,fade=.3); return (at,decay(e,fall,.25),g)
def surgeB(): # something waking up: a real animal roar, slowed until it is only power
    a=.30; r=clip(O+'roar-2.mp3',rate=.60,length=2.2,lo=70,hi=1600,fade=.6); y=mix(3.4,*clench(),(a,decay(clip(O+'car_crash-2.mp3',rate=.55,hi=3000),.20),.9),(a,decay(clip(S_+'explosionCrunch_000.mp3',rate=.5,hi=1600),.35),.9),(a,decay(r,.9,.3),.50),arcs(a,2.6,.55,.6),zap(a,.9,.6),zap(a+.3,.45,.6),zap(a+.7,.4,.5),zap(a+1.2,.3,.6))
    return drive(y/abs(y).max()*1.6,1.1)
def windB(): # pressure: a real explosion played backwards, sucking in
    x=decay(clip(FS+'firework-4.mp3',rate=.55,length=.9,hi=1800),.30)[:int(.90*R)][::-1]; q=decay(clip(O+'car_crash-2.mp3',rate=.5,hi=900),.3)[:int(.90*R)][::-1]
    y=mix(1.0,(.92-len(x)/R,x,1.0),(.92-len(q)/R,q,.7),(.10,clip(CLOTH,length=.7,rate=.8,hi=3500),.14)); y[int(.925*R):]=0; return y

H=.150; BL=.225; TK=.05
def blow(v):
    r=(1,.96,1.045)[v]; a,b,c=((17,25,28),(14,25,28),(17,15,28))[v]
    w=whoosh(.09); w=(H-.006-len(w[1])/R,w[1],w[2])
    crack=mix(2.0,(H,decay(clip(O+'gunshot-4.mp3',hi=3400,length=.3,rate=r),.05),1.15),(H,decay(hit(a,rate=.78*r),.12),1.0),(H+.002,decay(hit(b,rate=.8*r),.12),.85),(H+.002,decay(hit(12,rate=r),.055),.55),(H,decay(clip(O+'car_crash-2.mp3',rate=.66*r,lo=60,hi=1000),.12),.9))
    cannon=mix(2.0,(H,decay(clip(O+'gunshot-1.mp3',rate=.72*r,length=.5,hi=5200),.09),.9),(H,decay(hit(c,rate=.74*r),.13),.7),(H,decay(clip(O+'ground_slam-4.mp3',rate=.6*r),.18),1.0),
        (H,decay(clip(FS+'firework-4.mp3',rate=.60*r,length=1.3,hi=4200),.10),.45),(BL,decay(clip(FS+'firework-4.mp3',rate=.60*r,length=1.3,hi=4200),.36),1.15),(BL,decay(clip(S_+'explosionCrunch_001.mp3',rate=.62*r,hi=1700),.34),.95),(BL,decay(clip(FS+'firework-2.mp3',rate=.62*r,hi=1400,length=1.0),.24),.55),(BL,decay(clip(S_+'explosionCrunch_000.mp3',rate=.7*r,lo=45,hi=700),.18),.45))
    # the crack gets out of the way just before the ink lifts, so the blast has something to break
    t=np.arange(len(crack))/R; duck=np.where((t>H+.045)&(t<BL),1-.55*np.clip((t-H-.045)/.02,0,1),1.0); both=crack/abs(crack).max()*1.0+cannon/abs(cannon).max()*1.0
    l=[(BL+.05,clip('bfh1_metal_falling_01.ogg',hi=6000,rate=r),.05),(.55,decay(clip(K+'impactPlate_heavy_002.mp3',rate=.72*r),.12),.13),(.55,decay(clip('metal_slam_01.ogg',rate=.75*r,hi=3500),.14),.09),(.66,decay(clip(K+'impactPlate_heavy_001.mp3',rate=.8*r),.07),.045)]
    y=both*duck/abs(both*duck).max()+mix(2.0,w,*l); return drive(y/abs(y).max()*1.7,1.2)
def pressure(): # ends on the exact tick the silence begins, .9 s in
    y=windB(); return np.concatenate([y[int(.025*R):int(.925*R)],np.zeros(int(.02*R))])
E5=O+'electric-1.mp3'
def current(a,b,g0,g1,src=2.9): # heavy current, only while red is on the arm
    n=b-a; e=clip(E5,start=src,length=n,rate=.5,hi=5200,fade=.004)[:int(n*R)]; h=clip(FS+'generator-1.mp3',start=.5,length=n,hi=420,fade=.004)[:int(n*R)]; r=np.linspace(0,1,len(e)); e=e*(g0+(g1-g0)*r); h=h*np.linspace(0,1,len(h))**1.5*.55*g1
    return [(a,e,1),(a,h,1)]
def rise(y=.02): return [(y,clip(CLOTH,length=.34,hi=4200),.05)]
def fist(at,g=1): return [(at-.02,decay(clip('wood_cracking_04.ogg',rate=.8,lo=300,hi=5000),.02),.16*g),(at+.02,decay(clip('wood_cracking_02.ogg',rate=.9,lo=300,hi=5000),.015),.11*g),(at-.03,decay(hit(17,rate=.8,hi=1500),.05),.20*g),(at-.05,clip(CLOTH,length=.16,hi=4000),.05*g)]
k=lambda n:(9+n)*TK
def step(s):
    if s==1: return mix(1.75,*rise(),*current(k(0),k(4),.9,.35),zap(k(0),1,.7),*current(k(6),k(7),.35,.3,1.0),*fist(k(10),.8))
    if s==2: return mix(2.0,*rise(),*current(k(0),k(9),.6,1),zap(k(0),1,.7),zap(k(4),.5,.7),*current(k(13),k(17),.7,.3,1.2),zap(k(13),.5,.6),*fist(k(18.5),.9))
    l=[*rise(),*current(k(0),k(23.9),.45,1),zap(k(0),1,.7),zap(k(7),.5,.7),zap(k(14),.55,.6),zap(k(19),.5,.65),*current(k(25),k(27),.45,.25,.8)]
    if s==3: return mix(2.7,*l,*current(k(29),k(30),.28,.2,1.1),*fist(k(31)))
    return mix(2.7,*l)
def unlock(): # what you picked, started .30 s before the red takes the arm
    return surgeB()
if __name__=='__main__':
    out={}
    for n,y,t in (('punch0',blow(0),-12),('punch1',blow(1),-12),('punch2',blow(2),-12),('windup',pressure(),-15)): out[n]=level(y,t) if n!='windup' else None
    w=pressure(); w=w/abs(w).max(); g=10**((-15-loud(w))/20); w=w*g; n=int(.02*R); m=int(.07*R); w[-n-m:-n]*=np.linspace(1,.34,m); out['windup']=limit(w)   # cuts dead, but never louder than the punch it leads to
    a=[step(s) for s in (1,2,3,4)]; ref=level(a[2],-18); g=abs(ref).max()/abs(a[2]).max()
    for s,y,q in zip((1,2,3),a,(.72,.88,1)): z=limit(y*g*q); z[-3000:]*=np.linspace(1,0,3000); out['hand%d'%s]=z
    u=level(unlock(),-11.5); y=np.zeros(int((k(35)-.30)*R)+len(u)); y[:len(a[3])]+=limit(a[3]*g)[:len(y)]; i=int((k(35)-.30)*R); y[i:]+=u; out['hand4']=limit(y)
    names=dict(windup="punch_wind")
    for n,y in out.items():
        subprocess.run(["ffmpeg","-y","-v","error","-f","f32le","-ar",str(R),"-ac","1","-i","-","-map_metadata","-1","-c:a","libvorbis","-q:a","6",sys.argv[2]+"/"+names.get(n,n)+".ogg"],input=y.astype("<f4").tobytes(),check=True)
        print(n,"%.2f s, %.1f LUFS, peak %.2f"%(len(y)/R,loud(y),abs(y).max()))
