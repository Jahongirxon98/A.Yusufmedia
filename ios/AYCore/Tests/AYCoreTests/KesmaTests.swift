import XCTest
@testable import AYCore

final class KesmaTests: XCTestCase {
    override class func setUp() {
        let s = CoreTests.shared, a = try! Catalog(Data(contentsOf: s.appendingPathComponent("AYusuf_48_shablon.json"))), b = try! Catalog(Data(contentsOf: s.appendingPathComponent("AYusuf_qoshimcha.json")))
        let m = try! JSONSerialization.jsonObject(with: Data(contentsOf: s.appendingPathComponent("music/katalog.json"))) as! JSONDict
        try! Kesma.load(Data(contentsOf: s.appendingPathComponent("kesma/kesma.json")), recipes: b.templates + a.templates, beats: Dictionary(uniqueKeysWithValues: m.list("tracks").map { ($0.str("id"), 60 / $0.dbl("bpm", 120)) }))
    }
    static func media(_ n: Int) -> [Kesma.Media] { (0..<n).map { i in var c = Clip(path: "v\(i).mp4", srcDurUs: Us(4 + i * 3) * second); c.width = 1920; c.height = 1080; return Kesma.Media(c, []) } }

    func testAll() throws {
        XCTAssertEqual(Kesma.templates.count, 121); XCTAssertEqual(Kesma.music.count, 87)
        for t in Kesma.templates { for n in [1, 3] { for seed in 0...1 {
            let p = Kesma.build(Self.media(n), Kesma.Pick([t.id], seed: seed), name: "t")!, b = Kesma.beat(t.music)!.beat * 1e6; XCTAssertTrue(p.gl)
            for s in p.segs { XCTAssertTrue(s.clip.inUs >= 0 && s.clip.outUs <= s.clip.srcDurUs + 2); if s.index > 0 { let x = Double(s.startUs + p.segs[s.index - 1].overlapUs / 2) / b * 4; XCTAssertEqual(x, x.rounded(), accuracy: 0.05, t.id) }
                XCTAssertTrue(s.clip.filter == "none" || Kesma.filters[s.clip.filter] != nil); XCTAssertTrue(s.clip.transition == "none" || Kesma.tr.contains { $0.id == s.clip.transition }) }
            let z = try Project.of(p.data()); XCTAssertTrue(z.layers.map(\.kst) == p.layers.map(\.kst) && z.layers.map(\.auto) == p.layers.map(\.auto) && z.clips.map(\.tpl) == p.clips.map(\.tpl) && z.clips.map(\.ramp) == p.clips.map(\.ramp) && z.totalUs == p.totalUs)
            let g = p.segs; for t in stride(from: 0, to: p.totalUs, by: 100_000) { let f = KScene.at(p, g, p.totalUs, t, 270, 480)!; XCTAssertTrue((0...1).contains(f.pr)) }
        } } }
    }
    /// Android bilan bir xil natija: fixtures/kesma_*.json Android sinovida yozilgan.
    func testParity() throws {
        let dir = CoreTests.shared.deletingLastPathComponent().appendingPathComponent("fixtures"), fs = try FileManager.default.contentsOfDirectory(atPath: dir.path).filter { $0.hasPrefix("kesma_") }; XCTAssertFalse(fs.isEmpty)
        for f in fs {
            let a = try Project.of(Data(contentsOf: dir.appendingPathComponent(f))), k = Kesma.Pick.of(a.recipe)!, p = Kesma.build(Self.media(3), k, name: "t")!
            XCTAssertEqual(a.clips.count, p.clips.count, f); XCTAssertEqual(a.layers.count, p.layers.count, f)
            for (x, y) in zip(a.clips, p.clips) { XCTAssertEqual(x.path.replacingOccurrences(of: "/", with: ""), y.path); XCTAssertEqual(Double(x.inUs), Double(y.inUs), accuracy: 40, f); XCTAssertEqual(Double(x.outUs), Double(y.outUs), accuracy: 40, f); XCTAssertEqual([x.filter, x.effect, x.motion, x.transition, x.ramp, x.tpl], [y.filter, y.effect, y.motion, y.transition, y.ramp, y.tpl], f); XCTAssertEqual(x.zoom, y.zoom, accuracy: 1e-5) }
            for (x, y) in zip(a.layers, p.layers) { XCTAssertEqual([x.text, x.kst, x.textAnim, x.kind.rawValue], [y.text, y.kst, y.textAnim, y.kind.rawValue]); XCTAssertEqual(Double(x.startUs), Double(y.startUs), accuracy: 3) }
        }
    }
    func testCaptions() {
        var p = Kesma.build(Self.media(1), Kesma.Pick(["k_zarba"]), name: "t")!; let l = p.layers.first { Kesma.captionNo($0) == 0 }!; p = Kesma.caption(p, l.id, "MENING"); XCTAssertEqual(Kesma.Pick.of(p.recipe)!.own, [0: "MENING"])
        let q = Kesma.build(Self.media(1), Kesma.Pick(["k_neon"], own: Kesma.Pick.of(p.recipe)!.own), name: "t", keep: p)!; XCTAssertEqual(q.layers.first { $0.kind == .text }!.text, "MENING"); XCTAssertEqual(q.layers.filter { $0.kind == .text }.count, 1)
        let z = Kesma.caption(q, q.layers.first { $0.kind == .text }!.id, " "); XCTAssertFalse(z.layers.contains { $0.kind == .text }); XCTAssertFalse(Kesma.build(Self.media(1), Kesma.Pick.of(z.recipe)!, name: "t")!.layers.contains { $0.kind == .text })
        XCTAssertFalse(Kesma.build(Self.media(1), Kesma.Pick(["k_neon"], captions: false), name: "t")!.layers.contains { $0.kind == .text })
    }
}
