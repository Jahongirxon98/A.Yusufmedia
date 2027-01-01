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
- Yadro: 14 ta sinov o‘tdi (Linux va macOS).
- Xcode’da (GitHub macOS serveri) xatosiz yig‘ildi, imzosiz IPA chiqdi.
- Simulyatorda 9 ta dvigatel sinovi o‘tdi: 15 s = 450 kadr (30 k/s), 24 va 60 k/s, 78 shablon, 24 o‘tish, effektlar, matn, PiP, memlar, teskari, sekin, tezlik egri chizig‘i, kollaj, 10 ovoz effekti, stabilizatsiya (titroq 2.7 marta kam), yo‘qolgan fayl.
- Ekran sinovlari: bosh sahifa, shablonlar, montaj, rang, kesish, eksport va Foto’ga saqlash, galereyadan avtomontaj, boshqa variant, memlar, musiqa, trendlar, matn, uslub.
- Tekshirilmagan: haqiqiy iPhone, mikrofon, nutqdan subtitr, odam foni, yuzni yashirish, 4K tezligi, TestFlight.

## 1.0.5 (Android va iOS), 2027-01-01
- Kesma’dan 121 shablon ko‘chirildi, o‘zimizning 78 tasi qoldi: jami 199. Ritm bo‘yicha sakrash hammasidan olib tashlandi.
- Bir nechta shablon (12 tagacha), yozuvni o‘chirish/almashtirish, «Bezak» bo‘limi, 3 ustunli menyu (harakatli namuna).
- Musiqa: 26 + 162 = 188. Kesma treklarining CC0 maqomi Kesma loyihasidagi ro‘yxatga asoslangan, manba sahifalari qayta tekshirilmagan.
- Android: 23 CoreTest + 5 UiTest o‘tgan. «k_» effektlar FFmpeg sinovida yo‘q (GPU kerak), ular emulyatorda eksport va jonli ko‘rinishda ko‘rilgan. R8 (release) yig‘ilma emulyatorda shablon eksportidan o‘tgan.
- iOS: 17 yadro sinovi, 10 dvigatel sinovi, 3 ekran sinovi simulyatorda o‘tgan.
- Tekshirilmagan: haqiqiy telefon/iPhone’dagi tezlik va uzoq roliklar.

## 1.0.6, 2027-01-01
- HDR video 480–1080p ga kichraytirilganda eksport to‘xtardi: kichraytirish filtri (FFmpeg 8.1) rang matritsasini yo‘qotardi. Emulyatorda aynan o‘sha xato takrorlandi va tuzatilgani 5 xil HDR faylda tekshirildi. Moslash baribir o‘tmasa, eksport moslashsiz davom etadi.
- Montaj uzluksiz: bitta sahnaning ichidan bo‘lak tashlab ulanmaydi (199 shablon × 2 uzunlik × 2 kadr tezligi sinovdan o‘tgan). Kamera keskin burilgan yoki yozuv uzilgan joylar past baholanadi, video boshi va oxiri olinmaydi.
- Kadri kam (45 dan past) videoda tezlik o‘zgartirilmaydi.

## Ramz-film media 1.0.0, 2027-01-01 (`ramz-film` shoxi)
- A.Yusuf Media 1.0.6 asosida alohida ilova: nom, belgi, logotip, ID `uz.ramzfilm.media`, o‘z imzosi. Imkoniyatlari bir xil.
- A.Yusuf Media `main` shoxida o‘zgarishsiz. Ikkala ilova bitta telefonda yonma-yon turadi (emulyatorda tekshirildi), loyihalari alohida.
- Ichki kod paketi nomi (`uz.ayusuf.media`) almashtirilmadi, ekranda ko‘rinmaydi.
