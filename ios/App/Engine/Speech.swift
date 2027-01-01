import AVFoundation
import AYCore
import Speech

/// Nutqdan subtitr. Faqat telefonning o‘zida ishlaydi: ovoz hech qayerga yuborilmaydi.
enum SpeechSubs {
    struct Language: Identifiable { let id: String, name: Tx }
    static let languages = [Language(id: "ru-RU", name: Tx("Ruscha", "Русский")), Language(id: "en-US", name: Tx("Inglizcha", "Английский")), Language(id: "tr-TR", name: Tx("Turkcha", "Турецкий")), Language(id: "uz-UZ", name: Tx("O‘zbekcha", "Узбекский"))]

    static func ready(_ g: Language) -> Bool { SFSpeechRecognizer(locale: Locale(identifier: g.id))?.supportsOnDeviceRecognition ?? false }

    static func why(_ g: Language) -> String {
        g.id.hasPrefix("uz")
            ? tr("iPhone hozircha o‘zbek nutqini matnga aylantira olmaydi. Subtitrni qo‘lda yozing yoki SRT fayl oching.", "iPhone пока не распознаёт узбекскую речь. Введите субтитры вручную или откройте SRT.")
            : tr("Bu tilning modeli telefonda yo‘q. Sozlamalar → Umumiy → Klaviatura → Diktovka tillariga shu tilni qo‘shing.", "Модели этого языка нет на телефоне. Добавьте его в Настройки → Основные → Клавиатура → Языки диктовки.")
    }

    static func transcribe(_ p: Project, _ g: Language, _ on: @escaping OnP) async throws -> [Layer] {
        guard let rec = SFSpeechRecognizer(locale: Locale(identifier: g.id)), rec.supportsOnDeviceRecognition else { throw AppError(why(g)) }
        let st = await withCheckedContinuation { c in SFSpeechRecognizer.requestAuthorization { c.resume(returning: $0) } }
        guard st == .authorized else { throw AppError(tr("Nutqni aniqlash ruxsati berilmagan. Sozlamalar → Ramz-film media bo‘limida yoqing.", "Нет разрешения на распознавание речи. Включите в Настройки → Ramz-film media.")) }

        struct Part { let url: URL, from: Us, to: Us, speed: Double, at: Us }
        var parts: [Part] = []
        for s in p.segs where s.clip.hasAudio && !s.clip.isPhoto && !s.clip.muted { parts.append(Part(url: Media.url(p.id, s.clip.path), from: s.clip.inUs, to: s.clip.outUs, speed: s.clip.speed, at: s.startUs)) }
        for a in p.audios where a.voice && !a.muted { parts.append(Part(url: Media.url(p.id, a.path), from: a.inUs, to: a.outUs, speed: 1, at: a.startUs)) }
        if parts.isEmpty { throw AppError(tr("Loyihada nutq bor klip yo‘q", "В проекте нет клипов с речью")) }

        var words: [Cue] = [], done: Us = 0
        let all = max(1, parts.reduce(0) { $0 + $1.to - $1.from }), step = 25 * second
        for q in parts {
            var a = q.from
            while a < q.to {
                try Task.checkCancellation()
                let b = min(q.to, a + step)
                on(Double(done) / Double(all), tr("Nutq tinglanmoqda", "Слушаем речь"))
                let pcm = try await PCM.read(q.url, rate: 16000, from: a, to: b)
                for w in try await listen(rec, pcm) {
                    let s = q.at + Us(Double(a - q.from + w.startUs) / q.speed), e = q.at + Us(Double(a - q.from + w.endUs) / q.speed)
                    if s < p.totalUs { words.append(Cue(s, min(p.totalUs, max(e, s + 100_000)), w.text)) }
                }
                done += b - a
                a = b
            }
        }
        if words.isEmpty { throw AppError(tr("Nutq topilmadi. Tilni to‘g‘ri tanlaganingizni tekshiring.", "Речь не найдена. Проверьте выбранный язык.")) }
        let like = p.layers.last { $0.sub }
        return Subs.group(words).map { Subs.layer($0, like: like) }
    }

    private static func listen(_ rec: SFSpeechRecognizer, _ pcm: [Float]) async throws -> [Cue] {
        guard pcm.count > 4000, let f = AVAudioFormat(standardFormatWithSampleRate: 16000, channels: 1), let b = AVAudioPCMBuffer(pcmFormat: f, frameCapacity: AVAudioFrameCount(pcm.count)) else { return [] }
        b.frameLength = AVAudioFrameCount(pcm.count)
        pcm.withUnsafeBufferPointer { b.floatChannelData![0].update(from: $0.baseAddress!, count: pcm.count) }
        let q = SFSpeechAudioBufferRecognitionRequest()
        q.requiresOnDeviceRecognition = true
        q.shouldReportPartialResults = true
        q.addsPunctuation = true
        q.append(b)
        q.endAudio()
        return try await withCheckedThrowingContinuation { c in
            var got: [Int: Cue] = [:], over = false
            func take(_ t: SFTranscription) { for s in t.segments { got[Int(s.timestamp * 100)] = Cue(Us(s.timestamp * 1e6), Us((s.timestamp + s.duration) * 1e6), s.substring) } }
            func end(_ e: Error?) {
                if over { return }
                over = true
                // «Nutq yo‘q» xatosi bo‘sh natija hisoblanadi
                let n = (e as NSError?)?.code
                if let e, got.isEmpty, n != 1110, n != 203 { c.resume(throwing: e) } else { c.resume(returning: got.values.sorted { $0.startUs < $1.startUs }) }
            }
            _ = rec.recognitionTask(with: q) { r, e in
                // Har bir jumla yakunida metama’lumot keladi: keyingi jumla avvalgisini o‘chirib yubormaydi
                if let r, r.isFinal || r.speechRecognitionMetadata != nil { take(r.bestTranscription) }
                if e != nil || r?.isFinal == true { end(e) }
            }
        }
    }
}
