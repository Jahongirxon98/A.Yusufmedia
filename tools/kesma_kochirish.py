#!/usr/bin/env python3
"""Kesma loyihasidagi shablonlarni ilova katalogiga o'tkazadi.
Ishlatish: kesma_kochirish.py <Kesma assets papkasi> <shared/kesma papkasi>
Tasvirni musiqa urishiga qarab sakratadigan hamma narsa (pulse, shake, rgb/flash zarbi, pop, punch, strobe) olib tashlanadi."""
import json, sys, os, shutil
src, out = sys.argv[1], sys.argv[2]
d = json.load(open(f'{src}/data.json'))
uz = lambda s: s.replace("o'", 'o‘').replace("g'", 'g‘').replace("O'", 'O‘').replace("G'", 'G‘').replace("'", '’')
CAT = {'Trend': 'trend', 'Kino': 'cinema', 'Sayohat': 'travel', 'Sevgi': 'love', 'Bayram': 'holiday', 'Hayot': 'life', 'Tabiat': 'nature', 'Sport': 'sport', 'Biznes': 'business', 'Retro': 'retro', "O'yin": 'game'}
CATS = [('trend', 'Trend', 'Тренды'), ('cinema', 'Kino', 'Кино'), ('love', 'Sevgi', 'Любовь'), ('holiday', 'Bayram', 'Праздник'), ('life', 'Hayot', 'Жизнь'), ('nature', 'Tabiat', 'Природа'), ('retro', 'Retro', 'Ретро'), ('game', 'O‘yin', 'Игры')]
NAME = dict(zarba='Удар', tezlik='Velocity', glitch='Глитч', neon='Неоновая ночь', uch='Три экрана', oyna='Калейдоскоп', strobo='Кадр за кадром', aylan='Вращение', beat='Бас', fokus='Фокус', nine='Девять окон', ikkilik='Два мира', tasma='Панорама', termo='Тепловизор', qalam='Карандаш и цвет', baliq='Рыбий глаз', tebran='Качели', kvadrat='Белая рамка', rangli='Жёлтая студия', portlash='Взрыв', ekval='Эквалайзер', uchlik='Три колонны', qiziltun='Красная комната', binafsha='Фиолетовый сон',
  treyler='Кинотрейлер', epik='Эпик', noir='Нуар', sharq='Восточная сказка', parda='Занавес открыт', detektiv='Детектив', qasos='Месть', kelajak='Будущее', ertak='Сказка', sahro='Голос пустыни', matritsa='Матрица', qora='Чёрный фон', titr='Финальные титры',
  plyonka='Старая плёнка', vhs='VHS 1998', xotira='Полароид', kasseta='Кассета 90', disko='Диско', gazeta='Старая газета', kodak='Фотоплёнка', televizor='Старый телевизор', ovozsiz='Немое кино',
  sayohat='Путешествие', yoz='Летнее настроение', vlog='Влог дня', shahar='Город lo-fi', ulugipak='Шёлковый путь', samarqand='Самарканд', toshkent='Ташкент', buxoro='Вечер в Бухаре', yol='В дороге', samolyot='Полёт', dengiz='Море', tog='Горный воздух', ochiq='Открытка', xarita='Путь дня',
  sevgi='Любовь', toy='Свадьба', yurakim='Сердце моё', atirgul='Роза', nikoh='Золото никаха', visol='Встреча', sevgiram='Мы вдвоём', maktub='Любовное письмо', onam='Мамочка',
  tugilgan='День рождения', yangiyil='Новый год', salyut='Салют', navroz='Навруз', ramazon='Хаит', ustoz='Выпускной', bola='Малыш', raqs='Танцевальный вечер', sovga='Подарок',
  qish='Зимняя сказка', sokin='Тишина', kuz='Золотая осень', yomgir='Дождь', bahor='Весна', yulduzli='Звёздная ночь', ormon='Лес', quyosh='Закат', suv='Отражение в воде', dron='Дрон',
  reklama='Реклама', taom='Вкусное блюдо', aksiya='Акция', ochilish='Открытие', ish='Компания', uyreklama='Дом продаётся', gozallik='Салон красоты', menyu='Меню', yangilik='Новости', dokon='Новая коллекция',
  sport='Спорт', futbol='Футбол', zal='Спортзал', boks='Бокс', yugur='Бег', moto='Мото', avto='Авто', chempion='Чемпион',
  komiks='Комикс', piksel='Пиксельная игра', geymer='Геймер', manga='Манга', multik='Мультик', robot='Глаз робота',
  kun='Мой день', qahva='Время кофе', kundalik='Дневник', oila='Семья', dostlar='Друзья', yil='Итоги года', minimal='Минимал', uy='Мой дом', mushuk='Любимый питомец')
TXT = {"ZARBA": "УДАР", "GLITCH": "GLITCH", "NEON TUN": "НЕОН", "BIR HIKOYA": "ОДНА ИСТОРИЯ", "TEZ KUNDA": "СКОРО", "noir": "noir", "Sharq ertagi": "Восточная сказка", "SAYOHAT": "В ПУТЬ", "eng yaxshi lahzalar": "лучшие моменты", "yoz": "лето", "Mening kunim": "Мой день", "shahar ohangi": "ритм города", "sevgi bilan": "с любовью", "Baxtli kun": "Счастливый день", "Tug'ilgan kuning\nbilan!": "С днём\nрождения!", "xotiralar": "воспоминания", "qish ertagi": "зимняя сказка", "YANGI": "НОВИНКА", "Buyurtma bering": "Закажите", "mazali!": "вкусно!", "HARAKAT": "ДВИЖЕНИЕ", "VOY!": "ОГО!", "chizgi": "набросок", "oddiy kun": "обычный день", "SALOM!": "ПРИВЕТ!", "PREMYERA": "ПРЕМЬЕРА", "ish raqami 47": "дело № 47", "QASOS": "МЕСТЬ", "2077": "2077", "Bir bor ekan...": "Жили-были...", "TIZIMGA KIRISH": "ВХОД В СИСТЕМУ", "rejissyor: SIZ": "режиссёр: ВЫ", "TAMOM": "КОНЕЦ", "IPAK YO'LI": "ШЁЛКОВЫЙ ПУТЬ", "Samarqand": "Самарканд", "TOSHKENT": "ТАШКЕНТ", "Buxoro oqshomi": "Вечер в Бухаре", "yo'lga chiqdik": "мы в пути", "PARVOZ": "ПОЛЁТ", "dengiz": "море", "TOG'LAR": "ГОРЫ", "salomlar bilan": "с приветом", "1-kun": "день 1", "yuragim": "сердце моё", "Bizning kunimiz": "Наш день", "biz ikkimiz": "мы вдвоём", "Senga aytmoqchi\nedimki...": "Я хочу тебе\nсказать...", "Onajonim": "Мамочка", "YANGI YIL\nBILAN!": "С НОВЫМ\nГОДОМ!", "Navro'z muborak!": "С Наврузом!", "Hayit muborak": "С праздником Хаит", "BITIRUV 2027": "ВЫПУСК 2027", "kichkintoyim": "мой малыш", "Bir kunim": "Один мой день", "qahva vaqti": "время кофе", "bugun shunday o'tdi": "так прошёл день", "oilam": "моя семья", "DO'STLAR": "ДРУЗЬЯ", "2026": "2026", "rahmat, yil!": "спасибо, год!", "miyov yoki vov?": "мяу или гав?", "oltin kuz": "золотая осень", "yomg'ir": "дождь", "bahor keldi": "пришла весна", "GOOOL!": "ГОООЛ!", "TO'XTAMA": "НЕ СДАВАЙСЯ", "RAUND 1": "РАУНД 1", "TURBO": "ТУРБО", "CHEMPION": "ЧЕМПИОН", "-50%": "-50%", "FAQAT BUGUN": "ТОЛЬКО СЕГОДНЯ", "OCHILDIK!": "МЫ ОТКРЫЛИСЬ!", "Bizning jamoa": "Наша команда", "SOTILADI": "ПРОДАЁТСЯ", "go'zallik": "красота", "bugungi menyu": "меню дня", "YANGI\nKOLLEKSIYA": "НОВАЯ\nКОЛЛЕКЦИЯ", "DISKO": "ДИСКО", "SHOSHILINCH": "СРОЧНО", "Kutilmaganda...": "Неожиданно...", "START": "СТАРТ", "BOOM!": "БУМ!"}
RU = {  # variantlar nomlari
 'tr': dict(kes='Склейка', fade='Плавный', flash='Вспышка', qora='Затемнение', whipx='Рывок вбок', whipy='Рывок вверх', zoom='Наезд', zoomout='Отъезд', spin='Вращение', iris='Круг', wipe='Стирание', tasma='Полосы', glitch='Глитч', pix='Пиксели', burn='Прожиг', yurak='Сердце', push='Сдвиг', eshik='Двери', parda='Занавес', soat='Часы', tolqin='Рябь на воде', yulduz='Звезда', flip='Переворот', mozaika='Мозаика', romb='Ромбы', yop='Наложение', xira='Размытие'),
 'kb': {'in': 'Мягкий наезд', 'out': 'Мягкий отъезд', 'left': 'Влево', 'right': 'Вправо', 'up': 'Вверх', 'down': 'Вниз'},
 'cfx': dict(rgb='RGB-сдвиг', glitch='Глитч', blurin='Размытие скорости', wave='Волна', pix='Пиксели', invert='Негатив', neon='Неоновый контур', komiks='Комикс', split3='3 полосы', split3v='3 колонны', grid='4 окна', mirror='Зеркало', kaleido='Калейдоскоп', leak='Засветка', vhs='VHS', glow='Мягкий свет', fish='Рыбий глаз', sketch='Карандаш', thermal='Тепловизор', tilt='Миниатюра', suv='Отражение в воде', tasma='Центральная полоса', ikki='Две половины', nine='9 окон', swing='Качание'),
 'ramp': dict(none='Ровно', hero='Быстро-медленно-быстро', **{'in': 'Быстро → медленно', 'out': 'Медленно → быстро'}),
 'ov': dict(box='Кинорамка', rec='Камера REC', hearts='Сердечки', snow='Снег', confetti='Конфетти', sparkle='Звёздочки', bokeh='Боке', film='Рамка плёнки', naqsh='Узорная рамка', border='Белая рамка', bar='Полоса времени', petals='Лепестки', rain='Дождь', stars='Звёздное небо', bubbles='Пузыри', leaves='Осенние листья', salyut='Салют', eq='Эквалайзер', burchak='Золотые углы', sana='Старая дата', lenta='Лента новостей', hud='Игровой экран', chiziq='Линии скорости', tilla='Золотая пыль', lola='Тюльпаны'),
 'anim': dict(none='Обычно', pop='С прыжком', type='Печатается', rise='Поднимается', fade='Проявляется', words='По словам', slide='Сбоку', glitch='Глитч'),
 'filters': dict(asl='Оригинал', yorqin='Яркий', kino='Кино', oltin='Золотой час', sovuq='Холодный', noir='Ч/б', kumush='Серебро', retro='Ретро 70', sepia='Сепия', neon='Неоновая ночь', pastel='Пастель', taom='Вкусный', yashil='Лес', plyonka='Плёнка', shaftoli='Персик', okean='Океан', binafsha='Фиолетовый', qizil='Красная комната', kok='Синий час', sahro='Пустыня', qahva='Кофе', bahor='Весна', kuz='Осень', matritsa='Матрица', kontrast='Сильный', tuman='Туман', gazeta='Газета'),
 'styles': dict(bold='Жирный', outline='Контур', neon='Неон', serif='Изящный', cond='Высокий', hand='Рукопись', type='Машинка', label='Ярлык', stack='Повтор', pixel='Пиксель', sub='Субтитр')}
DROP = {'kb': {'none', 'pop'}, 'cfx': {'none', 'pulse', 'punch', 'strobe', 'shake'}, 'tr': {'kes'}, 'ov': {'none'}, 'filters': {'asl'}}
def opts(k, name=lambda v: v):
    r = []
    for i, v in d[k].items():
        if i in DROP.get(k, ()): continue
        assert i in RU[k], (k, i, v)
        r.append({'id': i, 'title': {'uz': uz(name(v)), 'ru': RU[k][i]}, **({'n': v[0]} if k == 'tr' else {}), **(v[1] if k == 'filters' else {}), **({'font': v[1], **v[2]} if k == 'styles' else {})})
    return r
o = {'schemaVersion': 1, 'categories': [{'id': a, 'title': {'uz': b, 'ru': c}} for a, b, c in CATS],
     'tr': opts('tr', lambda v: v[1]), 'kb': opts('kb'), 'cfx': opts('cfx'), 'ramp': opts('ramp'), 'ov': opts('ov'), 'anim': opts('anim'), 'filters': opts('filters', lambda v: v[0]), 'styles': opts('styles', lambda v: v[0])}
NEWNAME = {'strobo': 'Kadr-bakadr', 'beat': 'Bass'}
T = []
for t in d['templates']:
    k = {'id': t['id'], 'category': CAT[t['c']], 'title': {'uz': uz(NEWNAME.get(t['id'], t['n'])), 'ru': NAME[t['id']]}, 'music': t['m'], 'len': t['len'], 'cut': t['cut'], 'filter': t['f'], 'tr': t['tr']}
    calm = ['in', 'out', 'left', 'right']; n = 0; kb = []
    for x in t.get('kb', []):
        if x == 'pop': kb.append(calm[n % 2]); n += 1
        else: kb.append(x)
    if kb: k['kb'] = kb
    cfx = ['none' if x in ('pulse', 'punch', 'shake') else {'strobe': 'glow'}.get(x, x) for x in t.get('cfx', [])]
    if any(x != 'none' for x in cfx): k['cfx'] = cfx
    for f in ('speed', 'ramp', 'ov', 'hook', 'fx', 'win', 'gr'):
        if f in t: k[f] = t[f]
    k['tx'] = [{**{a: b for a, b in x.items() if a not in ('s', 'anim')}, 'uz': uz(x['s']), 'ru': TXT[x['s']], 'anim': x['anim']} for x in t.get('tx', [])]
    T.append(k)
o['templates'] = T
MOOD = {'Energiya': 'energy', 'Sirli': 'cinema', 'Elektron': 'energy', 'Bayram': 'wedding', 'Quvnoq': 'family', 'Yozgi': 'travel', 'Epik': 'cinema', 'Lo-fi': 'blog', 'Sharqona': 'travel', 'Ilhom': 'blog', 'Romantik': 'wedding', 'Sokin': 'family', 'Safar': 'travel', 'Retro': 'meme'}
used = {t['m'] for t in d['templates']}
o['music'] = [{'id': m['id'], 'title': m['title'], 'by': m['by'], 'mood': MOOD[m['mood']], 'beat': m['beat'], 'off': m['off'], 'dur': m['dur'], 'src': m['src']} for m in d['music'] if m['id'] in used]
os.makedirs(out, exist_ok=True)
json.dump(o, open(f'{out}/kesma.json', 'w'), ensure_ascii=False, separators=(',', ':'))
bad = json.dumps(T)
assert not any(f'"{x}"' in bad for x in ('punch', 'strobe', 'pulse', 'shake', 'beat"'))
print(len(T), 'shablon', len(o['music']), 'musiqa', os.path.getsize(f'{out}/kesma.json'))
