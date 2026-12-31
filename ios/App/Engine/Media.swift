import AVFoundation
import AYCore
import ImageIO
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

extension CMTime {
    init(us: Us) { self.init(value: us, timescale: 1_000_000) }
    var us: Us { isNumeric ? Us((seconds * 1e6).rounded()) : 0 }
}

/// Fayllar: Application Support/projects/<id>/{project.json, media/}. Klip faqat fayl nomini saqlaydi, chunki iOS papka yo‘lini o‘zgartirib turadi.
enum Media {
    static let support: URL = {
        let u = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }()
    static var root: URL { support.appendingPathComponent("projects") }
    static func dir(_ pid: String) -> URL { root.appendingPathComponent(pid) }
    static func media(_ pid: String) -> URL {
        let u = dir(pid).appendingPathComponent("media")
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }
    static func url(_ pid: String, _ path: String) -> URL {
        path.hasPrefix("lib:") ? Library.url(String(path.dropFirst(4))) : media(pid).appendingPathComponent(path)
    }
    static func exists(_ pid: String, _ path: String) -> Bool { FileManager.default.fileExists(atPath: url(pid, path).path) }
    static func newFile(_ pid: String, _ tag: String, _ ext: String) -> URL { media(pid).appendingPathComponent("\(newId())_\(tag).\(ext)") }
    static func temp(_ ext: String) -> URL { FileManager.default.temporaryDirectory.appendingPathComponent("\(newId()).\(ext)") }

    static func freeBytes() -> Int64 {
        let v = try? support.resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey])
        return v?.volumeAvailableCapacityForImportantUsage ?? Int64.max
    }

    // MARK: Loyihalar
    static func save(_ p: Project) throws { try ProjectFile.save(p, to: dir(p.id)) }
    static func load(_ id: String) -> Project? { ProjectFile.load(dir(id)) }
    static func list() -> [Project] {
        let a = (try? FileManager.default.contentsOfDirectory(at: root, includingPropertiesForKeys: nil)) ?? []
        return a.compactMap { ProjectFile.load($0) }.filter { !$0.clips.isEmpty || !$0.layers.isEmpty || !$0.audios.isEmpty }.sorted { $0.updated > $1.updated }
    }
    static func delete(_ id: String) { try? FileManager.default.removeItem(at: dir(id)) }
    static func duplicate(_ p: Project) throws {
        var q = p
        q.id = newId()
        q.name += tr(" (nusxa)", " (копия)")
        q.updated = Us(Date().timeIntervalSince1970 * 1000)
        try FileManager.default.copyItem(at: dir(p.id), to: dir(q.id))
        try save(q)
    }
    /// Loyihada ishlatilmayotgan nusxalarni tozalaydi.
    static func prune(_ p: Project) {
        let used = p.files
        for f in (try? FileManager.default.contentsOfDirectory(at: media(p.id), includingPropertiesForKeys: nil)) ?? [] where !used.contains(f.lastPathComponent) {
            try? FileManager.default.removeItem(at: f)
        }
    }
    static func cleanTemp() {
        let t = FileManager.default.temporaryDirectory
        for f in (try? FileManager.default.contentsOfDirectory(at: t, includingPropertiesForKeys: nil)) ?? [] { try? FileManager.default.removeItem(at: f) }
    }

    static func coverURL(_ id: String) -> URL { dir(id).appendingPathComponent("muqova.jpg") }
    static func writeCover(_ p: Project) async {
        guard let c = p.clips.first else { return }
        let at = p.coverUs >= 0 && p.coverUs < c.durUs ? c.inUs + p.coverUs : c.inUs + 200_000
        guard let i = await Thumbs.shared.frame(url(p.id, c.path), photo: c.isPhoto, at: at, side: 480) else { return }
        try? UIImage(cgImage: i).jpegData(compressionQuality: 0.85)?.write(to: coverURL(p.id))
    }

    // MARK: Import
    private static let imageExt: Set<String> = ["jpg", "jpeg", "png", "heic", "heif", "webp", "tiff", "bmp", "gif"]

    static func image(_ u: URL, side: Int) -> CGImage? {
        guard let s = CGImageSourceCreateWithURL(u as CFURL, nil) else { return nil }
        let o: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: side]
        return CGImageSourceCreateThumbnailAtIndex(s, 0, o as CFDictionary)
    }

    private static func photo(_ u: URL, _ pid: String, _ name: String, side: Int, png: Bool) throws -> (String, Int, Int) {
        guard let i = image(u, side: side) else { throw AppError(tr("«\(name)» rasmini ochib bo‘lmadi. JPEG yoki PNG ko‘rinishida saqlab, qayta qo‘shing.", "Не удалось открыть «\(name)». Сохраните как JPEG или PNG и добавьте снова.")) }
        let w = max(2, i.width / 2 * 2), h = max(2, i.height / 2 * 2)
        let f = UIGraphicsImageRendererFormat()
        f.scale = 1
        f.opaque = !png
        let r = UIGraphicsImageRenderer(size: CGSize(width: w, height: h), format: f).image { _ in UIImage(cgImage: i).draw(in: CGRect(x: 0, y: 0, width: w, height: h)) }
        let o = newFile(pid, "rasm", png ? "png" : "jpg")
        let d = png ? r.pngData() : r.jpegData(compressionQuality: 0.94)
        try d?.write(to: o)
        return (o.lastPathComponent, w, h)
    }

    struct Info { var durUs: Us; var w: Int; var h: Int; var video: Bool; var audio: Bool; var hdr: Bool }
    static func probe(_ u: URL) async -> Info? {
        let a = AVURLAsset(url: u, options: [AVURLAssetPreferPreciseDurationAndTimingKey: true])
        guard let d = try? await a.load(.duration), let v = try? await a.loadTracks(withMediaType: .video), let s = try? await a.loadTracks(withMediaType: .audio) else { return nil }
        var i = Info(durUs: d.us, w: 0, h: 0, video: !v.isEmpty, audio: !s.isEmpty, hdr: false)
        if let t = v.first {
            guard let (n, m, r) = try? await t.load(.naturalSize, .preferredTransform, .timeRange) else { return nil }
            let z = CGRect(origin: .zero, size: n).applying(m)
            i.w = Int(abs(z.width).rounded())
            i.h = Int(abs(z.height).rounded())
            i.durUs = min(i.durUs, r.duration.us)
            i.hdr = (try? await t.load(.mediaCharacteristics).contains(.containsHDRVideo)) ?? false
        }
        return i
    }

    static func clip(_ f: URL, _ name: String) async throws -> Clip {
        guard let i = await probe(f), i.video, i.durUs >= 100_000, i.w > 0 else {
            try? FileManager.default.removeItem(at: f)
            throw AppError(tr("«\(name)» formati qo‘llanmaydi. MP4 yoki MOV video tanlang.", "Формат «\(name)» не поддерживается. Выберите видео MP4 или MOV."))
        }
        var c = Clip(path: f.lastPathComponent, srcDurUs: i.durUs, name: name)
        c.hasAudio = i.audio
        c.width = i.w
        c.height = i.h
        c.hdr = i.hdr
        return c
    }

    /// Fayl loyiha papkasiga nusxalanadi; asl fayl o‘zgarmaydi.
    static func importVisual(_ u: URL, _ pid: String, name: String? = nil) async throws -> Clip {
        let n = name ?? u.lastPathComponent, scoped = u.startAccessingSecurityScopedResource()
        defer { if scoped { u.stopAccessingSecurityScopedResource() } }
        if imageExt.contains(u.pathExtension.lowercased()) {
            let (f, w, h) = try photo(u, pid, n, side: 2560, png: false)
            var c = Clip(path: f, srcDurUs: photoMaxUs, isPhoto: true, name: n)
            c.outUs = 3 * second
            c.width = w
            c.height = h
            return c
        }
        return try await clip(try copy(u, pid, n), n)
    }

    private static func copy(_ u: URL, _ pid: String, _ n: String) throws -> URL {
        let size = Int64((try? u.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0)
        if freeBytes() < size + 50_000_000 { throw AppError(tr("«\(n)»: telefonda bo‘sh joy yetmaydi", "«\(n)»: не хватает места на телефоне")) }
        let f = newFile(pid, "asl", u.pathExtension.isEmpty ? "mov" : u.pathExtension.lowercased())
        do { try FileManager.default.copyItem(at: u, to: f) } catch { throw AppError(tr("«\(n)» faylini o‘qib bo‘lmadi. Boshqa fayl tanlang.", "Не удалось прочитать «\(n)». Выберите другой файл.")) }
        return f
    }

    static func importLayer(_ u: URL, _ pid: String) async throws -> Layer {
        let n = u.lastPathComponent, scoped = u.startAccessingSecurityScopedResource()
        defer { if scoped { u.stopAccessingSecurityScopedResource() } }
        if imageExt.contains(u.pathExtension.lowercased()) {
            let (f, w, h) = try photo(u, pid, n, side: 1600, png: true)
            var l = Layer(.image, text: n, path: f)
            l.vw = w
            l.vh = h
            return l
        }
        let c = try await clip(try copy(u, pid, n), n)
        var l = Layer(.video, text: n, path: c.path)
        l.vw = c.width
        l.vh = c.height
        l.srcDurUs = c.srcDurUs
        l.hasAudio = c.hasAudio
        return l
    }

    static func importAudio(_ u: URL, _ pid: String) async throws -> AudioTrack {
        let n = u.lastPathComponent, scoped = u.startAccessingSecurityScopedResource()
        defer { if scoped { u.stopAccessingSecurityScopedResource() } }
        var f = try copy(u, pid, n)
        guard let i = await probe(f), i.audio, i.durUs > 50_000 else {
            try? FileManager.default.removeItem(at: f)
            throw AppError(tr("«\(n)» faylida ovoz topilmadi. MP3, M4A yoki WAV tanlang.", "В «\(n)» нет звука. Выберите MP3, M4A или WAV."))
        }
        if i.video {
            let o = newFile(pid, "ovoz", "m4a")
            try await Proc.extractAudio(f, from: 0, to: i.durUs, speed: 1, out: o)
            try? FileManager.default.removeItem(at: f)
            f = o
        }
        var a = AudioTrack(path: f.lastPathComponent, name: n, srcDurUs: i.durUs)
        a.fadeOutUs = 1_000_000
        return a
    }

    /// Foto oynasidan tanlangan elementni vaqtinchalik faylga oladi.
    static func file(from item: PhotosPickerItem) async throws -> URL {
        struct Movie: Transferable {
            let url: URL
            static var transferRepresentation: some TransferRepresentation {
                FileRepresentation(importedContentType: .movie) { r in
                    let u = Media.temp(r.file.pathExtension.isEmpty ? "mov" : r.file.pathExtension)
                    try FileManager.default.copyItem(at: r.file, to: u)
                    return Movie(url: u)
                }
            }
        }
        let fail = AppError(tr("Fayl ochilmadi. iCloud’da bo‘lsa, internetni tekshiring yoki boshqa fayl tanlang.", "Файл не открылся. Если он в iCloud, проверьте интернет или выберите другой."))
        if item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) || $0.conforms(to: .video) }) {
            guard let m = try await item.loadTransferable(type: Movie.self) else { throw fail }
            return m.url
        }
        guard let d = try await item.loadTransferable(type: Data.self) else { throw fail }
        let ext = item.supportedContentTypes.first?.preferredFilenameExtension ?? "jpg"
        let u = temp(ext)
        try d.write(to: u)
        return u
    }
}

/// Vaqt chizig‘i rasmlari va ovoz to‘lqinlari.
actor Thumbs {
    static let shared = Thumbs()
    private let images = NSCache<NSString, CGImage>()
    private var waves: [String: [Float]] = [:]
    private var gens: [URL: AVAssetImageGenerator] = [:]

    init() { images.countLimit = 400 }

    func frame(_ u: URL, photo: Bool, at t: Us, side: CGFloat, exact: Bool = false) async -> CGImage? {
        let k = "\(u.lastPathComponent)@\(photo ? 0 : t / 250_000)@\(Int(side))\(exact ? "!" : "")" as NSString
        if let i = images.object(forKey: k) { return i }
        var r: CGImage?
        if photo { r = Media.image(u, side: Int(side * 1.8)) } else {
            let g = gens[u] ?? AVAssetImageGenerator(asset: AVURLAsset(url: u))
            gens[u] = g
            g.appliesPreferredTrackTransform = true
            g.maximumSize = CGSize(width: side * 2, height: side)
            let tol = exact ? CMTime.zero : CMTime(value: 1, timescale: 2)
            g.requestedTimeToleranceBefore = tol
            g.requestedTimeToleranceAfter = tol
            r = try? await g.image(at: CMTime(us: t)).image
        }
        if let r { images.setObject(r, forKey: k) }
        return r
    }

    /// Har 50 ms dagi eng baland qiymat (0…1).
    func peaks(_ u: URL) async -> [Float] {
        if let w = waves[u.path] { return w }
        let pcm = (try? await PCM.read(u, rate: 8000)) ?? [], step = 400
        var w: [Float] = [], i = 0
        w.reserveCapacity(pcm.count / step + 1)
        while i < pcm.count {
            var m: Float = 0
            for j in i..<min(pcm.count, i + step) { m = max(m, abs(pcm[j])) }
            w.append(m)
            i += step
        }
        waves[u.path] = w
        return w
    }

    /// Chizish uchun: eng baland joyi 1 ga keltirilgan.
    func wave(_ u: URL) async -> [Float] {
        let w = await peaks(u), top = max(0.0001, w.max() ?? 1)
        return w.map { $0 / top }
    }
}
