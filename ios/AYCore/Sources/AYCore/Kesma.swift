import Foundation

/// Kesma uslubidagi shablonlar: Android `Kesma.kt` bilan bir xil hisob. Bu uslubdagi qiymatlar "k_" bilan boshlanadi.
public enum Kesma {
    public struct Opt: Identifiable, Sendable { public let id: String, title: Tx, n: Int }
    public struct Filter: Sendable { public let v: [String: Double], toneS: [Double], toneH: [Double] }
    public struct Win: Sendable { public let mode: Int, r: [Double], bg: [Double], tilt: Double }
    public struct Txt: Sendable { public let tx: Tx, style: String, anim: String, x: Double, y: Double, size: Double, color: Int32, t0: Double, t1: Double }
    public struct Look: Sendable { public let id: String, font: String, box: String, outline: Bool, glow: Bool, up: Bool, stack: Bool, shadow: Bool }
    public struct Track: Identifiable, Sendable { public let id: String, title: String, by: String, mood: String, src: String, beat: Double, off: Double, dur: Double; public var file: String { String(id.dropFirst(2)) } }
    public struct Tpl: Sendable {
        public let id: String, title: Tx, category: String, music: String, len: Double, cut: [Double], tr: [String], kb: [String], cfx: [String], ramp: [String], speed: [Double], filters: [String], ov: [String], hook: Bool
        public let fx: [String: Double], gr: [String: Double], win: Win?; public var tx: [Txt]; public let memes: [(id: String, at: Double)], look: Bool
    }

    public private(set) nonisolated(unsafe) static var tr: [Opt] = [], kb: [Opt] = [], cfx: [Opt] = [], ov: [Opt] = [], anim: [Opt] = [], ramp: [Opt] = [], styles: [Opt] = [], filterNames: [Opt] = []
    public private(set) nonisolated(unsafe) static var filters: [String: Filter] = [:], looks: [String: Look] = [:], music: [Track] = [], templates: [Tpl] = [], categories: [(id: String, title: Tx)] = []
    private nonisolated(unsafe) static var byId: [String: Tpl] = [:], own: [String: Recipe] = [:], ownBeat: [String: Double] = [:]
    public static let maxPick = 12

    static func tx(_ a: Any?) -> Tx { let j = a as? JSONDict ?? [:]; return Tx(j.str("uz"), j.str("ru")) }
    private static func map(_ a: Any?) -> [String: Double] { (a as? JSONDict ?? [:]).compactMapValues { ($0 as? NSNumber)?.doubleValue } }
    private static func nums(_ a: Any?, _ d: [Double] = []) -> [Double] { (a as? [NSNumber])?.map(\.doubleValue) ?? d }
    private static func k(_ s: String) -> String { s == "none" ? s : "k_" + s }

    /// Bir marta, ilova ochilganda chaqiriladi.
    public static func load(_ d: Data, recipes: [Recipe], beats: [String: Double]) throws {
        guard let j = try JSONSerialization.jsonObject(with: d) as? JSONDict else { throw CoreError.damaged }
        func opts(_ key: String, _ pre: String = "k_") -> [Opt] { j.list(key).map { Opt(id: pre + $0.str("id"), title: tx($0["title"]), n: $0.int("n")) } }
        tr = opts("tr"); kb = opts("kb"); cfx = opts("cfx"); ramp = opts("ramp", ""); anim = opts("anim"); filterNames = opts("filters"); ov = opts("ov", ""); styles = opts("styles", "")
        looks = Dictionary(uniqueKeysWithValues: j.list("styles").map { ($0.str("id"), Look(id: $0.str("id"), font: $0.str("font"), box: $0.str("box"), outline: $0["outline"] != nil, glow: $0["glow"] != nil, up: $0["up"] != nil, stack: $0["stack"] != nil, shadow: $0["shadow"] != nil)) })
        filters = Dictionary(uniqueKeysWithValues: j.list("filters").map { ("k_" + $0.str("id"), Filter(v: map($0), toneS: nums($0["toneS"], [0, 0, 0]), toneH: nums($0["toneH"], [1, 1, 1]))) })
        music = j.list("music").map { Track(id: "k_" + $0.str("id"), title: $0.str("title"), by: $0.str("by"), mood: $0.str("mood"), src: $0.str("src"), beat: $0.dbl("beat", 0.5), off: $0.dbl("off"), dur: $0.dbl("dur")) }
        categories = j.list("categories").map { ($0.str("id"), tx($0["title"])) }
        templates = j.list("templates").map { o in
            let w = o["win"] as? JSONDict, f = o.str("filter")
            return Tpl(id: "k_" + o.str("id"), title: tx(o["title"]), category: o.str("category"), music: "k_" + o.str("music"), len: o.dbl("len"), cut: nums(o["cut"]), tr: (o["tr"] as? [String] ?? []).map { $0 == "kes" ? "none" : "k_" + $0 }, kb: (o["kb"] as? [String] ?? []).map(k), cfx: (o["cfx"] as? [String] ?? []).map(k),
                       ramp: o["ramp"] as? [String] ?? [], speed: nums(o["speed"]), filters: [f == "asl" ? "none" : k(f)], ov: o["ov"] as? [String] ?? [], hook: o["hook"] != nil, fx: map(o["fx"]), gr: map(o["gr"]),
                       win: w.map { Win(mode: $0.int("mode"), r: nums($0["r"]), bg: nums($0["bg"]), tilt: $0.dbl("tilt")) },
                       tx: o.list("tx").map { Txt(tx: tx($0), style: $0.str("style"), anim: $0.str("anim"), x: $0.dbl("x"), y: $0.dbl("y"), size: $0.dbl("size"), color: Int32(bitPattern: 0xFF00_0000 | (UInt32($0.str("color").dropFirst(), radix: 16) ?? 0xFFFFFF)), t0: $0.dbl("t0"), t1: $0.dbl("t1")) }, memes: [], look: true)
        }
        byId = Dictionary(uniqueKeysWithValues: templates.map { ($0.id, $0) }); own = Dictionary(recipes.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a }); ownBeat = beats
    }

    /// Ro‘yxatda ko‘rsatish uchun.
    public static var recipes: [Recipe] { templates.map { Recipe(["id": $0.id, "category": $0.category, "title": ["uz": $0.title.uz, "ru": $0.title.ru], "durationSeconds": $0.len, "suggestedAssets": 5, "weights": $0.cut, "music": $0.music, "kesma": true]) } }
    public static func beat(_ music: String) -> (beat: Double, off: Double)? { Kesma.music.first { $0.id == music }.map { ($0.beat, $0.off) } ?? ownBeat[music].map { ($0, 0) } }
    public static func find(_ id: String) -> Tpl? { byId[id] ?? own[id].map(of) }

    /// O‘zimizning eski shablon ham shu ko‘rinishga o‘tadi: ulushlar urishlarga yaqinlashtiriladi.
    private static func of(_ r: Recipe) -> Tpl {
        let sum = Double(r.durUs) / 1e6, b = beat(r.music)?.beat ?? 0.5, n = max(1, r.assets), w = (0..<n).map { r.weights[$0 % r.weights.count] }, s = w.reduce(0, +)
        let cut = w.map { max(1, ($0 / s * sum / b * 2).rounded() / 2) }
        let ti: [Txt] = r.titles?.map { t in
            let st = t.style >= 0 ? Style.all[t.style] : nil
            return Txt(tx: t.tx, style: st?.bg != nil ? "label" : r.titleStyle == "italic_serif" ? "serif" : r.titleStyle == "uppercase" ? "cond" : "bold", anim: t.anim == "pop" ? "pop" : "fade", x: 0.5, y: t.y, size: 0.065 * t.scale, color: Int32(bitPattern: st?.color ?? 0xFFFF_FFFF), t0: t.at * sum / b, t1: (t.at * sum + t.len) / b)
        } ?? [Txt(tx: r.title, style: ["italic_serif": "serif", "uppercase": "cond", "box": "label"][r.titleStyle] ?? "bold", anim: "fade", x: 0.5, y: 0.5, size: 0.1, color: -1, t0: 0, t1: min(3, sum / 4) / b)]
        return Tpl(id: r.id, title: r.title, category: r.category, music: r.music, len: sum, cut: cut, tr: r.transitions.map(Montage.transition), kb: r.motions, cfx: r.effects, ramp: [], speed: [], filters: r.colors.map(Montage.color), ov: [], hook: false, fx: [:], gr: [:], win: nil, tx: ti, memes: r.memes, look: false)
    }

    // MARK: Montaj
    public struct Media: Sendable {
        public let clip: Clip, frames: [FrameScore], meta: FrameScore.Meta
        public init(_ c: Clip, _ f: [FrameScore], _ m: FrameScore.Meta = .init()) { clip = c; frames = f; meta = m }
        func focus(_ t: Us) -> Double { FrameScore.near(frames, t)?.fx ?? 0.5 }
    }
    /// Bitta video uzluksiz ketayotganda ham tabiiy turadigan o‘tishlar.
    static let inner: Set<String> = ["k_flash", "k_zoom", "k_glitch", "k_burn", "k_xira", "fadewhite", "zoomin", "hblur"]
    private struct Run { let m: Int, q0: Int, q1: Int, lo: Us, hi: Us }
    private struct Piece { let run: Int, q0: Int; var q1: Int, tin: Us = 0, tout: Us = 0, tr = "none", sp = 1.0, ramp = "none", a: Us = 0, need: Us = 0 }
    /// Saqlangan tanlov: shablonlar, variant raqami, yozuvlar va almashtirilgan matnlar.
    public struct Pick: Equatable, Sendable {
        public var ids: [String], seed = 0, captions = true, own: [Int: String] = [:]
        public init(_ ids: [String], seed: Int = 0, captions: Bool = true, own: [Int: String] = [:]) { self.ids = ids; self.seed = seed; self.captions = captions; self.own = own }
        public var json: String {
            let j: JSONDict = ["kesma": ids, "seed": seed, "cap": captions, "own": Dictionary(uniqueKeysWithValues: own.map { (String($0.key), $0.value) })]
            return (try? JSONSerialization.data(withJSONObject: j, options: .sortedKeys)).flatMap { String(data: $0, encoding: .utf8) } ?? ""
        }
        public static func of(_ s: String) -> Pick? {
            guard let d = s.data(using: .utf8), let j = (try? JSONSerialization.jsonObject(with: d)) as? JSONDict else { return nil }
            guard let ids = j["kesma"] as? [String] else { return Kesma.find(j.str("id")).map { Pick([$0.id]) } }
            var o: [Int: String] = [:]; for (k, v) in j["own"] as? [String: String] ?? [:] { if let i = Int(k) { o[i] = v } }
            return Pick(ids, seed: j.int("seed"), captions: j.bool("cap", true), own: o)
        }
    }
    /// Shablon yozuvining tartib raqami.
    public static func captionNo(_ l: Layer) -> Int? { l.auto && l.kind == .text && l.id.hasPrefix("yz") ? Int(l.id.dropFirst(2).prefix { $0 != "_" }) : nil }
    /// Yozuvni almashtiradi; bo‘sh matn uni olib tashlaydi. Tanlov keyingi shablonga ham o‘tadi.
    public static func caption(_ p: Project, _ id: String, _ s: String) -> Project {
        guard let i = p.layers.firstIndex(where: { $0.id == id }) else { return p }; var r = p; let n = captionNo(p.layers[i]), blank = s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        if blank { r.layers.remove(at: i) } else { r.layers[i].text = s }
        if let n, var k = Pick.of(p.recipe) { k.own[n] = s; r.recipe = k.json }
        return r
    }

    static let slow: Set<String> = Set(["fade", "qora", "burn", "wipe", "iris", "yurak", "soat", "yulduz", "mozaika", "romb", "xira", "tolqin"].map { "k_" + $0 })
    public static func rnd(_ n: Double) -> Double { let x = sin(n * 127.1 + 11.7) * 43758.5453; return x - x.rounded(.down) }
    private static func at<T>(_ l: [T], _ i: Int, _ d: T) -> T { l.isEmpty ? d : l[i % l.count] }

    /// Bir yoki bir nechta shablon bo‘yicha rolik. O‘tish kesimning ikki tomoniga teng tushadi, kesim aniq urishda turadi.
    /// Bitta videodan olingan lavhalar uzluksiz davom etadi: naqsh almashadi, vaqt esa sakramaydi.
    /// Musiqa va mem tovushlari ilova qatlamida qo‘shiladi.
    public static func build(_ media: [Media], _ k: Pick, name: String, ratio: Ratio = .r9_16, russian: Bool = false, keep: Project? = nil, ownBeat: Double? = nil) -> Project? {
        let ts = k.ids.compactMap(find), n = ts.count; guard n > 0, !media.isEmpty else { return nil }
        let beat = ownBeat ?? Kesma.beat(ts[0].music)?.beat ?? 0.5
        let target = n == 1 ? ts[0].len : min(60, max(16, Double(n) * 7)), have = media.contains { $0.clip.isPhoto } ? 1e9 : media.reduce(0.0) { $0 + Double($1.clip.srcDurUs) / 1e6 - 0.1 }
        // Material kam bo‘lsa, rolik qisqaradi: bir joy qayta ko‘rsatilmaydi
        let bars = max(n, have < target ? Int(have / beat / 4) : Int((target / beat / 4).rounded()))
        struct Slot { var d: Double; let g: Int, i: Int }
        var slot: [Slot] = [], segS: [Double] = [], segL: [Double] = [], pos = 0.0
        for g in 0..<n {
            let l = Double(bars * (g + 1) / n - bars * g / n) * 4, c = ts[g].cut; segS.append(pos); segL.append(l); var s = 0.0, i = 0
            while s < l - 0.01 { var d = min(c[(i + k.seed % 3) % c.count], l - s); if l - s - d < 0.5, l - s - d > 0 { d = l - s }; slot.append(Slot(d: d, g: g, i: i)); i += 1; s += d }
            pos += l
        }
        while slot.count < media.count, slot.count < 160 {
            var a = 0; for i in slot.indices where slot[i].d > slot[a].d { a = i }
            let h = slot[a].d / 2; if h < 0.5 { break }; slot[a].d = h; slot.insert(Slot(d: h, g: slot[a].g, i: slot[a].i), at: a + 1)
        }
        var cutAt: [Us] = [0], acc = 0.0; for s in slot { acc += s.d; cutAt.append(Us((acc * beat * 1e6).rounded())) }
        func trOf(_ i: Int) -> String { i == 0 ? "none" : at(ts[slot[i].g].tr, max(0, slot[i].i - 1) + k.seed, "none") }
        func fxOf(_ i: Int) -> String { at(ts[slot[i].g].cfx, slot[i].i, "none") }
        // Uzunroq videoga ko‘proq vaqt tegadi, lekin o‘z uzunligidan oshmaydi
        let mc = min(media.count, slot.count), lim = (0..<mc).map { media[$0].clip.isPhoto ? 1e12 : Double(media[$0].clip.srcDurUs) - 100_000 }, w = (0..<mc).map { media[$0].clip.isPhoto ? 1 : min(120, max(1, Double(media[$0].clip.srcDurUs) / 1e6)).squareRoot() }
        var share = [Double](repeating: 0, count: mc), open = Array(0..<mc), left = Double(cutAt.last!)
        while !open.isEmpty { let ws = open.reduce(0.0) { $0 + w[$1] }, over = open.filter { w[$0] / ws * left > lim[$0] }; if over.isEmpty { for i in open { share[i] = w[i] / ws * left }; break }; for i in over { share[i] = lim[i]; left -= lim[i] }; open.removeAll { over.contains($0) } }
        var first = [0], bound = share[0]
        for q in slot.indices.dropFirst() where first.count < mc && (Double(cutAt[q] + cutAt[q + 1]) / 2 > bound || slot.count - q <= mc - first.count) { bound += share[first.count]; first.append(q) }
        first.append(slot.count)
        var runs: [Run] = []
        for i in 0..<mc {
            let md = media[i], a = first[i], b = first[i + 1], dur = md.clip.srcDurUs, len = cutAt[b] - cutAt[a]; if md.clip.isPhoto { runs.append(Run(m: i, q0: a, q1: b, lo: 0, hi: dur)); continue }
            var us = FrameScore.usable(dur); if us.1 - us.0 <= Us(Double(len) * 1.15) + 600_000 { us = (0, max(0, dur - 40_000)) }
            let c = max(1, min(b - a, Int(min(len / (3 * second), dur / (4 * second))))), zn = FrameScore.scenes(md.frames, md.meta.cuts, us.0, us.1, c, len / Us(c)); var q = a, done = 0
            for (j, z) in zn.enumerated() {
                done += z.n; let last = j == zn.count - 1; var e = last ? b : q + 1; let to = Double(cutAt[a] + len * Us(done) / Us(c))
                while !last, e < b - (zn.count - 1 - j), Double(cutAt[e] + cutAt[e + 1]) / 2 < to { e += 1 }
                runs.append(Run(m: i, q0: q, q1: e, lo: z.a, hi: z.b)); q = e
            }
        }
        // Uzluksiz lavhada kesim faqat o‘tish yoki effekt almashsa qoladi
        var ps: [Piece] = []
        for (ri, r) in runs.enumerated() { var seam = cutAt[r.q0]
            for q in r.q0..<r.q1 {
                let t = trOf(q); if q == r.q0 { ps.append(Piece(run: ri, q0: q, q1: q + 1, tr: t)); continue }
                let on = inner.contains(t) && cutAt[q] - seam >= 1_600_000 && cutAt[r.q1] - cutAt[q] >= 800_000
                if on || slot[q].g != slot[q - 1].g || fxOf(q) != fxOf(ps.last!.q0) { ps.append(Piece(run: ri, q0: q, q1: q + 1, tr: on ? t : "none")); if on { seam = cutAt[q] } } else { ps[ps.count - 1].q1 = q + 1 }
            } }
        for i in ps.indices.dropFirst() { let t = ps[i].tr; if t == "none" { continue }; let a = cutAt[ps[i - 1].q1] - cutAt[ps[i - 1].q0], b = cutAt[ps[i].q1] - cutAt[ps[i].q0], full: Us = slow.contains(t) ? 550_000 : t.hasPrefix("k_") ? 360_000 : min(450_000, Montage.transLen(t)), v = min(full, Us(Double(min(a, b)) * 0.62)) / 2 * 2
            if v < 90_000 { ps[i].tr = "none" } else { ps[i].tin = v; ps[i - 1].tout = v } }
        func long(_ x: Piece) -> Us { cutAt[x.q1] - cutAt[x.q0] + x.tin / 2 + x.tout / 2 }
        var mid = [Double](repeating: 0.5, count: runs.count)
        for (ri, r) in runs.enumerated() {
            let l = ps.indices.filter { ps[$0].run == ri }, md = media[r.m]; if md.clip.isPhoto { for i in l { ps[i].need = long(ps[i]) }; continue }
            // Kadri kam videoda sekinlatish yoki tezlatish tasvirni uzib-uzib ko‘rsatadi
            if md.meta.fps >= 45 { for i in l { let sl = slot[ps[i].q0], t = ts[sl.g]; ps[i].sp = at(t.speed, sl.i, 1); ps[i].ramp = at(t.ramp, sl.i, "none") } }
            func lay() -> Us { var p: Us = 0, top: Us = 0
                for (j, i) in l.enumerated() { let n = long(ps[i]), d = Double(n), need = Us((d * ps[i].sp).rounded()), e0 = Us((Double(need) * KScene.ramp(ps[i].ramp, Double(ps[i].tin) / 2 / d)).rounded()); ps[i].need = need; ps[i].a = j == 0 ? 0 : max(0, p - e0)
                    p = ps[i].a + Us((Double(need) * KScene.ramp(ps[i].ramp, (d - Double(ps[i].tout) / 2) / d)).rounded()); top = max(top, ps[i].a + need) }
                return top }
            var lo = r.lo, hi = r.hi, all = lay(); if all > hi - lo { lo = 0; hi = max(0, md.clip.srcDurUs - 40_000) }
            if all > hi - lo { let f = max(0.02, Double(hi - lo - 2_000) / Double(all)); for i in l { ps[i].sp *= f }; all = lay() }
            let room = max(0, hi - lo - all), st = max(80_000, room / 12 + 1); var best = -99.0, from = lo, z: Us = 0
            while z <= room { let v = FrameScore.score(md.frames, md.meta.cuts, lo + z, all) + rnd(Double(z) / 1e6 * 7 + Double(k.seed * 13 + r.q0)) * (k.seed > 0 ? 0.32 : 0.03); if v > best { best = v; from = lo + z }; z += st }
            for i in l { ps[i].a += from }; mid[ri] = l.reduce(0.0) { $0 + md.focus(ps[$1].a + ps[$1].need / 2) } / Double(l.count)
        }
        let asp = ratio == .original ? min(2.6, max(0.4, media[0].clip.aspect)) : Double(ratio.size.w) / Double(ratio.size.h)
        let clips = ps.indices.map { j -> Clip in
            let x = ps[j], sl = slot[x.q0], t = ts[sl.g], i = sl.i, src = media[runs[x.run].m].clip, l = ps.indices.filter { ps[$0].run == x.run }, wide = max(1, src.aspect / asp), room = 0.5 - 0.5 / wide, kb = at(t.kb, i + k.seed, "none"), nx = j + 1 < ps.count ? ps[j + 1] : nil
            var c = src; c.id = newId(); c.inUs = x.a; c.outUs = x.a + x.need; c.speed = x.sp; c.volume = 0; c.muted = false; c.fill = true; c.zoom = 1; c.panX = -min(room, max(-room, mid[x.run] - 0.5)) * wide; c.panY = 0; c.keys = []
            c.filter = at(t.filters, i, "none"); c.filterAmount = 1; c.adjust = Adjust(); c.effect = at(t.cfx, i, "none"); c.ramp = x.ramp; c.locked = false; c.audioFx = "none"; c.denoise = false
            // Bir manba bir necha bo‘lakda kelsa, kattalashish chegarada sakramasin
            c.motion = l.count == 1 ? kb : src.isPhoto && kb != "none" ? (l.firstIndex(of: j)! % 2 == 0 ? "k_in" : "k_out") : "none"
            c.transition = (nx?.tin ?? 0) > 0 ? nx!.tr : "none"; c.transUs = nx?.tin ?? 0; c.tpl = t.look ? t.id : ""; return c
        }
        let tot = cutAt.last!; func bt(_ x: Double) -> Us { Us((x * beat * 1e6).rounded()) }; var ls: [Layer] = [], no = 0
        for g in 0..<n {
            let s = bt(segS[g]), e = min(tot, bt(segS[g] + segL[g])), t = ts[g]
            for o in t.ov { var l = Layer(.bezak, text: o, start: s, end: e); l.beat = beat; l.auto = true; ls.append(l) }
            if k.captions { for x in t.tx {
                let a = min(max(s, x.t0 < 0 ? e + bt(x.t0) : s + bt(x.t0)), max(s, e - 500_000)), b = min(e, max(min(e, s + 500_000), x.t1 <= 0 ? e : s + bt(x.t1))), i = no; no += 1; let mine = k.own[i]
                if b > a, mine.map({ !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }) ?? true { var l = text(x, a, b, beat, russian); l.id = "yz\(i)_\(newId())"; if let mine { l.text = mine }; ls.append(l) }
            } }
            for m in t.memes { var l = Meme.find(m.id).layer(at: s + Us(Double(e - s) * m.at), russian: russian); l.endUs = min(tot, l.endUs); l.auto = true; ls.append(l) }
        }
        var p = keep ?? Project(name: name); p.ratio = ratio; p.clips = clips; p.layers = ls + (keep?.layers.filter { !$0.auto } ?? []); p.audios = keep?.audios.filter { !$0.auto } ?? []; p.duck = false; p.recipe = k.json; return p
    }
    public static func text(_ x: Txt, _ a: Us, _ b: Us, _ beat: Double, _ russian: Bool) -> Layer {
        var l = Layer(.text, text: x.tx.text(russian), start: a, end: b); l.cx = x.x; l.cy = x.y; l.scale = x.size / 0.065; l.color = x.color; l.kst = x.style; l.textAnim = k(x.anim); l.beat = beat; l.outline = false; l.auto = true; return l
    }
    /// Loyihadagi manba fayllar, tanlangan tartibida.
    public static func sources(_ p: Project) -> [Clip] { var seen = Set<String>(); return p.clips.filter { seen.insert($0.path).inserted }.map { var c = $0; c.inUs = 0; c.outUs = c.srcDurUs; c.speed = 1; return c } }
}

/// Bitta kadrning shader uchun sonlari. Android `Scene.kt` bilan bir xil.
public struct KScene: Sendable {
    public struct Item: Sendable { public let seg: Seg, srcUs: Us; public var x = [1.0, 0, 0, 0], f = [0.5, 0.5, 1, 0], s = [1000.0, 1000], m = [1.0, 0, 0, 1], o = [0.0, 0] }
    public var a: Item, b: Item?, tr = 0, lay = 0, win = 0, pr = 0.0, time = 0.0, tilt = 0.0
    public var r = [0.5, 0.5, 1, 1], bg = [0.0, 0, 0], bgc = [0.0, 0, 0], toneS = [0.0, 0, 0], toneH = [1.0, 1, 1], cm = FilterPreset.ident, fx: [String: Double] = [:]
    public func v(_ k: String) -> Double { fx[k] ?? 0 }

    private static let own = ["fade": 1, "dissolve": 1, "fadewhite": 2, "fadeblack": 3, "vertopen": 30, "circleopen": 9, "wipeup": 31, "blinds": 32, "slideleft": 16, "slideright": 33, "slideup": 34, "slidedown": 35, "wipeleft": 36, "wiperight": 37, "smoothleft": 38, "smoothright": 39, "circleclose": 40, "radial": 19, "zoomin": 6, "pixelize": 13, "hblur": 26, "diagtl": 10, "squeezev": 41, "rectcrop": 42]
    private static let lays = ["split3": 1, "mirror": 2, "grid": 3, "kaleido": 4, "split3v": 5, "suv": 6, "tasma": 7, "ikki": 8, "nine": 9]
    public static func trans(_ id: String) -> Int { own[id] ?? Kesma.tr.first { $0.id == id }?.n ?? 1 }
    /// Tezlik egri chizig‘i: o‘rtacha tezlik 1.
    public static func ramp(_ r: String, _ x: Double) -> Double { let v = min(1, max(0, x)); switch r { case "in": return 0.45 * v + 0.55 * (1 - pow(1 - v, 3)); case "out": return 0.45 * v + 0.55 * v * v * v; case "hero": return 0.35 * v + 0.325 * (pow(2 * v - 1, 3) + 1); default: return v } }

    private static func item(_ p: Project, _ s: Seg, _ t: Us, _ W: Double, _ H: Double) -> Item {
        let c = s.clip, lt = min(c.durUs, max(0, t - s.startUs)), sec = Double(lt) / 1e6, u = Double(lt) / Double(c.durUs), k = Keys.at(c.keys, lt, c.base), d = 0.13 * min(1.4, max(0.7, Double(c.durUs) / 2e6))
        var gz = 1.0, gr = 0.0, gx = 0.0, gy = 0.0, kx = 0.0, ky = 0.0
        switch c.motion {
        case "k_in": gz = 1 + d * u
        case "k_out": gz = 1 + d * (1 - u)
        case "k_left": gz = 1.12; kx = (0.5 - u) * 0.14
        case "k_right": gz = 1.12; kx = (u - 0.5) * 0.14
        case "k_up": gz = 1.12; ky = (0.5 - u) * 0.16
        case "k_down": gz = 1.12; ky = (u - 0.5) * 0.16
        default: let m = Looks.motion(c.motion, p: u, t: sec); gz = m.z; gx = -(m.x - 0.5) * (m.z - 1)
        }
        if c.effect == "k_swing" { gr += sin(sec * 5) * 0.06 * exp(-sec * 0.8); gz *= 1.1 } else if c.effect == "shake" { gz /= 0.92; gx -= sin(sec * 23) * 0.03; gy -= cos(sec * 29) * 0.03 }
        let at: Us = c.isPhoto ? 0 : min(max(0, c.srcDurUs - 30_000), max(0, c.inUs + Us(Double(c.outUs - c.inUs) * ramp(c.ramp, u)))); var l = Item(seg: s, srcUs: at); l.s = [c.aspect * 1000, 1000]
        let rot = ((c.rotate % 360) + 360) % 360
        func src(_ x: Double, _ y: Double) -> (Double, Double) { var qx = c.cropL + x * c.cropW, qy = c.cropT + y * c.cropH; if c.flipH { qx = 1 - qx }; if c.flipV { qy = 1 - qy }; switch rot { case 90: return (qy, 1 - qx); case 180: return (1 - qx, 1 - qy); case 270: return (1 - qy, qx); default: return (qx, qy) } }
        let o = src(0, 0), ex = src(1, 0), ey = src(0, 1); l.o = [o.0, o.1]; l.m = [ex.0 - o.0, ey.0 - o.0, ex.1 - o.1, ey.1 - o.1]
        let z = max(0.05, k.s * gz); l.x = [z, gr, 0, 0]
        if c.fill {
            let pan = c.motion == "pan" ? gx : 0; if c.motion == "pan" { gx = 0 }; let cover = max(W / l.s[0], H / l.s[1]), zz = max(z, 1), cw = l.s[0] * cover * zz, ch = l.s[1] * cover * zz
            l.f = [0.5 - k.x * W / cw * gz - pan * W / cw + kx, 0.5 - k.y * H / ch * gz + ky, 1, 0]; l.x[2] = gx; l.x[3] = gy
        } else { l.x[2] = k.x + gx; l.x[3] = k.y + gy; l.f[3] = p.bgBlur ? 1 : 2 }
        return l
    }

    public static func at(_ p: Project, _ segs: [Seg], _ total: Us, _ t0: Us, _ W: Int, _ H: Int, fade: Bool = true) -> KScene? {
        guard let end = segs.last else { return nil }; let t = min(max(0, t0), max(0, total - 1)); var act = Array(segs.filter { t >= $0.startUs && t < $0.endUs }.suffix(2)); if act.isEmpty { act = [end] }
        var f = KScene(a: item(p, act[0], t, Double(W), Double(H)), b: nil); f.time = Double(t) / 1e6
        if act.count > 1 { f.b = item(p, act[1], t, Double(W), Double(H)); f.tr = trans(act[0].clip.transition); f.pr = min(1, max(0, Double(t - act[1].startUs) / Double(max(1, act[0].overlapUs)))) }
        let cur = act.count > 1 && f.pr >= 0.5 ? act[1] : act[0]; f.look(cur.clip, Double(t - cur.startUs) / 1e6, Double(cur.clip.durUs) / 1e6)
        let c = UInt32(bitPattern: p.bgColor); f.bgc = [Double(c >> 16 & 255) / 255, Double(c >> 8 & 255) / 255, Double(c & 255) / 255]
        let left = Double(total - t) / 1e6; if fade, left < 0.5, !end.clip.tpl.isEmpty { f.fx["black"] = max(f.v("black"), 1 - left / 0.5) }
        return f
    }

    mutating func look(_ c: Clip, _ sec: Double, _ dur: Double) {
        let t = c.tpl.isEmpty ? nil : Kesma.find(c.tpl), q = max(0, sec); if let t { fx.merge(t.fx) { $1 } }; if let w = t?.win { win = w.mode; r = w.r; bg = w.bg; tilt = w.tilt }
        switch c.effect {
        case "k_rgb": fx["rgb"] = 0.012
        case "k_glitch": fx["glitch"] = 0.5; fx["rgb"] = 0.007
        case "k_blurin": fx["rad"] = 0.35 * exp(-q * 6)
        case "k_wave": fx["wave"] = 1
        case "k_pix": fx["pix"] = (26 + 84 * min(1, q / max(0.1, dur))).rounded()
        case "k_invert", "negate": fx["invert"] = 1
        case "k_neon": fx["edge"] = 1
        case "k_komiks": fx["poster"] = 1
        case "k_leak": fx["leak"] = 1
        case "k_vhs", "vhs": fx["scan"] = 1; fx["rgb"] = 0.005
        case "k_glow", "glow": fx["glow"] = 0.8
        case "k_fish": fx["fish"] = 1
        case "k_sketch": fx["sketch"] = 1
        case "k_thermal": fx["thermal"] = 1
        case "k_tilt": fx["tilt"] = 1
        case "blur": fx["blur"] = 1
        case "bars": fx["bars"] = 1
        case "mirror": lay = 10
        case "strobe": if q.truncatingRemainder(dividingBy: 0.25) < 0.05 { fx["flash"] = 0.35 }
        default: if c.effect.hasPrefix("k_") { lay = Self.lays[String(c.effect.dropFirst(2))] ?? 0 }
        }
        let m = Looks.combine(c); cm = m.mix; fx["cb"] = m.b; fx["cc"] = m.c; fx["cs"] = m.s * (c.effect == "vhs" ? 1.3 : 1); fx["sharp"] = c.adjust.sharpen
        let k = Kesma.filters[c.filter], a = min(1, max(0, c.filterAmount)); func g(_ n: String, _ d: Double) -> Double { d + ((k?.v[n] ?? d) - d) * a }
        for n in ["expo", "contr", "sat"] { fx[n] = g(n, 1) }; for n in ["temp", "tint", "fade", "vig", "grain", "toneAmt"] { fx[n] = g(n, 0) }; if let k { toneS = k.toneS; toneH = k.toneH }
        fx["vig"] = min(1.2, max(0, v("vig") + c.adjust.vignette + (t?.gr["vig"] ?? 0))); fx["grain"] = min(1.5, max(0, v("grain") + (t?.gr["grain"] ?? 0) + (c.effect == "grain" ? 0.7 : c.effect == "vhs" ? 0.3 : 0)))
    }
}
