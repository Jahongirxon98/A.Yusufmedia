"""Ramz-film media uchun original instrumental treklar. Kompozitsiyalar shu skriptda yozilgan, tovushlar FluidR3 GM (MIT) dan."""
import mido, random, subprocess, json, sys, os
SF=sys.argv[1]; OUT=sys.argv[2]; os.makedirs(OUT,exist_ok=True)
MAJ=[0,2,4,5,7,9,11]; MIN=[0,2,3,5,7,8,10]; HAR=[0,2,3,5,7,8,11]; HIJ=[0,1,4,5,7,8,10]; DOR=[0,2,3,5,7,9,10]; MIX=[0,2,4,5,7,9,10]
# id, uz, ru, kayfiyat, bpm, tonika, lad, progressiya (daraja), uslub, asboblar (kuy, garmoniya, bas, yostiq), taktlar
T=[
('silk','Ipak yo‘li','Шёлковый путь','travel',96,62,HIJ,[0,0,6,5,0,3,6,0],'orient',(105,15,32,48),20),
('bahor','Bahor nafasi','Дыхание весны','travel',112,67,MAJ,[0,4,5,3],'acoustic',(24,25,33,48),24),
('ufq','Ufq sari','К горизонту','travel',120,60,MAJ,[5,3,0,4],'uplift',(4,0,38,50),26),
('visol','Visol','Встреча','wedding',72,65,MAJ,[0,4,5,2,3,0,3,4],'piano',(0,0,43,48),14),
('oqlibos','Oq libos','Белое платье','wedding',84,60,MAJ,[0,5,3,4],'waltz',(40,0,43,49),24),
('nikoh','To‘y tantanasi','Праздник','wedding',128,62,HAR,[0,3,4,0,5,3,4,0],'folk',(21,15,32,48),28),
('zarba','Zarba','Удар','energy',140,57,MIN,[0,5,2,6],'trap',(80,88,38,90),30),
('neon','Neon','Неон','energy',108,57,MIN,[0,5,2,6],'synth',(81,90,38,89),22),
('raqs','Tungi raqs','Ночной танец','energy',124,59,MIN,[5,6,0,0],'house',(81,4,38,89),26),
('oila','Oila davrasi','В кругу семьи','family',92,65,MAJ,[0,3,0,4],'acoustic',(11,24,32,48),18),
('bolalik','Bolalik','Детство','family',118,60,MAJ,[0,5,3,4],'kids',(75,12,32,45),24),
('onajon','Mehr','Нежность','family',68,62,MAJ,[0,2,3,4],'piano',(0,46,43,48),14),
('lofi','Lo-fi tong','Lo-fi утро','blog',78,58,DOR,[0,3,6,2],'lofi',(4,4,33,89),16),
('qahva','Qahva','Кофе','blog',94,60,MAJ,[1,4,0,5],'bossa',(66,24,32,4),20),
('kunim','Kunim','Мой день','blog',104,64,MIX,[0,6,3,0],'funk',(28,4,36,7),22),
('dasturxon','Dasturxon','Дастархан','food',110,60,HAR,[0,3,4,0],'folk',(15,105,32,48),24),
('kafe','Kichik kafe','Маленькое кафе','food',120,65,MAJ,[0,5,1,4],'swing',(11,26,32,0),24),
('strategiya','Strategiya','Стратегия','business',116,62,MAJ,[0,4,5,3],'corporate',(11,28,33,48),24),
('yangi','Yangi bosqich','Новый этап','business',126,60,MAJ,[3,0,4,5],'uplift',(88,0,38,50),26),
('gala','G‘alaba','Победа','sport',138,62,MIN,[0,5,2,6],'rock',(30,29,34,48),28),
('mashq','Mashg‘ulot','Тренировка','sport',150,64,MIN,[0,0,5,6],'trap',(87,88,38,90),32),
('epik','Buyuk yo‘l','Великий путь','cinema',90,62,MIN,[0,5,2,6,0,3,5,4],'epic',(60,48,43,52),20),
('sir','Sir','Тайна','cinema',80,57,HAR,[0,0,5,4],'suspense',(11,44,43,89),16),
('kulgi','Kulgili','Смешной','meme',126,60,MAJ,[0,4,0,4,3,0,4,0],'comic',(68,45,58,12),26),
('ayyor','Ayyor','Хитрец','meme',108,57,HAR,[0,0,4,0],'comic',(71,45,32,45),22),
('retro','8-bit','8-бит','meme',150,60,MAJ,[0,5,3,4],'chip',(80,80,87,81),32),
]
K,S,H,OH,CL,CR,RI,TL,TH,SH,TB,CO,BO,CB=36,38,42,46,39,49,51,45,48,70,54,63,60,56
def deg(root,sc,d): return root+sc[d%7]+12*(d//7)
def make(t):
    id,uz,ru,mood,bpm,root,sc,prog,style,(pl,ph,pb,pp),bars=t
    R=random.Random(id); q=480; bt=3 if style=='waltz' else 4
    ev=[]  # (tick, ch, note, vel, dur)
    def N(ch,beat,note,vel,dur): ev.append((int(beat*q)+(0 if ch==9 else R.randint(-6,6)),ch,int(note),max(1,min(127,int(vel+R.randint(-5,5)))),int(dur*q)))
    chords=[prog[b%len(prog)] for b in range(bars)]; chords[-1]=0; 
    if chords[-2]==0: chords[-2]=4
    swing=.17 if style in('swing','lofi') else 0
    def tri(d,o=0): return [deg(root,sc,d)+o,deg(root,sc,d+2)+o,deg(root,sc,d+4)+o]
    def close(ns,lo=55):
        r=[]
        for n in ns:
            while n<lo: n+=12
            while n>=lo+12: n-=12
            r.append(n)
        return sorted(r)
    sec=lambda b: 0 if b<bars*.18 else 1 if b<bars*.5 else 2 if b<bars*.9 else 3  # kirish, A, B, yakun
    # --- kuy: motivlar, akkord tovushlariga tayanadi
    rh={'piano':[[0,1.5,2,3],[0,2,3],[0,1,2,2.5]],'waltz':[[0,1,2],[0,2],[0,1.5,2]],'orient':[[0,.75,1,1.5,2,3,3.5],[0,1.5,2,2.5,3],[0,.5,1,2.5,3]],
        'folk':[[0,.5,1,1.5,2,3],[0,1,1.5,2,2.5,3],[0,.5,1,2,2.5,3,3.5]],'trap':[[0,.75,1.5,3],[0,1.5,2.25]],'house':[[0,.75,1.5,2.5,3.25],[0,1.5,2.5]],
        'epic':[[0,2],[0,1.5,2,3]],'suspense':[[0,1,2.5],[0,1.5]],'comic':[[0,.5,1,2,2.5,3],[0,1,1.5,2,3]],'chip':[[0,.5,1,1.5,2,2.5,3,3.5],[0,1,1.5,2,3,3.5]],
        'lofi':[[0,1.5,2.5],[.5,2,3.5]],'uplift':[[0,.75,1.5,2,3],[0,1.5,2,2.75,3.5]],'rock':[[0,.5,1,2,3],[0,1.5,2,2.5,3]]}.get(style,[[0,1,1.5,2.5,3],[0,.5,1.5,2,3],[0,1.5,2,3]])
    M=[(R.choice(rh),[R.choice([0,1,2,-1,0,2]) for _ in range(9)]) for _ in range(2)]
    pos=7
    for b in range(bars):
        s=sec(b); c=chords[b]; B=b*bt; last=b==bars-1
        pattern,steps=M[(b//2)%2 if s==2 else 0]
        if last:
            for n in close(tri(0),55): N(1,B,n,70,bt)
            N(0,B,deg(root,sc,7),80,bt); N(2,B,deg(root,sc,0)-24,85,bt); N(3,B,deg(root,sc,0),60,bt); N(3,B,deg(root,sc,4),60,bt); N(9,B,CR,80,1) if style not in('piano','waltz') else None
            continue
        if s>0 and not (style in('house','trap') and s==1 and b%4>1):
            for i,(o,st) in enumerate(zip(pattern,steps)):
                if o>=bt: continue
                strong=o%2==0
                if strong: # yaqin akkord tovushi
                    cand=[c+7*k+x for k in(0,1,2) for x in(0,2,4)]; pos=min(cand,key=lambda d:(abs(d-(pos+st)),abs(d-9)))
                else: pos+=R.choice([-1,1]) if st==0 else (1 if st>0 else -1)
                pos=max(4,min(13,pos)); nx=(list(pattern)+[bt])[i+1]; du=max(.2,min(nx,bt)-o)
                sw=swing if (o*2)%2==1 else 0
                N(0,B+o+sw,deg(root,sc,pos)+(12 if pl in(11,75,105,15) and root<64 else 0),(88 if s==2 else 76)+(8 if strong else 0),du*(.55 if style in('comic','chip','kids') else .95))
                if s==2 and style in('epic','uplift','folk','orient') and strong: N(0,B+o,deg(root,sc,pos)-12,66,du)
        tr=tri(c); cl=close(tr,55)
        # --- garmoniya
        if style=='piano':
            ar=[tr[0]-12,tr[2]-12,tr[0],tr[1],tr[2],tr[1],tr[0],tr[2]-12]
            for i,n in enumerate(ar): N(1,B+i*.5,n,50+8*(i==0)+6*(s==2),1.4)
        elif style=='waltz':
            for x in(1,2):
                for n in cl: N(1,B+x,n,56,.7)
        elif style in('acoustic','corporate'):
            for i,x in enumerate([0,1,1.5,2.5,3,3.5]):
                for j,n in enumerate(cl+[cl[0]+12]): N(1,B+x+j*.018*(1 if i%2==0 else -1)+.05,n,(62 if x in(0,2.5) else 50),.45)
        elif style in('orient','folk'):
            for x in([0,1.5,2,3] if style=='orient' else [.5,1.5,2.5,3.5]):
                for n in cl: N(1,B+x,n,52,.4)
        elif style in('uplift','synth','chip'):
            for i in range(8 if style=='uplift' else 16):
                st=.5 if style=='uplift' else .25; ar=cl+[cl[0]+12]; N(1,B+i*st,ar[[0,2,1,3][i%4]]+(12 if i%8>3 and style!='uplift' else 0),(50 if style!='chip' else 38)+6*(i%4==0),st*.9)
        elif style=='house':
            for x in(.5,1.5,2.5,3.5):
                for n in cl: N(1,B+x,n,64,.3)
        elif style in('lofi','bossa','swing','funk'):
            c7=close([deg(root,sc,c),deg(root,sc,c+2),deg(root,sc,c+4),deg(root,sc,c+6)],53)
            for x in {'lofi':[0,2.5],'bossa':[0,1.5,3],'swing':[1,3],'funk':[0,.75,2.5,3.25]}[style]:
                for j,n in enumerate(c7): N(1,B+x+j*.012,n,54,{'lofi':1.8,'bossa':.7,'swing':.35,'funk':.2}[style])
        elif style in('comic','kids'):
            for x in(1,3) if style=='comic' else (.5,1.5,2.5,3.5):
                for n in cl: N(1,B+x,n,60,.2)
        elif style=='rock':
            for i in range(8): 
                for n in(tr[0]-12,tr[0]-5): N(1,B+i*.5,n,72+10*(i%4==0),.42 if s!=2 else .5)
        elif style=='epic':
            for i in range(8): N(1,B+i*.5,[tr[0]-12,tr[0]-12,tr[2]-12,tr[0]-12,tr[1]-12,tr[0]-12,tr[2]-12,tr[0]-12][i],62+14*(i%4==0),.35)
        elif style=='suspense':
            for i in range(8): N(1,B+i*.5,tr[0]-12+(1 if i==7 else 0),44+b*1.2,.4)
        else:
            for n in cl: N(1,B,n,50,bt*.95)
        # --- yostiq
        if s>0 or style in('piano','lofi','synth','uplift','suspense','epic'):
            for n in cl: N(3,B,n+(12 if pp in(48,49,50) and style=='uplift' else 0),(44 if s<2 else 58)-(12 if style in('acoustic','folk','orient','kids','comic') else 0),bt*.98)
        # --- bas
        r=deg(root,sc,c)-24
        while r<31: r+=12
        while r>43: r-=12
        f=r+7
        bp={'piano':[(0,3.6,0)],'waltz':[(0,1.2,0)],'orient':[(0,.7,0),(1.5,.4,0),(2,.8,7)],'folk':[(0,.4,0),(1,.4,7),(2,.4,0),(3,.4,7)],'acoustic':[(0,1.3,0),(1.5,.5,0),(2.5,1,7)],
            'corporate':[(i*.5,.4,0) for i in range(8)],'uplift':[(i*.5,.4,0) for i in range(8)],'synth':[(i*.5,.4,12*(i%2)) for i in range(8)],'house':[(x,.35,0) for x in(.5,1.5,2.5,3.5)],
            'trap':[(0,1.4,0),(1.75,.5,0),(2.5,1.2,0)],'lofi':[(0,1.4,0),(2.5,.8,7)],'bossa':[(0,1.4,0),(1.5,.4,7),(2,1.4,7),(3.5,.4,0)],'swing':[(0,.9,0),(1,.9,4),(2,.9,7),(3,.9,9)],
            'funk':[(0,.4,0),(.75,.2,0),(1.5,.3,12),(2.25,.2,0),(2.75,.3,7),(3.5,.3,10)],'comic':[(0,.4,0),(2,.4,7)],'kids':[(0,.5,0),(2,.5,7)],'chip':[(i*.5,.4,12*(i%2)) for i in range(8)],
            'rock':[(i*.5,.45,0) for i in range(8)],'epic':[(0,1.9,0),(2,1.9,0)],'suspense':[(0,3.8,0)]}[style]
        if s>0 or style in('piano','waltz','comic','orient','suspense','trap'):
            for x,du,iv in bp: 
                if x<bt: N(2,B+x,r+iv,86 if x==0 else 74,du)
        # --- zarb
        D=lambda x,n,v: N(9,B+x,n,v,.1)
        fill=(b%8==7)
        if s>0 or b>=2:
            if style in('uplift','house','synth'):
                for x in range(4): D(x,K,108)
                if s>0:
                    for x in(1,3): D(x,S if style=='synth' else CL,92); 
                    for x in(.5,1.5,2.5,3.5): D(x,OH if style=='house' else H,58)
                    for i in range(16): D(i*.25,H,30+12*(i%2==0))
            elif style=='trap':
                D(0,K,115); D(2.5,K,105); D(1.75,K,90) if b%2 else None; D(2,S,108); D(2,CL,90)
                for i in range(16): D(i*.25,H,44+16*(i%4==0))
                if b%2: [D(3+i/6,H,46+i*4) for i in range(6)]
            elif style=='lofi':
                D(0,K,92); D(2.6,K,80); D(1,S,70); D(3,S,74); [D(i*.5+(swing if i%2 else 0),H,34+10*(i%2==0)) for i in range(8)]
            elif style in('acoustic','corporate'):
                if s>0: D(0,K,86); D(2,K,82); D(1,CL,70); D(3,CL,74); [D(i*.5,SH,40+12*(i%2)) for i in range(8)]
            elif style in('orient','folk'):  # doira usuli
                pt=[(0,TL,100),(1,TH,70),(1.5,TH,62),(2,TL,92),(3,TH,78)] if style=='orient' else [(0,TL,104),(.5,TH,60),(1,TH,82),(1.5,TL,70),(2,TL,96),(3,TH,86),(3.5,TH,64)]
                for x,n,v in pt: D(x,n,v)
                [D(i*.5,TB,36+16*(i%2)) for i in range(8)]
            elif style=='bossa': [D(x,37,64) for x in(0,.75,1.5,2.5,3.25)]; [D(i*.5,SH,40) for i in range(8)]; D(0,K,70); D(1.5,K,60); D(2,K,70); D(3.5,K,60)
            elif style=='swing': [D(x,RI,60) for x in(0,1,1.67,2,3,3.67)]; D(1,44,50); D(3,44,50); D(0,K,46)
            elif style=='funk': D(0,K,104); D(.75,K,80); D(2.25,K,88); D(1,S,98); D(3,S,100); D(3.75,S,44); [D(i*.25,H,34+18*(i%2==0)) for i in range(16)]
            elif style=='rock': D(0,K,112); D(1.5,K,96); D(2,K,108); D(1,S,112); D(3,S,114); [D(i*.5,H if s<2 else RI,66) for i in range(8)]
            elif style=='epic': D(0,TL-4,112); D(1.5,TL,88); D(2,TL-4,108); D(3,TL,90); D(3.5,TL,84) if s==2 else None; D(0,K,100)
            elif style=='comic': D(0,K,70); D(2,K,66); D(1,37,64); D(3,37,64); D(3.5,CB,50) if b%4==3 else None
            elif style=='kids': D(0,K,80); D(2,K,76); D(1,CL,74); D(3,CL,76); [D(i*.5,TB,40) for i in range(8)]
            elif style=='chip': D(0,K,90); D(2,K,90); D(1,S,84); D(3,S,84); [D(i*.5,H,44) for i in range(8)]
            elif style=='suspense' and s>0: D(0,K,70); D(.4,K,50); [D(i*.5,H,26) for i in range(8)]
        if b in(int(bars*.18)+1,int(bars*.5)+1) and style not in('piano','waltz','lofi','suspense','comic'): D(0,CR,84)
        if fill and style not in('piano','waltz','lofi','bossa','suspense','comic','swing'): [D(3+i*.25,[TH,TH,TL,TL][i],84+i*6) for i in range(4)]
    mf=mido.MidiFile(ticks_per_beat=q); tr0=mido.MidiTrack(); mf.tracks.append(tr0)
    m=[(0,mido.MetaMessage('set_tempo',tempo=mido.bpm2tempo(bpm)))]
    vol={0:100,1:78,2:98,3:70,9:104}; pan={0:64,1:44,2:64,3:84,9:64}; rev={0:58,1:44,2:8,3:80,9:22}
    for ch,pr in((0,pl),(1,ph),(2,pb),(3,pp),(9,0 if style not in('house','synth','trap') else 25)):
        m+= [(0,mido.Message('program_change',channel=ch,program=pr)),(0,mido.Message('control_change',channel=ch,control=7,value=vol[ch])),(0,mido.Message('control_change',channel=ch,control=10,value=pan[ch])),(0,mido.Message('control_change',channel=ch,control=91,value=rev[ch]))]
    for tk,ch,no,ve,du in ev:
        if not 0<=no<128: continue
        tk=max(1,tk); m+=[(tk,mido.Message('note_on',channel=ch,note=no,velocity=ve)),(tk+max(20,du),mido.Message('note_off',channel=ch,note=no,velocity=0))]
    m.sort(key=lambda x:(x[0],x[1].type!='note_off')); t0=0
    for tk,x in m: tr0.append(x.copy(time=tk-t0)); t0=tk
    mid=f'/tmp/{id}.mid'; wav=f'/tmp/{id}.wav'; mf.save(mid)
    subprocess.run(['fluidsynth','-ni','-g','0.6','-r','48000','-o','synth.reverb.room-size=0.55','-F',wav,SF,mid],check=True,capture_output=True)
    dur=bars*bt*60/bpm+1.2
    fx={'lofi':'lowpass=f=5200,highpass=f=60,','chip':'acrusher=bits=8:mode=log:samples=3:mix=0.4,','epic':'bass=g=3,'}.get(style,'bass=g=2:f=90,treble=g=1.5,')
    o=f'{OUT}/{id}.ogg'
    subprocess.run(['ffmpeg','-y','-v','error','-i',wav,'-af',f'{fx}acompressor=threshold=-18dB:ratio=2.5:attack=12:release=160:makeup=1.6,loudnorm=I=-15:TP=-1.2:LRA=9,aresample=48000,atrim=end={dur},afade=t=out:st={dur-1.6}:d=1.6','-c:a','libopus','-b:a','88k',o],check=True)
    os.remove(wav); os.remove(mid)
    return dict(id=id,title=dict(uz=uz,ru=ru),mood=mood,bpm=bpm,beatsPerBar=bt,durationUs=int(dur*1e6),file=f'music/{id}.ogg',author='Ramz-film media (dasturda yozilgan original kompozitsiya)',rights='tools/musiqa/compose.py; tovush banki: FluidR3 GM, MIT',credit='',scope='app_distribution, export, commercial')
from concurrent.futures import ThreadPoolExecutor
with ThreadPoolExecutor(2) as ex: r=list(ex.map(make,T))
json.dump(dict(schemaVersion=1,tracks=r),open(f'{OUT}/katalog.json','w'),ensure_ascii=False,indent=1)
