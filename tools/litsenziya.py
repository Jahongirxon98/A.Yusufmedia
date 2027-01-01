"""Kesma shriftlari va musiqa mualliflarini ikkala litsenziya fayliga yozadi (qayta ishga tushirsa ham bitta nusxa)."""
import json
M = json.load(open('shared/kesma/kesma.json'))['music']
BOSH = '\n--- Kesma shablonlari ---\n'
t = BOSH + 'Shriftlar / Шрифты (SIL Open Font License 1.1, https://openfontlicense.org):\n'
for a in ['Unbounded — © 2022 The Unbounded Project Authors', 'Oswald — © 2016 The Oswald Project Authors', 'Caveat — © 2014 The Caveat Project Authors',
          'Press Start 2P — © 2012 The Press Start 2P Project Authors, Reserved Font Name "Press Start 2P"', 'Golos Text — © 2019 The Golos Text Project Authors',
          'Playfair Display — © 2017 The Playfair Display Project Authors, Reserved Font Name "Playfair"', 'JetBrains Mono — © 2020 The JetBrains Mono Project Authors']: t += '  ' + a + '\n'
t += f'\nMusiqa / Музыка: {len(M)} ta trek, CC0 (jamoat mulki / общественное достояние). Kesma loyihasidagi ro‘yxat bo‘yicha / по списку проекта Kesma:\n'
for m in M: t += f"  {m['title']} — {m['by']} — {m['src']}\n"
for f in ['android/app/src/main/assets/litsenziyalar.txt', 'ios/Resurslar/litsenziyalar_ios.txt']:
    s = open(f, encoding='utf-8').read().split(BOSH)[0].rstrip('\n') + '\n'
    open(f, 'w', encoding='utf-8').write(s + t)
