# Ramz-film media — iOS

Swift, SwiftUI, AVFoundation, Core Image (Metal), Vision, Speech. iOS 17+. WebView va tashqi kutubxona yo‘q.

- `AYCore/` — umumiy yadro: loyiha formati, vaqt, shablon, avtomontaj, tarix, subtitr. `swift test` (Linux’da ham ishlaydi).
- `App/Engine/` — ijro, kompozitor, eksport, klipni qayta ishlash.
- `App/UI/` — ekranlar (UZ/RU).
- `Tests/`, `UITests/` — simulyator sinovlari; rasmlar `/tmp/ay` ga tushadi.
- `loyiha.rb` — `RamzFilmMedia.xcodeproj` ni qayta yaratadi; `yig.sh` — umumiy fayllarni ilovaga ko‘chiradi.

## Mac’da ochish
1. Xcode 16+ bilan `RamzFilmMedia.xcodeproj` ni oching.
2. Signing & Capabilities → Team: o‘z Apple ID’ingiz. Bundle ID band bo‘lsa, o‘zgartiring.
3. iPhone’ni ulab, Run (▶) bosing.

TestFlight: Product → Archive → Distribute App (pullik Apple Developer hisobi kerak).

## Mac’siz
`.github/workflows/ios.yml` GitHub’ning Mac serverida yig‘adi, sinaydi va imzosiz IPA beradi. Imzosiz IPA telefonga o‘zi o‘rnatilmaydi — imzolash kerak.

## Android’dan farqlari
- Faqat ovoz eksporti M4A (iOS’da MP3 kodlagich yo‘q).
- Nutqdan subtitr: rus, ingliz, turk (faqat telefonda, model bo‘lsa). O‘zbekcha yo‘q — SRT yoki qo‘lda.
- Eksport paytida ilova ochiq turishi kerak: iOS fonda grafikani to‘xtatadi. Qaytganda qaytadan boshlanadi.
