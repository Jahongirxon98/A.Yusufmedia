import AVFoundation
import AYCore
import CoreImage
import XCTest
@testable import RamzFilmMedia

/// Haqiqiy eksport va qayta ishlash sinovlari (simulyator yoki iPhone). Rasmlar /tmp/ay papkasiga tushadi.
final class EngineTests: XCTestCase {
    let pid = "sinov-" + newId()
    static let out: URL = { let u = URL(fileURLWithPath: "/tmp/ay"); try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true); return u }()
    override func tearDown() { Media.delete(pid) }

    /// Har soniyada rangi o‘zgaradigan, oq kvadrati suriluvchi video; ovozi — 440 Hz.
    func video(_ sec: Double, _ w: Int = 720, _ h: Int = 1280, fps: Int = 30, tone: Bool = true, shift: @escaping (Int) -> (Double, Double) = { _ in (0, 0) }, green: Bool = false) async throws -> Clip {
        let u = Media.newFile(pid, "v", "mp4"), n = Int(sec * Double(fps)), size = CGSize(width: w, height: h)
        var i = 0, a = 0
        try await Pipe.write(to: u, width: w, height: h, fps: fps, frames: n, bitrate: 6_000_000, video: {
            defer { i += 1 }
            let cols: [CIColor] = [CIColor(red: 0.8, green: 0.2, blue: 0.2), CIColor(red: 0.2, green: 0.6, blue: 0.3), CIColor(red: 0.2, green: 0.3, blue: 0.8), CIColor(red: 0.8, green: 0.7, blue: 0.2)]
            let r = CGRect(origin: .zero, size: size), s = shift(i)
            var img = CIImage(color: green ? CIColor(red: 0, green: 1, blue: 0) : cols[(i / fps) % 4]).cropped(to: r)
            for k in 0..<12 { img = CIImage(color: k % 2 == 0 ? .white : .black).cropped(to: CGRect(x: Double((k * 193) % w) + s.0, y: Double((k * 317) % h) + s.1, width: Double(w) / 9, height: Double(w) / 9)).composited(over: img) }
            var b: CVPixelBuffer?
            CVPixelBufferCreate(nil, w, h, kCVPixelFormatType_32BGRA, [kCVPixelBufferIOSurfacePropertiesKey: [:]] as CFDictionary, &b)
            Painter.context.render(img.cropped(to: r), to: b!, bounds: r, colorSpace: nil)
            return b
        }, audio: {
            guard tone, a < Int(sec * 44100) else { return nil }
            var x: [Float] = []
            for _ in 0..<4096 { let v = Float(sin(Double(a) * 2 * .pi * 440 / 44100)) * 0.4; x += [v, v]; a += 1 }
            return x
        }, progress: { _ in })
        return try await Media.clip(u, "sinov")
    }
    func project(_ c: [Clip]) -> Project { var p = Project(name: "Sinov", clips: c); p.id = pid; return p }
    func info(_ u: URL) async throws -> (n: Int, dur: Double, w: Int, h: Int, audio: Double) {
        let a = AVURLAsset(url: u), t = try await a.loadTracks(withMediaType: .video)[0], z = try await t.load(.naturalSize), r = try AVAssetReader(asset: a), o = AVAssetReaderTrackOutput(track: t, outputSettings: nil)
        r.add(o); r.startReading()
        var n = 0
        while let s = o.copyNextSampleBuffer() { n += CMSampleBufferGetNumSamples(s) }
        let at = try await a.loadTracks(withMediaType: .audio).first
        return (n, try await t.load(.timeRange).duration.seconds, Int(z.width), Int(z.height), try await at?.load(.timeRange).duration.seconds ?? 0)
    }
    func save(_ i: CGImage?, _ n: String) { if let i { try? UIImage(cgImage: i).jpegData(compressionQuality: 0.8)?.write(to: Self.out.appendingPathComponent(n + ".jpg")) } }
    /// O‘rtadagi nuqta rangi (0…255).
    func px(_ i: CGImage, _ x: Double, _ y: Double) -> [Int] {
        var b = [UInt8](repeating: 0, count: 4)
        let c = CGContext(data: &b, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
        c.draw(i, in: CGRect(x: -x * Double(i.width), y: -(1 - y) * Double(i.height), width: Double(i.width), height: Double(i.height)))
        return b.prefix(3).map(Int.init)
    }

    func testKinoExport() async throws {
        let src = [try await video(8), Sample.clips(1)[0], try await video(12, 1280, 720), Sample.clips(1, seed: 3)[0], try await video(6)]
        var p = try Auto.build(src, mood: Mood.all[0], total: 15 * second, beats: [], hasMusic: true, scores: [:], name: "Kino")
        p.id = pid
        var m = Library.shared.audio(Library.shared.tracks[0]); m.outUs = 15 * second; p.audios = [m]
        let u = try await Exporter.run(p, ExportOpts()) { _ in }, i = try await info(u)
        XCTAssertEqual(i.n, 450); XCTAssertEqual(i.dur, 15, accuracy: 0.001); XCTAssertEqual(i.w, 1080); XCTAssertEqual(i.h, 1920); XCTAssertEqual(i.audio, 15, accuracy: 0.05)
        for f in [(720, 60), (720, 24)] { let v = try await Exporter.run(p, ExportOpts(short: f.0, fps: f.1)) { _ in }; let k = try await info(v); XCTAssertEqual(k.n, 15 * f.1); XCTAssertEqual(k.h, 1280) }
    }
    func testTemplates() async throws {
        for (k, r) in Library.shared.templates.enumerated() {
            var p = try Library.shared.build(r, clips: Sample.clips(r.assets, seed: k), name: r.id); p.id = pid
            let i = try await Composer.still(p, at: p.totalUs / 9, short: 360); XCTAssertNotNil(i, r.id); if k % 5 == 0 { save(i, "shablon_\(r.id)") }
        }
    }
    func testTransitions() async throws {
        var a = Sample.clips(2, seed: 1); a[0].fill = true; a[1].fill = true
        for t in Looks.transitions.dropFirst() {
            var p = project(a); p.clips[0].transition = t.id; p.clips[0].transUs = second
            let s = p.segs[1].startUs, i = try await Composer.still(p, at: s + 500_000, short: 360), z = try await Composer.still(p, at: s + 990_000, short: 360), n = try await Composer.still(p, at: s + 1_200_000, short: 360)
            save(i, "otish_\(t.id)"); let q = px(z!, 0.5, 0.93), e = px(n!, 0.5, 0.93); if t.id != "dissolve" { XCTAssertLessThan(zip(q, e).map { abs($0 - $1) }.max()!, 40, t.id) }
        }
    }
    func testLooks() async throws {
        let c = Sample.clips(1)[0]
        for f in Looks.effects.dropFirst() { var p = project([c]); p.clips[0].effect = f.id; p.clips[0].fill = true; let i = try await Composer.still(p, at: second, short: 360); XCTAssertNotNil(i); save(i, "effekt_\(f.id)") }
        var p = project([c]); p.clips[0].filter = "mono"; p.clips[0].fill = true; let q = px(try await Composer.still(p, at: second, short: 360)!, 0.5, 0.4); XCTAssertLessThan(abs(q[0] - q[2]), 8)
        // VHS kadrni qoraytirmasligi kerak
        func lum(_ e: String) async throws -> Int { var k = project([c]); k.clips[0].effect = e; k.clips[0].fill = true; let i = try await Composer.still(k, at: second, short: 360)!; return Analyzer.gray(i).reduce(0) { $0 + Int($1) } / 2304 }
        let l0 = try await lum("none"); for e in ["vhs", "grain", "shake"] { let l = try await lum(e); XCTAssertLessThan(abs(l - l0), 25, e) }
        p = project([c]); p.bgBlur = false; p.clips[0].cropB = 0.4; save(try await Composer.still(p, at: second, short: 360), "kesish")
    }
    func testLayers() async throws {
        let v = try await video(8, green: true); var p = project([Sample.clips(1)[0]]); p.clips[0].outUs = 10 * second; p.clips[0].fill = true
        for (i, s) in Style.all.enumerated() { var l = s.apply(Layer(.text, text: "O‘g‘il: \(s.name.uz) Ёлка", end: 10 * second)); l.cy = 0.04 + Double(i) * 0.062; l.scale = 0.8; p.layers.append(l) }
        save(try await Composer.still(p, at: second, short: 720), "matn"); p.layers = []
        for (i, k) in Looks.masks.enumerated() { var l = Layer(.video, path: v.path, start: 5 * second, end: 10 * second); l.vw = v.width; l.vh = v.height; l.srcDurUs = v.srcDurUs; l.hasAudio = true; l.mask = k.id; l.border = 0.04; l.scale = 0.6; l.cx = i % 2 == 0 ? 0.25 : 0.75; l.cy = 0.18 + Double(i / 2) * 0.3; l.chroma = i == 0; l.rotation = Double(i) * 5; p.layers.append(l) }
        let a = try await Composer.still(p, at: 4_900_000, short: 720)!, b = try await Composer.still(p, at: 5_100_000, short: 720)!, e = px(b, 0.75, 0.18); save(b, "pip"); XCTAssertGreaterThan(zip(px(a, 0.75, 0.18), e).map { abs($0 - $1) }.max()!, 30)
        for m in Meme.all { p.layers = [m.layer(at: 0, russian: false)]; save(try await Composer.still(p, at: m.durUs * 55 / 100, short: 360), "mem_\(m.id)") }
        for t in ["karaoke", "typewriter"] { var l = Layer(.text, text: "Bir ikki uch\ntort besh", end: 4 * second); l.textAnim = t; p.layers = [l]; save(try await Composer.still(p, at: 1_600_000, short: 360), "anim_\(t)") }
    }
    func testProc() async throws {
        let v = try await video(4), on: OnP = { _, _ in }
        func still(_ c: Clip, _ t: Us) async throws -> [Int] { px(try await Composer.still(project([c]), at: t, short: 240)!, 0.02, 0.985) }
        let r = try await Proc.reverse(pid, v, on); XCTAssertEqual(Double(r.srcDurUs), 4e6, accuracy: 70_000); let a = try await still(v, 300_000), b = try await still(r, 3_700_000); XCTAssertLessThan(zip(a, b).map { abs($0 - $1) }.max()!, 25)
        let s = try await Proc.slow(pid, v, 0.5, on); XCTAssertEqual(Double(s.srcDurUs), 8e6, accuracy: 100_000)
        let c = try await Proc.speedCurve(pid, v, Curve.all[0], on), w = Curve.all[0].pieces(4 * second).reduce(0) { $0 + $1.dur }; XCTAssertEqual(Double(c.srcDurUs), Double(w), accuracy: 100_000)
        let f = try await Proc.freeze(pid, v, at: second); XCTAssertTrue(f.isPhoto); XCTAssertEqual(f.width, 720)
        let g = try await Proc.collage(pid, CollageLayout.all[4], [v, r, Sample.clips(1)[0], v], aspect: (1080, 1920), on); XCTAssertEqual(g.width, 1080); save(try await Composer.still(project([g]), at: second, short: 360), "kollaj")
        let d = try await Proc.detach(pid, v); XCTAssertEqual(Double(d.srcDurUs), 4e6, accuracy: 80_000)
        for x in Looks.voiceFx.dropFirst() { let u = try await PCM.processed(Media.url(pid, d.path), fx: x.id, denoise: x.id == "echo", gain: 1.5), q = try await PCM.read(u, rate: 8000); XCTAssertGreaterThan(q.map(abs).max() ?? 0, 0.01, x.id) }
    }
    func testStabilize() async throws {
        func jit(_ i: Int) -> (Double, Double) { (14 * sin(Double(i) * 1.9) + 9 * sin(Double(i) * 0.83), 12 * cos(Double(i) * 1.55)) }
        let v = try await video(3, shift: { jit($0) }), r = try await Proc.stabilize(pid, v, strength: 4) { _, _ in }
        XCTAssertEqual(r.origPath, v.path)
        // Kadrlar orasidagi farq kamayishi kerak
        func rough(_ c: Clip) async throws -> Double {
            var prev: [UInt8]?, s = 0.0
            for k in 20..<50 { let g = await Thumbs.shared.frame(Media.url(pid, c.path), photo: false, at: Us(k) * 33_333 + 5000, side: CGFloat(300 + k), exact: true)!; let q = Analyzer.gray(g); if let prev { s += zip(prev, q).reduce(0.0) { $0 + Double(abs(Int($1.0) - Int($1.1))) } }; prev = q }
            return s
        }
        let a = try await rough(v), b = try await rough(r); print("titroq: \(a) → \(b)"); XCTAssertLessThan(b, a * 0.7)
    }
    func testDuck() async throws {
        let v = try await video(4); var p = project([Sample.clips(1)[0], v, Sample.clips(1)[0]]); p.duck = true
        var m = Library.shared.audio(Library.shared.tracks[0]); m.outUs = p.totalUs; p.audios = [m]
        let b = try await Composer.build(p, short: 240, fps: 30), k = b.mix.inputParameters.count; XCTAssertGreaterThanOrEqual(k, 2); XCTAssertTrue(b.missing.isEmpty)
        let u = try await Exporter.run(p, ExportOpts(format: "m4a")) { _ in }, d = try await AVURLAsset(url: u).load(.duration).seconds; XCTAssertEqual(d, Double(p.totalUs) / 1e6, accuracy: 0.1)
        let g = try await Exporter.run({ var q = p; q.clips = [q.clips[0]]; q.audios = []; return q }(), ExportOpts(short: 480, format: "gif")) { _ in }; XCTAssertTrue(FileManager.default.fileExists(atPath: g.path))
    }
    func testMissing() async throws { var p = project([try await video(2)]); p.clips[0].path = "yoq.mp4"; let b = try await Composer.build(p, short: 240, fps: 30); XCTAssertEqual(b.missing, ["yoq.mp4"]); XCTAssertNotNil(Exporter.problem(p, ExportOpts())) }

    /// Shablon ko‘rinishi: Metal shaderlari ishlaydi, kadr ag‘darilmagan, eksport kadrlari aniq sonda.
    func testShablonlar() async throws {
        XCTAssertNotNil(KRender.shared)
        // To‘rt rangli rasm: joylashuv tekshiruvi
        let q = Art.canvas(400, 400) { c in for (i, k) in [UIColor.red, .green, .blue, .yellow].enumerated() { c.setFillColor(k.cgColor); c.fill(CGRect(x: i % 2 * 200, y: i / 2 * 200, width: 200, height: 200)) } }!
        var c = Clip(path: "x", srcDurUs: photoMaxUs, isPhoto: true); c.width = 400; c.height = 400; c.fill = true; c.effect = "k_wave"; c.outUs = 5 * second
        func one(_ c: Clip) -> CGImage { var p = Project(name: "", clips: [c]); p.ratio = .r1_1; let s = CGSize(width: 400, height: 400), i = Painter(p).render(at: second, size: s, frames: [c.id: CIImage(cgImage: q, options: [.colorSpace: NSNull()])]); return Painter.context.createCGImage(i, from: CGRect(origin: .zero, size: s), format: .RGBA8, colorSpace: Painter.rgb)! }
        let a = one(c); save(a, "k_joy"); let tl = px(a, 0.25, 0.25), tr = px(a, 0.75, 0.25), bl = px(a, 0.25, 0.75)
        XCTAssertTrue(tl[0] > 180 && tl[1] < 80 && tl[2] < 80, "\(tl)"); XCTAssertTrue(tr[1] > 180 && tr[0] < 80, "\(tr)"); XCTAssertTrue(bl[2] > 180 && bl[0] < 80, "\(bl)")
        c.rotate = 90; let b = one(c); save(b, "k_burish"); let r = px(b, 0.75, 0.25); XCTAssertTrue(r[0] > 180 && r[1] < 80, "\(r)") // qizil burchak o‘ngga o‘tadi
        // Namunalar: hamma shablon bitta rasm ustida
        let ph = Media.image(Library.url("namuna/s1.jpg"), side: 480)!
        for (n, l) in stride(from: 0, to: Kesma.templates.count, by: 41).enumerated().map({ ($0.offset, Array(Kesma.templates[$0.element..<min($0.element + 41, Kesma.templates.count)])) }) {
            let g = UIGraphicsImageRenderer(size: CGSize(width: 14 * 100, height: 3 * 160)).image { _ in for (i, t) in l.enumerated() { let z = Shots.render(ph, t, true); XCTAssertNotNil(z, t.id); if let z { UIImage(cgImage: z).draw(in: CGRect(x: i % 14 * 100, y: i / 14 * 160, width: 98, height: 158)) } } }
            save(g.cgImage, "k_namunalar\(n)")
        }
        // Yozuv va bezak eksport qilinadi
        let src = [try await video(8), Sample.clips(1)[0]], md = await Library.shared.media(pid, src) { _, _ in }
        for ids in [["k_zarba"], ["k_tezlik", "k_xotira"]] {
            var p = Library.shared.build(Kesma.Pick(ids), media: md, name: "k")!; p.id = pid
            let u = try await Exporter.run(p, ExportOpts(short: 540)) { _ in }, i = try await info(u); XCTAssertEqual(i.n, p.frames(30)); XCTAssertEqual(i.w, 540); XCTAssertEqual(i.h, 960); XCTAssertEqual(i.audio, Double(p.totalUs) / 1e6, accuracy: 0.1)
            for k in 0..<4 { save(try await Composer.still(p, at: p.totalUs * Us(k) / 4 + 500_000, short: 540), "k_\(ids.joined())_\(k)") }
        }
    }
}
