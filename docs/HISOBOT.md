# Sinov hisoboti, 2026-12-31, versiya 1.0.1

## Muhit
- Kompyuter: Robolectric (Android 14 muhiti) + FFmpeg 8.1 va 6.1
- Qurilma: Android 11 emulyatori (x86_64, tezlatgichsiz), siqilgan (R8) va debug yig‘ilma
- **Haqiqiy telefonda ishlab chiquvchi tomonidan sinalmagan.**

## O‘tgan sinovlar
| Topshiriq | Natija |
|---|---|
| 15 s, 30 kadr/s: 450 kadr, ovoz farqi 1 kadrdan kam (8-bet) | o‘tdi |
| 5 material uchun 2+3+4+3+3 (3-bet) | o‘tdi, musiqasiz; musiqa bilan kesim urishga suriladi |
| Lavha almashtirilganda umumiy vaqt saqlanadi | o‘tdi |
| Qulflangan lavha “Boshqa variant”da o‘zgarmaydi | o‘tdi |
| 48 retsept × kam, tavsiya, ko‘p fayl: uzunlik va nomlar | o‘tdi (hisob); hammasining to‘liq eksporti bajarilmagan |
| PiP 2–8 s va 5–10 s (5-bet) | o‘tdi |
| 70 amalni bekor qilish va qaytarish | o‘tdi |
| Ovozdan keyin musiqa balandligi tiklanadi (6-bet) | o‘tdi |
| “O‘g‘lim, g‘alaba!”, “С днём рождения!” kesilmaydi | o‘tdi |
| SRT/VTT, windows-1251 | o‘tdi |
| Buzilgan project.json: oldingi nusxadan tiklash | o‘tdi |
| MP4, MOV, VFR, tovushsiz, burilgan, HDR→SDR | o‘tdi |
| Odam foni, yuzni yashirish, nutqdan subtitr (inglizcha model) | emulyatorda o‘tdi |

`ay-01` ulushlari JSON faylda 2,1,1,1,1,2,2. Natija: 3, 1.5, 1.5, 1.5, 1.5, 3, 3 s.

## Tekshirilmagan / ochiq
- iOS ilovasi, TestFlight: yozilmagan (Mac va Apple hisobi kerak)
- Haqiqiy telefonlarda sinov, 10 ta ketma-ket eksport, 5 kishilik qulaylik sinovi
- Mikrofon bilan yozish, tizim fayl tanlash oynasi, HEIC: kod bor, haqiqiy qurilmada sinalmagan
- O‘zbek, rus va turk nutq modellari aniqligi
- 2160p va 60 kadr/s eksport vaqti
- Porlash, keskinlik va ba’zi o‘tishlar (piksel, xira) ko‘rish oynasida taxminiy, saqlangan videoda aniq
- Trendlar AQSh ro‘yxatidan olinadi (“Jahon” bo‘limi), Apple Music manbasi


## 1.0.2 — 1.0.3 (Android)
- Kesish oynasidagi nisbat tugmalari tizim tugmalari ostida qolishi tuzatildi; 13 ekran tekshirildi.
- Xromakey standart sezgirligi 0.3 → 0.2: oq rang qisman o‘chib ketmaydi.

## iOS (1.0.3) holati
- Yadro: 14 ta sinov o‘tdi (Linux, Swift 6.0.3): 78 shablon, avtomontaj 450 kadr, 70 marta bekor qilish, SRT/VTT, saqlash, ritm, ovoz pasayishi, cheklagich.
- Ilova kodi: Apple API imzolarining qo‘lda yozilgan nusxasiga qarshi tur tekshiruvidan 0 xato bilan o‘tdi. Bu haqiqiy SDK bilan yig‘ish o‘rnini bosmaydi.
- Hali qilinmagan: Xcode’da yig‘ish, simulyator va iPhone sinovi, IPA, TestFlight. Buning uchun Mac muhiti va Apple hisobi kerak.
