"""48 talik asosiy katalogga qo'shimcha: kuchliroq (pro) va mem shablonlari. Sxema asosiy fayl bilan bir xil, qo'shimcha maydonlar ixtiyoriy."""
import json,sys
T=[]
def t(cat,uz,ru,sec,n,w,tr,col,mo,ts,mus,**k):
    d=dict(id=f'pro-{len(T)+1:02d}',category=cat,title=dict(uz=uz,ru=ru),durationSeconds=sec,suggestedAssets=n,weights=w,transition=tr[0],color=col[0],motion=mo[0],titleStyle=ts,pro=True,transitions=tr,colors=col,motions=mo,music=mus,beat=True)
    d.update(k); T.append(d)
def ti(*a): return [dict(uz=u,ru=r,at=at,len=l,y=y,scale=s,style=st,anim=an) for u,r,at,l,y,s,st,an in a]
P='pro'
t(P,'Kino treyler','Кинотрейлер',30,9,[4,2,1,1,2,1,1,2,5],['from_black','cut','flash','cut'],['cinema','cinema','noir'],['zoom_in','pan','zoom_in','zoom_out'],'uppercase','epik',effects=['bars'],titles=ti(('BIR HIKOYA','ОДНА ИСТОРИЯ',0,3,.5,1.5,9,'fade'),('BIR IMKONIYAT','ОДИН ШАНС',.4,2.5,.5,1.5,9,'fade'),('TEZ KUNDA','СКОРО',.86,3.5,.5,2,9,'fade')))
t(P,'Zarbga mos','В такт',15,12,[2,1,1,2,1,1],['cut','flash','cut','zoomin'],['vivid','drama'],['zoom_in','zoom_out','zoom_in','zoom_in'],'uppercase','zarba',cutSfx='whoosh',transitionMs=200)
t(P,'Silliq oqim','Плавный поток',20,8,[2,2,3,2],['smoothleft','smoothright','hblur'],['warm'],['zoom_in','zoom_out'],'italic_serif','bahor',transitionMs=700)
t(P,'Neon tun','Неоновая ночь',15,10,[2,1,1,2,1],['pixelize','flash','cut'],['night','vivid'],['zoom_out','zoom_in'],'uppercase','neon',effects=['glow','none','vhs'],transitionMs=350,titles=ti(('Neon tun','Неоновая ночь',0,2.6,.5,1.7,6,'pop')))
t(P,'Ipak yo‘li','Шёлковый путь',25,9,[3,2,2,1,1,2],['circleopen','dissolve','vertopen'],['gold','warm'],['pan','zoom_in','zoom_out'],'italic_serif','silk',transitionMs=600)
t(P,'Podium','Подиум',12,10,[1,1,2,1,1,2],['cut','flash'],['noir','original'],['zoom_in','zoom_in','pan'],'uppercase','raqs',cutSfx='shutter')
t(P,'Sekin sehr','Магия слоу',24,6,[3,4,3],['dissolve','from_black'],['pastel','sunset'],['zoom_in','pan'],'italic_serif','visol',effects=['glow'],transitionMs=1200)
t(P,'Jurnal muqovasi','Обложка журнала',14,7,[3,1,1,2,1],['slideup','wipeleft','rectcrop'],['original','mono'],['zoom_out','none'],'box','kunim',transitionMs=400,titles=ti(('YANGI SON','НОВЫЙ НОМЕР',0,3,.16,1.7,4,'slideup'),('Uslub • Hayot','Стиль • Жизнь',.15,3,.86,.9,3,'slideright')))
t(P,'Drayv 60','Драйв 60',18,14,[2,1,1,1,1,2],['wiperight','cut','wipeleft','cut'],['drama'],['zoom_in','pan'],'uppercase','gala',effects=['none','none','shake','none'],transitionMs=220,cutSfx='whoosh')
t(P,'Yil sarhisobi','Итоги года',30,12,[3,1,1,1,2],['flash','cut','slideleft','cut'],['warm','retro'],['zoom_in','zoom_in'],'bold','ufq',titles=ti(('2026','2026',0,2.6,.45,2.6,2,'pop'),('Eng yaxshi lahzalar','Лучшие моменты',.05,2.6,.6,1,0,'slideup'),('2027, kutib ol!','2027, встречай!',.88,3,.5,1.5,2,'pop')),memes=[dict(id='confetti',at=.88)])
t('wedding','Oltin nikoh','Золотая свадьба',30,9,[4,2,2,3],['fadewhite','dissolve','circleopen'],['gold'],['zoom_in','zoom_out','pan'],'italic_serif','oqlibos',effects=['glow'],transitionMs=1000)
t('wedding','Kelin salom','Келин салом',25,8,[3,2,1,1,2],['vertopen','dissolve'],['warm','gold'],['zoom_in','pan'],'italic_serif','nikoh',transitionMs=600)
t('travel','Dron nigohi','Взгляд с дрона',20,6,[4,3,3],['hblur','dissolve'],['cool','cinema'],['pan','zoom_out'],'uppercase','ufq',transitionMs=700)
t('travel','Pasport','Паспорт',15,11,[2,1,1,1],['cut','slideup','cut','diagtl'],['sunset','vivid'],['zoom_in','pan'],'box','bahor',cutSfx='shutter',transitionMs=250)
t('food','Pishirdik!','Готовим!',20,9,[2,1,1,1,3],['cut','wipeup','cut','circleopen'],['vivid','warm'],['zoom_in','zoom_in'],'bold','dasturxon',transitionMs=350)
t('business','Mahsulot taqdimoti','Презентация товара',20,6,[3,2,2,4],['smoothleft','wipeup'],['original'],['zoom_in','pan','zoom_out'],'box','strategiya',transitionMs=450,titles=ti(('Yangi mahsulot','Новый продукт',0,3,.2,1.4,4,'slideup'),('Hoziroq buyurtma bering','Закажите сейчас',.8,4,.82,1,10,'pop')))
t('business','Oldin / Keyin PRO','До / После PRO',10,4,[2,2,2,3],['wiperight','flash'],['mono','vivid'],['none','zoom_in'],'uppercase','yangi',titles=ti(('OLDIN','ДО',0,2.2,.14,1.3,4,'pop'),('KEYIN','ПОСЛЕ',.24,2.2,.14,1.3,10,'pop')),transitionMs=500)
t('family','Bolajonim','Мой малыш',20,8,[2,1,2,1,2],['circleopen','slideup','zoomin'],['pastel'],['zoom_out','zoom_in'],'bold','bolalik',transitionMs=450,memes=[dict(id='love',at=.86)])
t('sport','Knokaut','Нокаут',12,10,[2,1,1,2,1],['cut','flash','cut'],['drama','noir'],['zoom_in'],'uppercase','mashq',effects=['none','shake'],cutSfx='hit',transitionMs=180)
t('sport','Futbol kuni','День футбола',18,9,[3,1,1,2],['wipeleft','cut','zoomin'],['vivid'],['zoom_in','pan'],'uppercase','gala',transitionMs=250,titles=ti(('GOOOL!','ГОООЛ!',.55,2.2,.35,2.2,12,'pop')),memes=[dict(id='confetti',at=.55)])
t('blog','Bir kun men bilan','День со мной',30,12,[2,1,2,1,1],['cut','slideleft','cut','slideup'],['warm','original'],['none','zoom_in'],'box','lofi',transitionMs=350,titles=ti(('07:00','07:00',.02,2,.15,1.1,4,'pop'),('12:00','12:00',.35,2,.15,1.1,4,'pop'),('21:00','21:00',.78,2,.15,1.1,4,'pop')))
t('blog','5 maslahat','5 советов',30,6,[1],['slideleft','slideup'],['original'],['zoom_in','zoom_out'],'bold','kunim',transitionMs=350,titles=ti(('5 ta foydali maslahat','5 полезных советов',0,4,.4,1.5,2,'pop'),*[(f'{i}-maslahat',f'Совет {i}',i/6+.01,3.6,.18,1.2,3,'slideright') for i in range(1,6)]))
for d,c in zip(T,[2,3,1,3,0,7,4,7,6,4]): d['cover']=c
M='meme'
t(M,'Kutilmagan burilish','Неожиданный поворот',9,3,[3,3,3],['cut'],['original','noir'],['none','zoom_in'],'uppercase','ayyor',titles=ti(('Hammasi yaxshi edi…','Всё было хорошо…',0,2.8,.14,1.1,13,'none')),memes=[dict(id='focus',at=.66),dict(id='boom',at=.68)],beat=False)
t(M,'3 soat o‘tib','3 часа спустя',10,3,[3,2,4],['cut'],['original','retro','original'],['none','none','zoom_in'],'uppercase','kulgi',titles=ti(('5 daqiqada tayyorman','Буду готова через 5 минут',0,3,.14,1,13,'none')),memes=[dict(id='later',at=.335)],beat=False)
t(M,'Kutgan / Real','Ожидание / Реальность',8,2,[1,1],['cut'],['gold','drama'],['zoom_in','zoom_in'],'uppercase','kulgi',titles=ti(('KUTGANIM','ОЖИДАНИЕ',0,3.9,.14,1.4,13,'none'),('REAL HAYOT','РЕАЛЬНОСТЬ',.5,3.9,.14,1.4,13,'none')),memes=[dict(id='wrong',at=.56)],beat=False)
t(M,'Miya yuklanmoqda','Мозг загружается',8,3,[2,3,2],['cut','zoomin'],['original','mono','vivid'],['none','zoom_in','zoom_in'],'uppercase','ayyor',titles=ti(('Dushanba kuni men:','Я в понедельник:',0,2.3,.14,1.1,13,'none')),memes=[dict(id='load',at=.3),dict(id='right',at=.76)],beat=False)
t(M,'Oylik tushdi','Пришла зарплата',9,4,[2,2,2,2],['cut','flash'],['original','vivid','vivid','noir'],['none','zoom_out','zoom_out','zoom_in'],'uppercase','retro',titles=ti(('Oylik tushgan kun','День зарплаты',0,2.2,.14,1.2,13,'none'),('Ertasi kuni…','На следующий день…',.75,2.2,.14,1.2,13,'none')),memes=[dict(id='money',at=.25),dict(id='skull',at=.8)],beat=False)
t(M,'Do‘stim va men','Мой друг и я',10,4,[2,3,2,3],['cut'],['vivid'],['zoom_in','none'],'uppercase','kulgi',titles=ti(('Do‘stim:','Мой друг:',0,2,.14,1.2,13,'none'),('Men:','Я:',.5,2,.14,1.2,13,'none')),memes=[dict(id='quest',at=.22),dict(id='laugh',at=.72)],beat=False)
t(M,'Mana bu odam','Смотрите на него',7,2,[3,4],['zoomin'],['original','noir'],['none','zoom_in'],'uppercase','ayyor',memes=[dict(id='ring',at=.12),dict(id='focus',at=.5),dict(id='chat',at=.62)],titles=[],beat=False,transitionMs=250)
t(M,'Davomi bor','Продолжение следует',8,3,[3,2,3],['cut'],['original','original','sepia'],['none','zoom_in','zoom_in'],'uppercase','sir',titles=[],memes=[dict(id='cont',at=.68)],beat=False)
json.dump(dict(schemaVersion=1,defaultAspect='9:16',weightPolicy='repeat_to_asset_count_then_normalize',categories=[dict(id='pro',title=dict(uz='Zo‘r',ru='Топ')),dict(id='meme',title=dict(uz='Memlar',ru='Мемы'))],templates=T),open(sys.argv[1],'w'),ensure_ascii=False,indent=1)
print(len(T))
