import AVFoundation
import AYCore
import CoreImage
import CoreImage.CIFilterBuiltins
import UIKit
import Vision

typealias OnP = (Double, String) -> Void

/// Klipni qayta ishlash. Har bir amal yangi fayl yaratadi, asl nusxa o‘zgarmaydi.
enum Proc {
    private static func need(_ k: Clip) throws { if k.isPhoto { throw AppError(tr("Bu amal faqat video uchun", "Это действие только для видео")) } }

    /// Klipning tanlangan qismi, bezaksiz: burilish, rang va kesish keyin loyihada qo‘llanadi.
    private static func plain(_ pid: String, _ k: Clip) -> Project {
        var c = Clip(path: k.path, srcDurUs: k.srcDurUs, name: k.name)
        c.inUs = k.inUs
        c.outUs = k.outUs
        c.width = k.width
        c.height = k.height
        c.hasAudio = k.hasAudio
        var p = Project(name: "")
        p.id = pid
        p.ratio = .original
        p.bgBlur = false
        p.duck = false
        p.clips = [c]
        return p
    }
    private static func fps(_ u: URL) async -> Int {
        guard let t = try? await AVURLAsset(url: u).loadTracks(withMediaType: .video).first, let f = try? await t.load(.nominalFrameRate), f > 1 else { return 30 }
        return min(60, max(24, Int(f.rounded())))
    }
    private static func short(_ k: Clip) -> Int { min(1080, max(240, min(k.width, k.height))) }

    private static func bake(_ p: Project, _ k: Clip, fps f: Int, tag: String, custom: Painter.Custom? = nil, keepSpeed: Bool = true, progress: @escaping (Double) -> Void) async throws -> Clip {
        let sh = short(k), b = try await Composer.build(p, short: sh, fps: f)
        if let m = b.missing.first { throw AppError(tr("Fayl ochilmadi: \(m)", "Файл не открылся: \(m)")) }
        if let custom { b.box.value = Painter(p, custom: custom) }
        let z = p.size(sh), n = max(1, p.frames(f)), out = Media.newFile(p.id, tag, "mp4"), s = try await Source(b, to: p.totalUs)
        defer { s.cancel() }
        try await Pipe.write(to: out, width: z.w, height: z.h, fps: f, frames: n, bitrate: Pipe.bitrate(z.w, z.h, f, 2), video: { try s.frame() }, audio: { try s.sound() }, progress: progress)
        return try await result(k, out, keepSpeed: keepSpeed)
    }
    private static func result(_ k: Clip, _ f: URL, keepSpeed: Bool) async throws -> Clip {
        guard let i = await Media.probe(f), i.video else { throw AppError(tr("Natija o‘qilmadi", "Результат не читается")) }
        var c = k
        c.id = newId()
        c.path = f.lastPathComponent
        c.isPhoto = false
        c.srcDurUs = i.durUs
        c.width = i.w
        c.height = i.h
        c.inUs = 0
        c.outUs = i.durUs
        c.hdr = false
        c.origPath = ""
        if !keepSpeed { c.speed = 1 }
        return c
    }

    static func extractAudio(_ u: URL, from: Us, to: Us, speed: Double, out: URL) async throws {
        var c = Clip(path: u.lastPathComponent, srcDurUs: to)
        c.inUs = from
        c.outUs = to
        let a = AVURLAsset(url: u, options: [AVURLAssetPreferPreciseDurationAndTimingKey: true])
        guard let t = try await a.loadTracks(withMediaType: .audio).first else { throw AppError(tr("Bu faylda ovoz yo‘q", "В файле нет звука")) }
        let m = AVMutableComposition(), k = m.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid)!
        let r = CMTimeRange(start: CMTime(us: from), end: CMTime(us: to))
        try k.insertTimeRange(r, of: t, at: .zero)
        if speed != 1 { k.scaleTimeRange(CMTimeRange(start: .zero, duration: r.duration), toDuration: CMTime(us: c.durUs * 1000 / Us(speed * 1000))) }
        guard let e = AVAssetExportSession(asset: m, presetName: AVAssetExportPresetAppleM4A) else { throw AppError("M4A") }
        e.outputURL = out
        e.outputFileType = .m4a
        e.audioTimePitchAlgorithm = .spectral
        await e.export()
        if e.status != .completed { throw e.error ?? AppError(tr("Ovoz ajratilmadi", "Звук не отделён")) }
    }
    static func detach(_ pid: String, _ k: Clip) async throws -> AudioTrack {
        let o = Media.newFile(pid, "ovoz", "m4a")
        try await extractAudio(Media.url(pid, k.path), from: k.inUs, to: k.outUs, speed: k.speed, out: o)
        guard let i = await Media.probe(o) else { throw AppError(tr("Ovoz ajratilmadi", "Звук не отделён")) }
        var a = AudioTrack(path: o.lastPathComponent, name: k.name, srcDurUs: i.durUs)
        a.voice = true
        a.volume = k.volume
        return a
    }

    // MARK: Teskari
    static func reverse(_ pid: String, _ k: Clip, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        let p = plain(pid, k), f = min(30, await fps(Media.url(pid, k.path))), sh = short(k), z = p.size(sh), total = p.frames(f)
        let b = try await Composer.build(p, short: sh, fps: f)
        // Hamma kadr xotiraga sig‘maydi: yarim soniyalik bo‘laklar oxiridan boshlab o‘qiladi
        let chunk = max(8, f / 2)
        var hi = total, stock: [CVPixelBuffer] = []
        func load() async throws {
            guard hi > 0 else { return }
            let lo = max(0, hi - chunk), s = try await Source(b, from: frameUs(lo, f), to: min(p.totalUs, frameUs(hi, f)), audio: false)
            var got: [CVPixelBuffer] = []
            while got.count < hi - lo, let x = try s.frame() { got.append(x) }
            s.cancel()
            stock = got
            hi = lo
        }
        var pcm: [Float] = []
        if k.hasAudio {
            let s = try await Source(b, to: p.totalUs, video: false)
            while let x = try s.sound() { pcm += x }
            var i = 0, j = pcm.count / 2 - 1
            while i < j { pcm.swapAt(i * 2, j * 2); pcm.swapAt(i * 2 + 1, j * 2 + 1); i += 1; j -= 1 }
        }
        let out = Media.newFile(pid, "teskari", "mp4"), gate = DispatchSemaphore(value: 0)
        var pos = 0
        // Navbatdagi bo‘lak alohida vazifada o‘qiladi, yozuvchi uni kutadi
        try await Pipe.write(to: out, width: z.w, height: z.h, fps: f, frames: total, bitrate: Pipe.bitrate(z.w, z.h, f, 2), video: {
            if stock.isEmpty, hi > 0 {
                var err: Error?
                Task.detached { do { try await load() } catch { err = error }; gate.signal() }
                gate.wait()
                if let err { throw err }
            }
            return stock.popLast()
        }, audio: {
            guard pos < pcm.count else { return nil }
            let e = min(pcm.count, pos + 16384)
            defer { pos = e }
            return Array(pcm[pos..<e])
        }, progress: { on($0, tr("Teskari qilinmoqda", "Разворачиваем")) })
        return try await result(k, out, keepSpeed: true)
    }

    // MARK: Muzlatish va tezlik
    static func freeze(_ pid: String, _ k: Clip, at src: Us) async throws -> Clip {
        let u = Media.url(pid, k.path)
        guard let g = await Thumbs.shared.frame(u, photo: k.isPhoto, at: min(max(0, src), max(0, k.srcDurUs - 60_000)), side: 2160, exact: true) else { throw AppError(tr("Kadrni olib bo‘lmadi", "Не удалось взять кадр")) }
        let o = Media.newFile(pid, "kadr", "jpg")
        try UIImage(cgImage: g).jpegData(compressionQuality: 0.94)?.write(to: o)
        var c = k
        c.id = newId()
        c.path = o.lastPathComponent
        c.name = tr("Muzlatilgan kadr", "Стоп-кадр")
        c.isPhoto = true
        c.hasAudio = false
        c.srcDurUs = photoMaxUs
        c.inUs = 0
        c.outUs = 2 * second
        c.width = g.width
        c.height = g.height
        c.speed = 1
        c.keys = []
        c.transition = "none"
        c.motion = "none"
        c.origPath = ""
        c.hdr = false
        return c
    }

    static func speedCurve(_ pid: String, _ k: Clip, _ cv: Curve, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        var p = plain(pid, k)
        let c = p.clips[0]
        p.clips = cv.pieces(k.outUs - k.inUs).map { q in
            var x = c
            x.id = newId()
            x.inUs = k.inUs + q.from
            x.outUs = k.inUs + q.to
            x.speed = Double(q.to - q.from) / Double(q.dur)
            return x
        }
        return try await bake(p, k, fps: min(60, max(30, await fps(Media.url(pid, k.path)))), tag: "tezlik", keepSpeed: false) { on($0, tr("Tezlik o‘zgartirilmoqda", "Меняем скорость")) }
    }

    /// Sekinlashtirish: qo‘shni ikki kadr aralashtirilib, orasiga yangi kadrlar qo‘shiladi.
    static func slow(_ pid: String, _ k: Clip, _ f: Double, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        var p = plain(pid, k)
        p.clips[0].speed = f
        let sf = Double(await fps(Media.url(pid, k.path))), one = Us(1e6 / sf)
        var l = Layer(.video, path: k.path, start: 0, end: p.totalUs)
        l.inUs = min(k.outUs, k.inUs + one)
        l.speed = f
        l.srcDurUs = k.srcDurUs
        l.vw = k.width
        l.vh = k.height
        p.layers = [l]
        let a = p.clips[0].id, b = l.id, from = Double(k.inUs)
        return try await bake(p, k, fps: 30, tag: "sekin", custom: { t, size, fr in
            guard let x = fr[a] else { return CIImage(color: .black) }
            let r = CGRect(origin: .zero, size: size)
            func fit(_ i: CIImage) -> CIImage { i.transformed(by: CGAffineTransform(scaleX: r.width / i.extent.width, y: r.height / i.extent.height)) }
            guard let y = fr[b] else { return fit(x) }
            let q = ((from + Double(t) * f) * sf / 1e6).truncatingRemainder(dividingBy: 1)
            return Painter.mix(fit(x), fit(y), q)
        }, keepSpeed: false) { on($0, tr("Sekinlashtirilmoqda", "Замедляем")) }
    }

    // MARK: Titroq
    static func stabilize(_ pid: String, _ k: Clip, strength s: Int, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        if k.outUs - k.inUs > 60 * second + 100_000 { throw AppError(tr("Klip 60 soniyadan uzun. Avval qisqartiring yoki bo‘ling.", "Клип длиннее 60 секунд. Сначала обрежьте или разделите.")) }
        let p = plain(pid, k), f = min(60, await fps(Media.url(pid, k.path))), n = p.frames(f)
        let small = try await Composer.build(p, short: 270, fps: f), src = try await Source(small, to: p.totalUs, audio: false)
        defer { src.cancel() }
        var prev: CVPixelBuffer?, moves: [(x: Double, y: Double)] = []
        while moves.count < n, let b = try src.frame() {
            try Task.checkCancellation()
            autoreleasepool {
                var m = (x: 0.0, y: 0.0)
                if let prev {
                    let q = VNTranslationalImageRegistrationRequest(targetedCVPixelBuffer: b, options: [:])
                    try? VNImageRequestHandler(cvPixelBuffer: prev, options: [:]).perform([q])
                    if let o = q.results?.first {
                        // Yangi kadrni eskisiga qaytaruvchi siljishning teskarisi — kontent harakati
                        let x = -Double(o.alignmentTransform.tx) / Double(CVPixelBufferGetWidth(b)), y = -Double(o.alignmentTransform.ty) / Double(CVPixelBufferGetHeight(b))
                        if abs(x) < 0.25, abs(y) < 0.25 { m = (x, y) }
                    }
                }
                moves.append(m)
                prev = b
            }
            if moves.count % 5 == 0 { on(0.4 * Double(moves.count) / Double(n), tr("Titroq o‘lchanmoqda", "Измеряем дрожание")) }
        }
        let limit = 0.02 + 0.012 * Double(s), off = Steady.offsets(moves, radius: max(4, f * (s * 6 + 10) / 60), limit: limit), z = 1 + 2 * limit, id = p.clips[0].id
        return try await bake(p, k, fps: f, tag: "tekis", custom: { t, size, fr in
            guard let x = fr[id] else { return CIImage(color: .black) }
            let o = off.isEmpty ? (x: 0.0, y: 0.0) : off[min(off.count - 1, max(0, frame(t, f)))]
            return Painter.place(x, size.width / x.extent.width * z, size.height / x.extent.height * z, 0, CGPoint(x: size.width * (0.5 + o.x), y: size.height * (0.5 + o.y)))
        }) { on(0.4 + 0.6 * $0, tr("Video tekislanmoqda", "Сглаживаем видео")) }.keeping(k)
    }

    // MARK: Odam foni va yuz
    struct Bg: Identifiable { let id: String, name: Tx, color: Int32 }
    static let backgrounds = [Bg(id: "blur", name: Tx("Xira", "Размытый"), color: Int32(bitPattern: 0xFF64748B)), Bg(id: "black", name: Tx("Qora", "Чёрный"), color: Int32(bitPattern: 0xFF000000)), Bg(id: "white", name: Tx("Oq", "Белый"), color: -1),
                              Bg(id: "green", name: Tx("Yashil", "Зелёный"), color: Int32(bitPattern: 0xFF00FF00)), Bg(id: "blue", name: Tx("Ko‘k", "Синий"), color: Int32(bitPattern: 0xFF0000FF)), Bg(id: "image", name: Tx("Rasm", "Фото"), color: Int32(bitPattern: 0xFF8B5CF6))]

    static func background(_ pid: String, _ k: Clip, _ bg: Bg, image: String?, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        let p = plain(pid, k), f = min(30, await fps(Media.url(pid, k.path))), id = p.clips[0].id, pic = image.flatMap { Painter.photo(pid, $0) }
        final class Keep { var mask: CIImage?; var buffer: CVPixelBuffer?; var hits = 0; var error: Error? }
        let st = Keep(), q = VNGeneratePersonSegmentationRequest()
        q.qualityLevel = .balanced
        q.outputPixelFormat = kCVPixelFormatType_OneComponent8
        let r = try await bake(p, k, fps: f, tag: "fon", custom: { _, size, fr in
            let rect = CGRect(origin: .zero, size: size)
            guard let x = fr[id] else { return CIImage(color: .black) }
            let v = x.transformed(by: CGAffineTransform(scaleX: size.width / x.extent.width, y: size.height / x.extent.height))
            do {
                try VNImageRequestHandler(ciImage: v, options: [:]).perform([q])
                if let b = q.results?.first?.pixelBuffer {
                    let m = CIImage(cvPixelBuffer: b, options: [.colorSpace: NSNull()])
                    st.buffer = b
                    st.mask = m.transformed(by: CGAffineTransform(scaleX: size.width / m.extent.width, y: size.height / m.extent.height))
                    st.hits += 1
                }
            } catch { st.error = error }
            guard let m = st.mask else { return v }
            let back: CIImage
            if bg.id == "blur" {
                let g = CIFilter.gaussianBlur()
                g.inputImage = v.clampedToExtent()
                g.radius = Float(size.width / 45)
                back = (g.outputImage ?? v).cropped(to: rect)
            } else if let pic {
                let z = max(size.width / pic.extent.width, size.height / pic.extent.height)
                back = Painter.place(pic, z, z, 0, CGPoint(x: rect.midX, y: rect.midY)).cropped(to: rect)
            } else { back = CIImage(color: CIColor(color: UIColor(bg.color))).cropped(to: rect) }
            // Niqob qizil kanalda keladi
            return Painter.masked(v, back, Painter.color(m, [[1, 0, 0, 0], [1, 0, 0, 0], [1, 0, 0, 0]]))
        }) { on($0, tr("Odam ajratilmoqda", "Выделяем человека")) }
        if st.hits == 0 { throw st.error ?? AppError(tr("Videoda odam topilmadi", "Человек не найден")) }
        return r
    }

    static func faceBlur(_ pid: String, _ k: Clip, mosaic: Bool, _ on: @escaping OnP) async throws -> Clip {
        try need(k)
        let p = plain(pid, k), f = min(30, await fps(Media.url(pid, k.path))), id = p.clips[0].id
        final class Keep { var boxes: [(r: CGRect, left: Int)] = []; var hits = 0; var error: Error? }
        let st = Keep(), q = VNDetectFaceRectanglesRequest()
        let r = try await bake(p, k, fps: f, tag: "yuz", custom: { _, size, fr in
            guard let x = fr[id] else { return CIImage(color: .black) }
            let rect = CGRect(origin: .zero, size: size), v = x.transformed(by: CGAffineTransform(scaleX: size.width / x.extent.width, y: size.height / x.extent.height)).cropped(to: rect)
            do { try VNImageRequestHandler(ciImage: v, options: [:]).perform([q]) } catch { st.error = error }
            let now = (q.results ?? []).map { VNImageRectForNormalizedRect($0.boundingBox, Int(size.width), Int(size.height)) }
            // Yuz bir necha kadr yo‘qolsa ham yopilgan holda qoladi
            let old = st.boxes.filter { o in o.left > 0 && !now.contains { $0.insetBy(dx: -$0.width * 0.4, dy: -$0.height * 0.4).intersects(o.r) } }.map { (r: $0.r, left: $0.left - 1) }
            st.boxes = now.map { (r: $0, left: f / 2) } + old
            st.hits += now.count
            if st.boxes.isEmpty { return v }
            let cover: CIImage
            if mosaic {
                let g = CIFilter.pixellate()
                g.inputImage = v.clampedToExtent()
                g.center = .zero
                g.scale = Float(size.width / 26)
                cover = (g.outputImage ?? v).cropped(to: rect)
            } else {
                let g = CIFilter.gaussianBlur()
                g.inputImage = v.clampedToExtent()
                g.radius = Float(size.width / 28)
                cover = (g.outputImage ?? v).cropped(to: rect)
            }
            var out = v
            for b in st.boxes {
                let g = CIFilter.radialGradient()
                g.center = .zero
                g.radius0 = 92
                g.radius1 = 100
                g.color0 = .white
                g.color1 = .black
                let e = b.r.insetBy(dx: -b.r.width * 0.22, dy: -b.r.height * 0.3)
                let m = (g.outputImage ?? CIImage(color: .white)).transformed(by: CGAffineTransform(scaleX: e.width / 200, y: e.height / 200).concatenating(CGAffineTransform(translationX: e.midX, y: e.midY + b.r.height * 0.08))).cropped(to: rect)
                out = Painter.masked(cover, out, m)
            }
            return out
        }) { on($0, tr("Yuzlar yopilmoqda", "Скрываем лица")) }
        if st.hits == 0 { try? FileManager.default.removeItem(at: Media.url(pid, r.path)); throw st.error ?? AppError(tr("Videoda yuz topilmadi", "Лица не найдены")) }
        return r
    }

    // MARK: Jimlik va kollaj
    static func cutSilence(_ pid: String, _ k: Clip, db: Double, minUs: Us) async throws -> [Clip] {
        if !k.hasAudio { throw AppError(tr("Bu bo‘lakda ovoz yo‘q", "В этом клипе нет звука")) }
        let w = await Thumbs.shared.peaks(Media.url(pid, k.path)), a = Int(k.inUs / Duck.step), b = min(w.count, Int(k.outUs / Duck.step))
        guard b > a else { throw AppError(tr("Ovozni o‘qib bo‘lmadi", "Не удалось прочитать звук")) }
        let r = Silence.cut(k, Array(w[a..<b]), db: db, minUs: minUs)
        if r.isEmpty { throw AppError(tr("Butun bo‘lak jim — kesadigan joy qolmadi", "Весь клип тихий — нечего оставить")) }
        return r
    }

    static func collage(_ pid: String, _ lay: CollageLayout, _ src: [Clip], aspect: (Int, Int), _ on: @escaping OnP) async throws -> Clip {
        let u = Array(src.prefix(lay.cells.count))
        if u.count < 2 { throw AppError(tr("Kamida 2 ta fayl tanlang", "Выберите минимум 2 файла")) }
        let v = u.filter { !$0.isPhoto }.map(\.srcDurUs), len = v.isEmpty ? 4 * second : min(60 * second, v.max()!)
        let f = UIGraphicsImageRendererFormat()
        f.scale = 1
        let z = CGSize(width: aspect.0, height: aspect.1), back = Media.newFile(pid, "kollajfon", "jpg")
        try UIGraphicsImageRenderer(size: z, format: f).image { c in UIColor.black.setFill(); c.fill(CGRect(origin: .zero, size: z)) }.jpegData(compressionQuality: 0.8)?.write(to: back)
        defer { try? FileManager.default.removeItem(at: back) }
        var c = Clip(path: back.lastPathComponent, srcDurUs: photoMaxUs, isPhoto: true, name: tr("Kollaj", "Коллаж"))
        c.width = aspect.0
        c.height = aspect.1
        c.outUs = len
        c.fill = true
        var p = Project(name: "", clips: [c])
        p.id = pid
        p.ratio = .original
        p.layers = lay.layers(u, aspect: Double(aspect.0) / Double(aspect.1), len: len)
        // Qisqa video oxirgi kadrida to‘xtab turadi
        for i in p.layers.indices { p.layers[i].endUs = len }
        var r = try await bake(p, c, fps: 30, tag: "kollaj") { on($0, tr("Kollaj yig‘ilmoqda", "Собираем коллаж")) }
        r.hasAudio = u.contains { $0.hasAudio }
        return r
    }
}

private extension Clip {
    /// Stabilizatsiyadan keyin solishtirish uchun asl manzil saqlanadi.
    func keeping(_ o: Clip) -> Clip {
        var c = self
        c.origPath = o.path
        c.origIn = o.inUs
        c.origOut = o.outUs
        return c
    }
}

/// Avtomontaj uchun kadr tahlili.
actor Analyzer {
    static let shared = Analyzer()
    private var jobs: [String: Task<[FrameScore], Never>] = [:]

    /// Butun video emas, 3–16 ta nuqta ochiladi, har birida ikki yaqin kadr. Bir fayl ikki marta tahlil qilinmaydi.
    func scores(_ u: URL, _ dur: Us) async -> [FrameScore] {
        if let j = jobs[u.path] { return await j.value }
        let j = Task.detached(priority: .userInitiated) { await Self.work(u, dur) }
        jobs[u.path] = j
        return await j.value
    }
    private var metas: [String: FrameScore.Meta] = [:]
    /// Kadrlarni ochmasdan, fayl jadvalidan: kadr tezligi va yozuv uzilgan joylar.
    func meta(_ u: URL) async -> FrameScore.Meta {
        if let m = metas[u.path] { return m }
        var m = FrameScore.Meta(fps: 30)
        if let t = try? await AVURLAsset(url: u).loadTracks(withMediaType: .video).first {
            if let f = try? await t.load(.nominalFrameRate), f > 1 { m.fps = Double(f) }
            if let c = t.makeSampleCursorAtFirstSampleInDecodeOrder() {
                var s: [Us] = [], n = 0
                repeat { if c.currentSampleSyncInfo.sampleIsFullSync.boolValue { s.append(c.presentationTimeStamp.us) }; n += 1 } while n < 20_000 && c.stepInDecodeOrder(byCount: 1) == 1
                m.cuts = FrameScore.breaks(s)
            }
        }
        metas[u.path] = m
        return m
    }
    private static func work(_ u: URL, _ dur: Us) async -> [FrameScore] {
        let g = AVAssetImageGenerator(asset: AVURLAsset(url: u))
        g.appliesPreferredTrackTransform = true
        g.maximumSize = CGSize(width: 128, height: 128)
        g.requestedTimeToleranceBefore = CMTime(value: 1, timescale: 30)
        g.requestedTimeToleranceAfter = CMTime(value: 1, timescale: 30)
        let gap: Us = 130_000, n = min(16, max(3, Int(dur / 1_500_000)))
        let times = (0..<n).flatMap { i -> [CMTime] in let t = max(0, Us(Double(dur) * (Double(i) + 0.5) / Double(n)) - gap / 2); return [CMTime(us: t), CMTime(us: min(dur - 1, t + gap))] }
        var r: [FrameScore] = [], first: (Us, [UInt8])?, i = 0
        for await x in g.images(for: times) {
            defer { i += 1 }
            let c = try? x.image
            if i % 2 == 0 { first = c.map { (x.requestedTime.us, gray($0)) }; if let f = first { r.append(FrameScore(t: f.0, pixels: f.1, previous: nil)) }; continue }
            guard let c, let f = first else { continue }
            let q = FrameScore(t: x.requestedTime.us, pixels: gray(c), previous: f.1, gap: max(1, x.requestedTime.us - f.0))
            r[r.count - 1].diff = q.diff
            r.append(q)
        }
        return FrameScore.rate(r)
    }
    static func gray(_ i: CGImage) -> [UInt8] {
        let n = FrameScore.side
        var p = [UInt8](repeating: 0, count: n * n)
        p.withUnsafeMutableBytes { b in
            let c = CGContext(data: b.baseAddress, width: n, height: n, bitsPerComponent: 8, bytesPerRow: n, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)
            c?.interpolationQuality = .medium
            c?.draw(i, in: CGRect(x: 0, y: 0, width: n, height: n))
        }
        return p
    }
}
