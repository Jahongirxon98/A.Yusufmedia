import XCTest
@testable import AYCore

final class CoreTests: XCTestCase {
    static let shared: URL = { var u = URL(fileURLWithPath: #filePath); for _ in 0..<5 { u.deleteLastPathComponent() }; return u.appendingPathComponent("shared") }()
    lazy var base = try! Catalog(Data(contentsOf: Self.shared.appendingPathComponent("AYusuf_48_shablon.json")))
    lazy var extra = try! Catalog(Data(contentsOf: Self.shared.appendingPathComponent("AYusuf_qoshimcha.json")))
    func vid(_ s: Double) -> Clip { Clip(path: newId(), srcDurUs: Us(s * 1e6)) }
    func photo() -> Clip { Clip(path: newId(), srcDurUs: photoMaxUs, isPhoto: true) }

    func testSamarqand() throws {
        let r = base.templates.first { $0.id == "ay-01" }!, b = Montage.bounds(r.weights, 7, r.durUs); XCTAssertEqual((0..<7).map { b[$0 + 1] - b[$0] }, [90, 45, 45, 45, 45, 90, 90])
        let p = try Montage.build((0..<7).map { _ in vid(20) }, r, name: "t"); XCTAssertEqual(p.totalUs, 15 * second); XCTAssertEqual(p.frames(30), 450); XCTAssertTrue(p.clips.dropLast().allSatisfy { $0.transition == "fade" && $0.filter == "warm" && $0.motion == "zoom_in" })
    }
    func testAllTemplates() throws {
        XCTAssertEqual(base.templates.count, 48); XCTAssertEqual(base.categories.count, 8); XCTAssertEqual(extra.templates.count, 30)
        for r in base.templates + extra.templates { for n in Set([1, max(1, r.assets / 2), r.assets, r.assets + 5]) {
            let p = try Montage.build((0..<n).map { $0 % 3 == 2 ? photo() : vid(60) }, r, name: "t"); XCTAssertEqual(p.totalUs, r.durUs, "\(r.id) \(n)"); XCTAssertEqual(p.frames(30), Int((Double(r.durUs) * 30 / 1e6).rounded())); XCTAssertTrue(p.clips.allSatisfy { $0.outUs <= $0.srcDurUs })
            for c in p.clips { XCTAssertTrue(Looks.transitions.contains { $0.id == c.transition }, c.transition); XCTAssertTrue(Looks.filters.contains { $0.id == c.filter }, c.filter); XCTAssertTrue(Looks.motions.contains { $0.id == c.motion }); XCTAssertTrue(Looks.effects.contains { $0.id == c.effect }) } }
            for m in r.memes { XCTAssertEqual(Meme.find(m.id).id, m.id) } }
    }
    func testShortage() throws {
        let r = base.templates[0]; do { _ = try Montage.build((0..<3).map { _ in vid(2) }, r, name: ""); XCTFail() } catch CoreError.shortage(let n, let p) { XCTAssertEqual(n, 15 * second); XCTAssertTrue((5_500_000...6_000_000).contains(p)) }
        XCTAssertEqual(try Montage.build((0..<3).map { _ in vid(2) }, r, name: "", total: 5 * second).totalUs, 5 * second)
        XCTAssertEqual(try Montage.redistribute([0, 150, 300, 450], [60, 1000, 1000]).last, 450)
    }
    func testAutoKino() throws {
        let src = [vid(8), photo(), vid(12), photo(), vid(6)], m = Mood.all[0]; let p = try Auto.build(src, mood: m, total: 15 * second, beats: [], hasMusic: false, scores: [:], name: "")
        let s = p.segs; XCTAssertEqual(s.map { ($0.index < 4 ? s[$0.index + 1].startUs : $0.endUs) - $0.startUs }, [2, 3, 4, 3, 3].map { $0 * second }); XCTAssertEqual(p.clips.map(\.path), src.map(\.path)); XCTAssertEqual(p.frames(30), 450)
        var q = p; q.clips[2].locked = true; let w = try Auto.build(src, mood: m, total: 15 * second, beats: [], hasMusic: false, scores: [:], seed: 1, previous: q, name: ""); XCTAssertEqual(w.clips[2], q.clips[2]); XCTAssertEqual(w.totalUs, 15 * second); XCTAssertNotEqual(w.clips.map(\.transition), p.clips.map(\.transition))
        XCTAssertEqual(try Auto.replace(p, 0, vid(30)).totalUs, 15 * second); XCTAssertThrowsError(try Auto.replace(p, 2, vid(1)))
        XCTAssertEqual(try Auto.build([vid(40)], mood: m, total: 30 * second, beats: [], hasMusic: true, scores: [:], name: "").totalUs, 30 * second)
    }
    func testBeats() {
        var pcm = [Float](repeating: 0, count: 11025 * 20); for i in pcm.indices { let t = Double(i) / 11025; pcm[i] = Float(sin(2 * .pi * 900 * t) * (t.truncatingRemainder(dividingBy: 0.5) < 0.08 ? 0.8 : 0.01)) }
        let b = Beats.detect(pcm); XCTAssertTrue((30...42).contains(b.count), "\(b.count)"); XCTAssertEqual(Montage.snap([0, 2 * second, 5 * second, 15 * second], [100_000, 2_200_000, 4_800_000, 14_900_000]), [0, 2_200_000, 4_800_000, 15 * second])
    }
    func testScores() {
        func f(_ t: Us, _ dark: Bool) -> FrameScore { FrameScore(t: t, pixels: (0..<2304).map { i in dark ? 4 : UInt8((i / 48 + i) % 3 * 90) }, previous: nil) }
        let r = FrameScore.rate((0..<24).map { f(Us($0) * 250_000, $0 < 8) }); XCTAssertGreaterThanOrEqual(FrameScore.windows(r, dur: 6 * second, len: 2 * second)[0].start, 1_800_000)
    }
    func testSubs() {
        let c = Subs.parse(Data("\u{FEFF}1\r\n00:00:01,000 --> 00:00:02,500\r\nO‘g‘lim, <b>g‘alaba!</b>\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nС днём рождения!\r\n".utf8)); XCTAssertEqual(c, [Cue(1_000_000, 2_500_000, "O‘g‘lim, g‘alaba!"), Cue(3_000_000, 4_000_000, "С днём рождения!")])
        XCTAssertEqual(Subs.parse(Subs.srt(c)), c); XCTAssertEqual(Subs.parse("WEBVTT\n\nNOTE x\n\nid\n00:03.000 --> 00:04.000 align:start\nС днём рождения!\n"), [c[1]]); 
        #if canImport(Darwin)
        XCTAssertEqual(Subs.parse("1\n00:00:00,000 --> 00:00:01,000\nПривет\n".data(using: .windowsCP1251)!)[0].text, "Привет")
        #endif
    }
    func testFile() throws {
        let d = FileManager.default.temporaryDirectory.appendingPathComponent(newId()); var p = try Montage.build((0..<3).map { _ in vid(20) }, extra.templates[9], name: "Sinov"); p.clips[0].keys = [Key(0, 0, 0.1, 1.5, 3, 0.5)]; var a = AudioTrack(path: "a", name: "n", srcDurUs: 5 * second); a.beats = [1, 2, 3]; p.audios = [a]
        try ProjectFile.save(p, to: d); XCTAssertEqual(ProjectFile.load(d), p); var q = p; q.name = "2"; try ProjectFile.save(q, to: d); try Data("{buzilgan".utf8).write(to: d.appendingPathComponent("project.json")); XCTAssertEqual(ProjectFile.load(d)?.name, "Sinov")
    }
    func testEditor() {
        var e = EditorCore(Project(name: "t", clips: (0..<3).map { _ in vid(10) })); let p0 = e.project
        for i in 0..<70 { e.sel = .clip(e.project.clips[i % 3].id); e.editClip { $0.volume = Double(i + 1) / 100 } }; let last = e.project; for _ in 0..<70 { e.undo() }; XCTAssertEqual(e.project.clips, p0.clips); for _ in 0..<70 { e.redo() }; XCTAssertEqual(e.project.clips, last.clips)
        e.sel = .none; let tot = e.project.totalUs; XCTAssertTrue(e.split(at: 14 * second)); XCTAssertEqual(e.project.clips.count, 4); XCTAssertEqual(e.project.totalUs, tot); let x = e.project.clips; XCTAssertEqual(x[1].outUs, x[2].inUs)
        e.trimClip(x[0].id, left: false, by: -4 * second); e.trimClip(x[0].id, left: false, by: second); e.done(); XCTAssertEqual(e.project.clips[0].outUs, 7 * second); e.undo(); XCTAssertEqual(e.project.clips[0].outUs, 10 * second); e.move(0, 2); XCTAssertEqual(e.project.clips[2].id, x[0].id)
        var c = vid(3); c.path = "yangi"; e.relink(x[1].path, clip: c); XCTAssertTrue(e.project.clips.allSatisfy { $0.outUs <= $0.srcDurUs && $0.path != x[1].path })
        var l = Layer(.text, text: "a", start: second, end: 5 * second); l.keys = [Key(0, 0.1, 0.5, 1), Key(4 * second, 0.9, 0.5, 1)]; e.add(layer: l); XCTAssertTrue(e.split(at: 3 * second)); let a = e.project.layers; XCTAssertEqual(a.count, 2); XCTAssertEqual(Keys.at(a[0].keys, 2 * second, l.base).x, Keys.at(a[1].keys, 0, l.base).x, accuracy: 1e-9)
    }

    func testColor() {
        XCTAssertTrue(ColorMath.identity(ColorMath.matrix(vid(1)))); var c = vid(1); c.filter = "mono"; let m = ColorMath.matrix(c); for i in 0..<3 { XCTAssertEqual(m[i][0], m[0][0], accuracy: 1e-9); XCTAssertEqual(m[i][0] + m[i][1] + m[i][2], 1, accuracy: 0.01) }
        c.filter = "none"; c.adjust.contrast = 1.5; let k = ColorMath.matrix(c); XCTAssertEqual(k[0][0] * 0.5 + k[0][1] * 0.5 + k[0][2] * 0.5 + k[0][3], 0.5, accuracy: 1e-9)
        let q = ColorMath.chromaCube(color: Int32(bitPattern: 0xFF00FF00), sim: 0.2, blend: 0.1); func a(_ r: Int, _ g: Int, _ b: Int) -> Float { q[(b * 1024 + g * 32 + r) * 4 + 3] }
        XCTAssertEqual(a(0, 31, 0), 0); XCTAssertEqual(a(31, 0, 0), 1); XCTAssertEqual(a(31, 31, 31), 1); XCTAssertEqual(a(28, 22, 18), 1)
        XCTAssertEqual(ColorMath.autoKey(Array(repeating: (20, 200, 30), count: 50)), Int32(bitPattern: 0xFF14C81E)); XCTAssertNil(ColorMath.autoKey(Array(repeating: (120, 110, 100), count: 50)))
    }
    func testGain() {
        let f = Gain.fade(start: second, end: 5 * second, into: second, out: second, volume: 0.8); XCTAssertEqual(Gain.at(f, 1_500_000), 0.4, accuracy: 1e-9); XCTAssertEqual(Gain.at(f, 3 * second), 0.8); XCTAssertEqual(Gain.at(f, 5 * second), 0)
        var lv = [Float](repeating: 0, count: 200); for i in 60..<100 { lv[i] = 0.5 }; for i in 104..<120 { lv[i] = 0.5 }; let d = Duck.curve(lv)
        XCTAssertEqual(Gain.at(d, second), 1); XCTAssertEqual(Gain.at(d, 4 * second), Duck.low, accuracy: 1e-9); XCTAssertEqual(Gain.at(d, 5_100_000), Duck.low, accuracy: 1e-9); XCTAssertEqual(Gain.at(d, 8 * second), 1); XCTAssertEqual(d.map(\.t), d.map(\.t).sorted()); XCTAssertEqual(Set(d.map(\.t)).count, d.count)
        let m = Gain.mul(f, d, second, 5 * second); XCTAssertEqual(Gain.at(m, 3_500_000), 0.8 * Duck.low, accuracy: 1e-9)
    }
    func testSilence() {
        var p = [Float](repeating: 0.5, count: 200); for i in 60..<100 { p[i] = 0.001 }; let c = vid(10), r = Silence.cut(c, p, db: -35, minUs: 500_000); XCTAssertEqual(r.count, 2); XCTAssertEqual(r[0].outUs, 3_080_000); XCTAssertEqual(r[1].inUs, 4_920_000); XCTAssertEqual(r[1].outUs, 10 * second)
        XCTAssertEqual(Silence.cut(c, [Float](repeating: 0.5, count: 200), db: -35, minUs: 500_000), [c]); XCTAssertTrue(Silence.cut(c, [Float](repeating: 0, count: 200), db: -35, minUs: 500_000).isEmpty)
    }
    func testMisc() {
        XCTAssertEqual(Lanes.assign([(0, 10), (5, 15), (10, 20), (16, 30)]), [0, 1, 0, 1]); for c in Curve.all { let p = c.pieces(10 * second); XCTAssertEqual(p.last!.to, 10 * second); XCTAssertTrue(p.allSatisfy { $0.dur > 0 }) }
        let l = CollageLayout.all[4].layers((0..<4).map { _ in vid(5) }, aspect: 9.0 / 16, len: 5 * second); XCTAssertEqual(l[0].scale, 1, accuracy: 1e-9); XCTAssertEqual(l[0].ratioHW, 16.0 / 9, accuracy: 1e-6)
        let q = Quick.all[0].apply(Project(name: "", clips: [vid(5), vid(5)]), russian: true); XCTAssertEqual(q.layers.last!.text, "Кино"); XCTAssertEqual(q.clips[0].transition, "fadeblack")
        let mv = (0..<200).map { _ in (x: Double.random(in: -0.01...0.01), y: 0.002) }; let o = Steady.offsets(mv, radius: 20, limit: 0.05); func rough(_ v: [Double]) -> Double { zip(v.dropFirst(), v).reduce(0) { $0 + abs($1.0 - $1.1) } }; var a = 0.0; let p = mv.map { m -> Double in a += m.x; return a }; XCTAssertLessThan(rough(zip(p, o).map { $0 + $1.x }), rough(p) * 0.35)
    }

    func testLimiter() {
        var l = Limiter(), o: [Float] = []; let x = (0..<44100).map { i -> Float in let a: Float = i > 10000 && i < 20000 ? 1.8 : 0.4; return a * Float(sin(Double(i / 2) * 0.05)) }
        for i in stride(from: 0, to: x.count, by: 3000) { o += l.process(Array(x[i..<min(x.count, i + 3000)])) }; o += l.process([], last: true)
        XCTAssertEqual(o.count, x.count); XCTAssertLessThanOrEqual(o.map(abs).max()!, 0.971); XCTAssertEqual(o[2000], x[2000]); XCTAssertEqual(o[43000], x[43000], accuracy: 0.001)
    }
}
