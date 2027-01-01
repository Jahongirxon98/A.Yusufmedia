# Ramz-film media

Android uchun videomontaj ilovasi (Kotlin, Jetpack Compose, Media3, FFmpeg). Android 10+.

- `android/` — ilova manba kodi
- `shared/` — loyihalar uchun umumiy fayllar: 48 ta shablon, 30 ta qo‘shimcha shablon, musiqa, tovushlar
- `tools/` — musiqa, tovush va qo‘shimcha shablonlarni yaratuvchi skriptlar
- `fixtures/yasash.sh` — sinov videolarini yaratadi
- `docs/` — sinov hisoboti va loyiha sxemasi
- `ios/` — iPhone ilovasi: Swift, SwiftUI, AVFoundation (ios/README.md; holati docs/HISOBOT.md da)

## Yig‘ish
1. JDK 17+ va Android SDK 35 o‘rnating (Android Studio ham bo‘ladi).
2. `android/local.properties` ichiga `sdk.dir=/sdk/yo‘li` yozing.
3. Sinov versiyasi: `cd android && gradle assembleDebug` (Gradle 8.9+).
4. Imzolangan versiya: `android/keystore.properties` yarating (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), keyin
   `gradle -Pabi=arm64-v8a assembleRelease` yoki `gradle bundleRelease`.

Kalit va parol repozitoriyga qo‘shilmaydi (`.gitignore`).

## Testlar
```
FF_BIN=/ffmpeg/bin/ffmpeg sh fixtures/yasash.sh /tmp/fx
FF_DIR=/ffmpeg/bin FX=/tmp/fx gradle testDebugUnitTest
```
`FF_DIR` — ffmpeg va ffprobe turgan papka. FFmpeg 6.1 va 8.1 bilan tekshirilgan (titroqni olish testi 7+ talab qiladi).
Qurilmaning o‘zida: `gradle installDebug`, keyin `adb shell am start -n uz.ramzfilm.media/uz.ayusuf.media.SelfTest`, natija `adb logcat -s SINOV` da.

## Litsenziya
FFmpeg full-GPL yig‘ilmasi ishlatilgan (x264, vid.stab). Ilova ommaga tarqatilsa, GPL v3 bo‘yicha manba kodi ham ochiq bo‘lishi kerak.
