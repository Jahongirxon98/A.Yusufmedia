"""Kulgili va o'tish tovushlari: hammasi matematik sintez."""
import numpy as np, sys, os, subprocess, json, wave
from scipy.signal import butter, sosfilt
O=sys.argv[1]; os.makedirs(O,exist_ok=True); SR=48000; rng=np.random.default_rng(5)
t=lambda d: np.arange(int(d*SR))/SR
no=lambda d: rng.uniform(-1,1,int(d*SR))
def f(x,lo=None,hi=None):
    if lo: x=sosfilt(butter(2,lo,'hp',fs=SR,output='sos'),x)
    if hi: x=sosfilt(butter(2,hi,'lp',fs=SR,output='sos'),x)
    return x
def sw(d,a,b,k=1.): u=t(d); fr=a*(b/a)**((u/d)**k); return np.sin(2*np.pi*np.cumsum(fr)/SR)
e=lambda d,k: np.exp(-t(d)*k)
def tone(d,h,k=6,harm=(1,.4,.2)): return sum(a*np.sin(2*np.pi*h*(i+1)*t(d)) for i,a in enumerate(harm))*e(d,k)
def seq(parts,d):
    o=np.zeros(int(d*SR))
    for s,x in parts:
        i=int(s*SR); m=min(len(x),len(o)-i); 
        if m>0:o[i:i+m]+=x[:m]
    return o
def brass(d,h,vib=0): u=t(d); ph=2*np.pi*h*u+vib*np.sin(2*np.pi*5.5*u); return sum(np.sin(k*ph)/k for k in range(1,12))*np.minimum(1,u*30)*np.minimum(1,(d-u)*12)
click=lambda k=1500: f(no(.03),k)*e(.03,160)
S={
'boom':(np.tanh(3*(sw(1.4,110,28,.5)*e(1.4,2.6)+.7*f(no(1.4),None,900)*e(1.4,4)+.4*f(no(1.4),2000)*e(1.4,22))),'Portlash','Взрыв'),
'suspense':(seq([(0,brass(1.6,65.4)*.5+brass(1.6,69.3)*.45),(0,sw(1.6,55,50)*.8*e(1.6,1))],1.9),'Taranglik','Напряжение'),
'buzzer':(np.sign(np.sin(2*np.pi*110*t(.8)))*.5+np.sign(np.sin(2*np.pi*117*t(.8)))*.4,'Xato','Ошибка'),
'correct':(seq([(0,tone(.5,1046)),(.13,tone(.9,1568,4))],1.1),'To‘g‘ri','Верно'),
'boing':(np.sin(2*np.pi*np.cumsum(170+260*np.exp(-t(.9)*3)*(1+.5*np.sin(2*np.pi*13*t(.9))))/SR)*e(.9,3.4),'Sakrash','Пружина'),
'cash':(seq([(0,click(3000)*2),(.06,click(2500)*2),(.12,tone(.9,2093,5)),(.17,tone(.9,2637,5)),(.2,tone(.8,3136,6)*.6)],1.2),'Kassa','Касса'),
'ding':(tone(1.2,1318,3.5,(1,.5,.25,.12)),'Qo‘ng‘iroq','Звонок'),
'tada':(seq([(0,sum(brass(.18,x) for x in(261,329,392))*.4),(.22,sum(brass(1.3,x,.12) for x in(261,329,392,523))*.4),(.22,f(no(1.4),5000)*e(1.4,3)*.5)],1.7),'Ta-da!','Та-да!'),
'hit':(np.tanh(2.5*seq([(0,sw(.9,200,45,.4)*e(.9,5)),(0,f(no(.4),800)*e(.4,16)),(0,brass(.7,98)*e(.7,4)*.6)],1.1)),'Zarba','Удар'),
'pop':(sw(.12,380,1250,.7)*e(.12,18),'Pop','Поп'),
'typing':(seq([(x,click(1200+rng.uniform(0,1500))*rng.uniform(.6,1)) for x in np.cumsum(rng.uniform(.06,.16,18))],2.4),'Klaviatura','Клавиатура'),
'message':(seq([(0,tone(.25,880,14)),(.12,tone(.5,1320,9))],.7),'Xabar','Сообщение'),
'count':(seq([(0,tone(.3,660,9)),(1,tone(.3,660,9)),(2,tone(.9,1320,4))],2.9),'3-2-1','3-2-1'),
'heart':(seq([(x+y,sw(.22,75,42)*e(.22,12)*g) for x in(0,.85,1.7) for y,g in((0,1),(.2,.75))],2.4),'Yurak','Сердце'),
'scratch':(seq([(0,f(no(.16),600,5000)*np.sin(np.pi*t(.16)/.16)),(.17,sw(.22,1800,260)*f(no(.22),400,6000)*np.sin(np.pi*t(.22)/.22)*1.6)],.5),'Plastinka','Скретч'),
'beep':(np.sin(2*np.pi*1000*t(.35))*.7,'Bip','Бип'),
'glitch':(np.repeat(rng.uniform(-1,1,700),48)[:int(.7*SR)]*(np.sin(2*np.pi*23*t(.7))>0),'Glitch','Глитч'),
'sad':(seq([(0,brass(.32,311,.1)),(.36,brass(.32,293,.1)),(.72,brass(.32,277,.1)),(1.08,brass(1.1,261,.55))],2.3),'Afsus','Фейл'),
'whoosh':(f(no(.6),500,4500)*np.sin(np.pi*t(.6)/.6)**2*1.5,'Vjiq','Вжух'),
'whooshlow':(f(no(.9),120,1200)*np.sin(np.pi*t(.9)/.9)**2*2,'Shamol','Свист'),
'drumroll':(seq([(x,f(no(.09),180,5000)*e(.09,40)*(.35+.65*x/2)) for x in np.arange(0,2,.045)]+[(2.05,f(no(.7),3000)*e(.7,6)),(2.05,sw(.4,160,60)*e(.4,9)*1.5)],2.8),'Baraban','Дробь'),
'horn':(seq([(x,sum(brass(d,h) for h in(466,587,698))*.4) for x,d in((0,.13),(.17,.13),(.34,.75))],1.15),'Gudok','Гудок'),
'crickets':(sum(np.sin(2*np.pi*h*t(2.4))*(np.sin(2*np.pi*28*t(2.4))>.2)*(np.sin(2*np.pi*1.7*t(2.4)+p)>.1) for h,p in((4300,0),(4650,1.5)))*.35,'Jimjitlik','Сверчки'),
'shutter':(seq([(0,click(2500)*1.4),(.07,f(no(.05),1500)*e(.05,70))],.25),'Kamera','Затвор'),
'riser':(f(no(2),400)*(t(2)/2)**2*.5+sw(2,150,1600,1.4)*(t(2)/2)**2*.6,'Ko‘tarilish','Нарастание'),
'rewind':(np.sin(2*np.pi*np.cumsum(900+700*np.sin(2*np.pi*9*t(.9))+500*t(.9))/SR)*.4+f(no(.9),2000)*.3,'Orqaga','Перемотка'),
}
L=[]
for k,(x,uz,ru) in S.items():
    x=np.asarray(x,float); x=x/max(1e-6,abs(x).max())*.82; m=min(400,len(x)//8); x[:m//4]*=np.linspace(0,1,m//4); x[-m:]*=np.linspace(1,0,m)
    w=wave.open('/tmp/s.wav','wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype('<i2').tobytes()); w.close()
    subprocess.run(['ffmpeg','-y','-v','error','-i','/tmp/s.wav','-c:a','libopus','-b:a','64k',f'{O}/{k}.ogg'],check=True)
    L.append(dict(id=k,title=dict(uz=uz,ru=ru),file=f'sfx/{k}.ogg',durationUs=int(len(x)/SR*1e6)))
json.dump(dict(sfx=L),open(f'{O}/katalog.json','w'),ensure_ascii=False,indent=1)
