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
        public let clip: Clip, frames: [FrameScore]
        public init(_ c: Clip, _ f: [FrameScore]) { clip = c; frames = f }
        func focus(_ t: Us) -> Double { frames.min { abs($0.t - t) < abs($1.t - t) }?.fx ?? 0.5 }
        func score(_ a: Us, _ l: Us) -> Double {
            guard !frames.isEmpty else { return 0.5 }; var s = 0.0, n = 0, cut = 0
            for (i, f) in frames.enumerated() where f.t >= a - 250_000 && f.t <= a + l + 100_000 { s += f.score; n += 1; if i > 0, f.t > a + 150_000, f.t < a + l, FrameScore.distance(frames[i - 1].sig, f.sig) > 28 { cut += 1 } }
            return n == 0 ? frames.min { abs($0.t - a) < abs($1.t - a) }!.score : s / Double(n) - Double(cut) * 0.4
        }
    }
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
    /// Musiqa va mem tovushlari ilova qatlamida qo‘shiladi.
    public static func build(_ media: [Media], _ k: Pick, name: String, ratio: Ratio = .r9_16, russian: Bool = false, keep: Project? = nil, ownBeat: Double? = nil) -> Project? {
        let ts = k.ids.compactMap(find), n = ts.count; guard n > 0, !media.isEmpty else { return nil }
        let beat = ownBeat ?? Kesma.beat(ts[0].music)?.beat ?? 0.5
        let target = n == 1 ? ts[0].len : min(60, max(16, Double(n) * 7)), bars = max(n, Int((target / beat / 4).rounded()))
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
        let mc = min(media.count, slot.count), w = (0..<mc).map { media[$0].clip.isPhoto ? 1 : min(120, max(1, Double(media[$0].clip.srcDurUs) / 1e6)).squareRoot() }, ws = w.reduce(0, +)
        var cnt = w.map { max(1, Int($0 / ws * Double(slot.count))) }, left = slot.count - cnt.reduce(0, +), j = 0
        while left != 0 { if left > 0 { cnt[j] += 1; left -= 1 } else if cnt[j] > 1 { cnt[j] -= 1; left += 1 }; j = (j + 1) % mc }
        var cutAt: [Us] = [0], acc = 0.0; for s in slot { acc += s.d; cutAt.append(Us((acc * beat * 1e6).rounded())) }
        func trOf(_ i: Int) -> String { i == 0 ? "none" : at(ts[slot[i].g].tr, max(0, slot[i].i - 1) + k.seed, "none") }
        let td: [Us] = (0...slot.count).map { i in
            guard i > 0, i < slot.count else { return 0 }; let t = trOf(i); if t == "none" { return 0 }
            let full: Us = slow.contains(t) ? 550_000 : t.hasPrefix("k_") ? 360_000 : min(450_000, Montage.transLen(t)), v = min(full, Us(Double(min(cutAt[i] - cutAt[i - 1], cutAt[i + 1] - cutAt[i])) * 0.62)) / 2 * 2
            return v < 90_000 ? 0 : v
        }
        let asp = ratio == .original ? min(2.6, max(0.4, media[0].clip.aspect)) : Double(ratio.size.w) / Double(ratio.size.h)
        var clips: [Clip] = [], q = 0
        for mi in 0..<mc {
            let md = media[mi], src = md.clip; var last: Us = -99_000_000
            for jj in 0..<cnt[mi] {
                let sl = slot[q], t = ts[sl.g], i = sl.i, len = cutAt[q + 1] - cutAt[q] + td[q] / 2 + td[q + 1] / 2; var sp = at(t.speed, i, 1), a: Us = 0
                if !src.isPhoto {
                    let dur = src.srcDurUs; if Double(len) * sp > Double(dur - 60_000) { sp = min(sp, max(0.02, Double(dur - 60_000) / Double(len))) }
                    let need = Us((Double(len) * sp).rounded()), room = max(0, dur - 40_000 - need), c = Us(cnt[mi]), b0 = room * Us(jj) / c, b1 = c == 1 ? room : room * Us(jj + 1) / c, step = max(80_000, (b1 - b0) / 9)
                    var best = -9.0, z = b0
                    while z <= b1 { let v = md.score(z, need) + rnd(Double(z) / 1e6 * 7 + Double(k.seed * 13 + q)) * (k.seed > 0 ? 0.32 : 0.03); if v > best { best = v; a = z }; z += step }
                }
                let zoom = q % 2 == 1 && Double(abs(a - last)) < max(1_200_000, Double(len) * sp * 0.8) ? 1.32 : 1; last = a
                let fx = src.isPhoto ? 0.5 : md.focus(a + Us(Double(len) * sp / 2)), wide = max(1, src.aspect / asp) * zoom, room = 0.5 - 0.5 / wide
                var c = src; c.id = newId(); c.inUs = a; c.outUs = a + Us((Double(len) * sp).rounded()); c.speed = sp; c.volume = 0; c.muted = false; c.fill = true; c.zoom = zoom; c.panX = -min(room, max(-room, fx - 0.5)) * wide; c.panY = 0; c.keys = []
                c.filter = at(t.filters, i, "none"); c.filterAmount = 1; c.adjust = Adjust(); c.effect = at(t.cfx, i, "none"); c.motion = at(t.kb, i + k.seed, "none"); c.ramp = at(t.ramp, i, "none"); c.locked = false; c.audioFx = "none"; c.denoise = false
                c.transition = q < slot.count - 1 && td[q + 1] > 0 ? trOf(q + 1) : "none"; c.transUs = td[q + 1]; c.tpl = t.look ? t.id : ""; clips.append(c); q += 1
            }
        }
        if ts[0].hook, media.count == 1, !media[0].clip.isPhoto, clips.count > 4 {
            let bi = (1..<clips.count).max { media[0].score(clips[$0].inUs, clips[$0].outUs - clips[$0].inUs) < media[0].score(clips[$1].inUs, clips[$1].outUs - clips[$1].inUs) }!, a = clips[0], b = clips[bi]
            func swap(_ c: Clip, _ o: Clip) -> Clip { var r = c; let l = c.outUs - c.inUs; r.inUs = max(0, min(o.inUs, c.srcDurUs - 20_000 - l)); r.outUs = r.inUs + l; r.panX = o.panX / o.zoom * c.zoom; return r }
            clips[0] = swap(a, b); clips[bi] = swap(b, a)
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
