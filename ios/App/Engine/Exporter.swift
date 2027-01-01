import AVFoundation
import AYCore
import ImageIO
import Photos
import UIKit
import UniformTypeIdentifiers

enum Exporter {
    static func estimate(_ p: Project, _ o: ExportOpts) -> Int64 {
        let s = Double(p.totalUs) / 1e6
        if o.format == "m4a" { return Int64(s * 24_000) }
        let z = p.size(o.format == "gif" ? min(480, o.short) : o.short)
        if o.format == "gif" { return Int64(s * 12 * Double(z.w * z.h) * 0.45) }
        return Int64(s * Double(Pipe.bitrate(z.w, z.h, o.fps, o.quality) + 192_000) / 8)
    }

    /// Boshlashdan oldin aniqlanadigan to‘siqlar.
    static func problem(_ p: Project, _ o: ExportOpts) -> String? {
        if p.clips.isEmpty { return tr("Loyihada video yoki rasm yo‘q", "В проекте нет видео или фото") }
        if let m = p.files.first(where: { f in (p.clips.contains { $0.path == f } || p.layers.contains { $0.path == f } || p.audios.contains { $0.path == f }) && !Media.exists(p.id, f) }) {
            let n = p.clips.first { $0.path == m }?.name ?? p.audios.first { $0.path == m }?.name ?? p.layers.first { $0.path == m }?.text ?? m
            return tr("«\(n)» fayli topilmadi. Tahrirda uni qayta bog‘lang.", "Файл «\(n)» не найден. Привяжите его заново в монтаже.")
        }
        let need = estimate(p, o) * 2 + 100_000_000
        if Media.freeBytes() < need { return tr("Telefonda \(need / 1_048_576) MB bo‘sh joy kerak. Joy bo‘shating yoki kichikroq o‘lcham tanlang.", "Нужно \(need / 1_048_576) МБ свободного места. Освободите его или выберите размер меньше.") }
        if o.format == "gif", p.totalUs > 30 * second { return tr("GIF uchun rolik 30 soniyadan qisqa bo‘lsin", "Для GIF ролик должен быть короче 30 секунд") }
        return nil
    }

    static func run(_ p: Project, _ o: ExportOpts, progress: @escaping (Double) -> Void) async throws -> URL {
        let ext = o.format, out = Media.temp(ext)
        switch o.format {
        case "gif": try await gif(p, o, out, progress)
        case "m4a": try await sound(p, out, progress)
        default:
            let b = try await Composer.build(p, short: o.short, fps: o.fps), z = p.size(o.short), n = p.frames(o.fps)
            let s = try await Source(b, to: p.totalUs)
            defer { s.cancel() }
            var art: Data?
            if p.coverUs >= 0, let i = try? await Composer.still(p, at: p.coverUs, short: 720) { art = UIImage(cgImage: i).jpegData(compressionQuality: 0.88) }
            try await Pipe.write(to: out, width: z.w, height: z.h, fps: o.fps, frames: n, bitrate: Pipe.bitrate(z.w, z.h, o.fps, o.quality), artwork: art, video: { try s.frame() }, audio: { try s.sound() }, progress: progress)
        }
        // Tushunarli nom: «Loyiha 31.12 14-05.mp4»
        let bad = CharacterSet(charactersIn: "/\\:?%*|\"<>\n")
        let name = p.name.components(separatedBy: bad).joined(separator: "-").trimmingCharacters(in: .whitespaces)
        let d = FileManager.default.temporaryDirectory.appendingPathComponent(newId())
        try FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        let fin = d.appendingPathComponent((name.isEmpty ? "RamzFilm" : name) + "." + ext)
        try FileManager.default.moveItem(at: out, to: fin)
        return fin
    }

    private static func sound(_ p: Project, _ out: URL, _ on: @escaping (Double) -> Void) async throws {
        let b = try await Composer.build(p, short: 240, fps: 30), s = try await Source(b, to: p.totalUs, video: false)
        defer { s.cancel() }
        let f = try AVAudioFile(forWriting: out, settings: [AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: Pipe.rate, AVNumberOfChannelsKey: 2, AVEncoderBitRateKey: 192_000])
        let total = Int(Double(p.totalUs) * Double(Pipe.rate) / 1e6)
        var lim = Limiter(), pos = 0, ended = false
        while pos < total {
            try Task.checkCancellation()
            var x: [Float]
            if ended { x = [Float](repeating: 0, count: 8192) } else if let y = try s.sound() { x = lim.process(y) } else { x = lim.process([], last: true); ended = true }
            x = Array(x.prefix((total - pos) * 2))
            let n = x.count / 2
            if n == 0 { continue }
            guard let q = AVAudioPCMBuffer(pcmFormat: f.processingFormat, frameCapacity: AVAudioFrameCount(n)), let ch = q.floatChannelData else { throw AppError("PCM") }
            q.frameLength = AVAudioFrameCount(n)
            for i in 0..<n { ch[0][i] = x[i * 2]; ch[1][i] = x[i * 2 + 1] }
            try f.write(from: q)
            pos += n
            on(Double(pos) / Double(total))
        }
    }

    private static func gif(_ p: Project, _ o: ExportOpts, _ out: URL, _ on: @escaping (Double) -> Void) async throws {
        let fps = 12, b = try await Composer.build(p, short: min(480, o.short), fps: fps), n = p.frames(fps)
        let s = try await Source(b, to: p.totalUs, audio: false)
        defer { s.cancel() }
        guard let d = CGImageDestinationCreateWithURL(out as CFURL, UTType.gif.identifier as CFString, n, nil) else { throw AppError(tr("GIF yozilmadi", "GIF не записался")) }
        CGImageDestinationSetProperties(d, [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFLoopCount: 0]] as CFDictionary)
        var last: CGImage?
        for i in 0..<n {
            try Task.checkCancellation()
            if let f = try s.frame() { let c = CIImage(cvPixelBuffer: f, options: [.colorSpace: NSNull()]); last = Painter.context.createCGImage(c, from: c.extent, format: .BGRA8, colorSpace: Painter.rgb) }
            if let last { CGImageDestinationAddImage(d, last, [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFDelayTime: 1.0 / Double(fps)]] as CFDictionary) }
            on(Double(i) / Double(n))
        }
        if !CGImageDestinationFinalize(d) { throw AppError(tr("GIF yozilmadi", "GIF не записался")) }
    }

    /// Foto ilovasiga yozadi; faqat «qo‘shish» ruxsati so‘raladi.
    static func toPhotos(_ u: URL, gif: Bool) async throws {
        let st = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard st == .authorized || st == .limited else {
            throw AppError(tr("Foto ilovasiga yozish ruxsati berilmagan. Sozlamalar → Ramz-film media → Foto bo‘limida yoqing yoki faylni boshqa joyga saqlang.", "Нет разрешения на запись в Фото. Включите в Настройках → Ramz-film media → Фото или сохраните файл в другое место."))
        }
        try await PHPhotoLibrary.shared().performChanges {
            let r = PHAssetCreationRequest.forAsset(), opt = PHAssetResourceCreationOptions()
            opt.originalFilename = u.lastPathComponent
            r.addResource(with: gif ? .photo : .video, fileURL: u, options: opt)
        }
    }
}

/// Eksport holati: ekran almashsa ham davom etadi. iOS fonda grafikani to‘xtatadi, shuning uchun ilovaga qaytganda o‘zi qayta boshlanadi.
@MainActor
final class ExportJob: ObservableObject {
    enum State { case idle, run(Double, Int), done(URL, saved: Bool, bytes: Int64, sec: Int), unsaved(URL, String), fail(String) }
    static let shared = ExportJob()
    @Published var state = State.idle
    @Published var paused = false
    private var task: Task<Void, Never>?, p: Project?, o = ExportOpts(), background = false
    private var bg = UIBackgroundTaskIdentifier.invalid
    var running: Bool { if case .run = state { return true }; return false }

    private init() {
        let n = NotificationCenter.default
        n.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { _ in Task { @MainActor in ExportJob.shared.background = true } }
        n.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { _ in Task { @MainActor in ExportJob.shared.back() } }
    }
    private func back() {
        background = false
        if paused, let p { paused = false; start(p, o) }
    }

    func start(_ p: Project, _ o: ExportOpts) {
        cancelTask()
        self.p = p
        self.o = o
        paused = false
        state = .run(0, -1)
        UIApplication.shared.isIdleTimerDisabled = true
        bg = UIApplication.shared.beginBackgroundTask { Task { @MainActor in ExportJob.shared.endBg() } }
        let t0 = Date()
        task = Task { [weak self] in
            do {
                let u = try await Exporter.run(p, o) { v in
                    Task { @MainActor in
                        guard let self, self.running else { return }
                        let e = Date().timeIntervalSince(t0)
                        self.state = .run(v, v > 0.04 && e > 2 ? Int(e / v * (1 - v)) : -1)
                    }
                }
                try Task.checkCancellation()
                let size = Int64((try? u.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0), sec = Int(Date().timeIntervalSince(t0))
                if o.format == "m4a" { self?.finish(.done(u, saved: false, bytes: size, sec: sec)); return }
                do { try await Exporter.toPhotos(u, gif: o.format == "gif"); self?.finish(.done(u, saved: true, bytes: size, sec: sec)) } catch { self?.finish(.unsaved(u, error.localizedDescription)) }
            } catch is CancellationError { self?.endBg() } catch {
                guard let self, !Task.isCancelled else { return }
                if self.background || UIApplication.shared.applicationState == .background { self.paused = true; self.endBg() } else { self.finish(.fail(error.localizedDescription)) }
            }
        }
    }
    private func finish(_ s: State) {
        state = s
        UIApplication.shared.isIdleTimerDisabled = false
        endBg()
    }
    private func endBg() {
        if bg != .invalid { UIApplication.shared.endBackgroundTask(bg) }
        bg = .invalid
    }
    private func cancelTask() { task?.cancel(); task = nil }
    func cancel() { cancelTask(); paused = false; finish(.idle) }
    func reset() { if !running { state = .idle } }
}
