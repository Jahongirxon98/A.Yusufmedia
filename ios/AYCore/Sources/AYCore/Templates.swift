import Foundation

public struct Recipe: Identifiable, Sendable {
    public struct Title: Sendable { public let tx: Tx, at: Double, len: Double, y: Double, scale: Double, style: Int, anim: String }
    public let id: String, category: String, title: Tx, durUs: Us, assets: Int, weights: [Double]
    public let transitions: [String], transMs: Int, colors: [String], motions: [String], effects: [String], titleStyle: String
    public let music: String, beat: Bool, cutSfx: String, pro: Bool, kesma: Bool, cover: Int?, memes: [(id: String, at: Double)], titles: [Title]?
    public let raw: String

    public init(_ j: JSONDict) {
        func strs(_ k: String, _ one: String, _ d: String) -> [String] { if let a = j[k] as? [String], !a.isEmpty { return a }; return [j.str(one, d)] }
        func tx(_ j: JSONDict) -> Tx { Tx(j.str("uz"), j.str("ru")) }
        id = j.str("id"); category = j.str("category"); title = tx(j["title"] as? JSONDict ?? [:]); durUs = Us((j.dbl("durationSeconds", 15) * 1e6).rounded()); assets = j.int("suggestedAssets", 5)
        weights = (j["weights"] as? [NSNumber])?.map(\.doubleValue) ?? [1]; transitions = strs("transitions", "transition", "cut"); transMs = j.int("transitionMs"); colors = strs("colors", "color", "original"); motions = strs("motions", "motion", "none").map { $0 == "pulse" || $0 == "punch" ? "zoom_in" : $0 }; effects = j["effects"] as? [String] ?? []
        titleStyle = j.str("titleStyle", "bold"); music = j.str("music"); beat = j.bool("beat"); cutSfx = j.str("cutSfx"); pro = j.bool("pro"); kesma = j.bool("kesma"); cover = (j["cover"] as? NSNumber)?.intValue
        memes = j.list("memes").map { ($0.str("id"), $0.dbl("at")) }
        titles = j["titles"] == nil ? nil : j.list("titles").map { Title(tx: tx($0), at: $0.dbl("at"), len: $0.dbl("len", 2.5), y: $0.dbl("y", 0.5), scale: $0.dbl("scale", 1.4), style: $0.int("style", -1), anim: $0.str("anim", "pop")) }
        raw = (try? JSONSerialization.data(withJSONObject: j)).flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }
}

public struct Catalog: Sendable {
    public let categories: [(id: String, title: Tx)], templates: [Recipe]
    public init(_ d: Data) throws {
        guard let j = try JSONSerialization.jsonObject(with: d) as? JSONDict else { throw CoreError.damaged }
        categories = j.list("categories").map { c in let t = c["title"] as? JSONDict ?? [:]; return (c.str("id"), Tx(t.str("uz"), t.str("ru"))) }; templates = j.list("templates").map(Recipe.init)
    }
}

public enum Montage {
    public static let fps = 30
    public static func transition(_ id: String) -> String { ["cut": "none", "dissolve": "fade", "wipe": "vertopen", "from_black": "fadeblack", "flash": "fadewhite"][id] ?? id }
    public static func transLen(_ id: String, _ ms: Int = 0) -> Us { ms > 0 ? Us(ms) * 1000 : id == "none" ? 0 : id == "fadewhite" ? 300_000 : id == "vertopen" ? 400_000 : 500_000 }
    public static func color(_ id: String) -> String { ["original": "none", "cinema": "cine"][id] ?? id }

    /// Ulushlarni n tagacha aylantirib, yig‘ilib boruvchi chegaralarni kadrga yaxlitlaydi. Oxirgisi maqsad vaqtiga aniq teng.
    public static func bounds(_ w: [Double], _ n: Int, _ total: Us) -> [Int] {
        let x = (0..<n).map { w[$0 % w.count] }, s = x.reduce(0, +), f = frame(total, fps); var a = 0.0, r = [0]
        for v in x { a += v; r.append(Int((Double(f) * a / s).rounded())) }; r[n] = f; return r
    }

    /// Qisqa manbali lavhaning yetmagan vaqti boshqalarga ulushiga qarab beriladi.
    public static func redistribute(_ b: [Int], _ caps: [Int]) throws -> [Int] {
        let n = caps.count, tot = b.last!, sum = caps.reduce(0, +); if sum < tot { throw CoreError.shortage(needUs: frameUs(tot), possibleUs: frameUs(sum)) }
        let want = (0..<n).map { Double(b[$0 + 1] - b[$0]) }; var r = [Double](repeating: 0, count: n), open = Set(0..<n), left = Double(tot)
        while !open.isEmpty {
            let s = max(1e-9, open.reduce(0) { $0 + want[$1] }), over = open.filter { want[$0] / s * left > Double(caps[$0]) + 1e-6 }
            if over.isEmpty { for i in open { r[i] = want[i] / s * left }; break }
            for i in over { r[i] = Double(caps[i]) }; left -= over.reduce(0) { $0 + r[$1] }; open.subtract(over)
        }
        var o = [0], a = 0.0; for v in r { a += v; o.append(Int(a.rounded())) }; o[n] = tot
        for i in 0..<n where o[i + 1] - o[i] > caps[i] { o[i + 1] = o[i] + caps[i] }
        var d = tot - o[n]
        for i in 0..<n where d > 0 { let g = min(caps[i] - (o[i + 1] - o[i]), d); if g > 0 { for j in (i + 1)...n { o[j] += g }; d -= g } }
        return o
    }

    public static func cap(_ c: Clip) -> Int { c.isPhoto ? frame(photoMaxUs, fps) - 60 : max(0, Int(Double(c.srcDurUs - 20_000) / c.speed * Double(fps) / 1e6)) }

    /// O‘tish keyingi klip ustiga tushadi, umumiy vaqtni uzaytirmaydi.
    public static func place(_ src: [Clip], _ b: [Int], trans: (Int) -> (String, Us), start: (Int, Us) -> Us) -> [Clip] {
        src.enumerated().map { i, c in
            let slot = b[i + 1] - b[i]; var (t, len) = trans(i); let last = i == src.count - 1; if last { t = "none" }
            var ov = t == "none" ? 0 : min(frame(len, fps), min(slot, last ? slot : b[i + 2] - b[i + 1]) / 2); ov = min(ov, cap(c) - slot); if ov < 3 { ov = 0; t = "none" }
            let need = Us((Double(frameUs(b[i + 1] + ov) - frameUs(b[i])) * c.speed).rounded()); var k = c
            k.inUs = c.isPhoto ? 0 : min(max(0, start(i, need)), max(0, c.srcDurUs - need)); k.outUs = min(c.srcDurUs, k.inUs + need); k.transition = t; k.transUs = frameUs(b[i + 1] + ov) - frameUs(b[i + 1]); return k
        }
    }

    public static func snap(_ b: [Us], _ beats: [Us], tol: Us = 350_000, minLen: Us = 400_000, ok: (Int, Us, [Us]) -> Bool = { _, _, _ in true }) -> [Us] {
        guard !beats.isEmpty, b.count > 2 else { return b }; var r = b
        for i in 1..<(b.count - 1) {
            guard let q = beats.filter({ abs($0 - b[i]) <= tol && $0 - r[i - 1] >= minLen && b[i + 1] - $0 >= minLen }).min(by: { abs($0 - b[i]) < abs($1 - b[i]) }), ok(i, q, r) else { continue }; r[i] = q
        }
        return r
    }
    static func snapFrames(_ b: [Int], _ beats: [Us], _ caps: [Int]) -> [Int] {
        snap(b.map { frameUs($0) }, beats) { i, q, r in frame(q, fps) - frame(r[i - 1], fps) <= caps[i - 1] && b[i + 1] - frame(q, fps) <= caps[i] }.map { frame($0, fps) }
    }

    /// Shablondan kliplar va sarlavhalar. Musiqa, mem va tovushlar ilova qatlamida qo‘shiladi.
    public static func build(_ src: [Clip], _ r: Recipe, name: String, total: Us? = nil, beats: [Us] = [], russian: Bool = false, hasMusic: Bool = false, start: ((Int, Us) -> Us)? = nil) throws -> Project {
        let caps = src.map(cap), tot = total ?? r.durUs; let b = snapFrames(try redistribute(bounds(r.weights, src.count, tot), caps), beats, caps)
        let st = start ?? { i, need in src[i].inUs > 0 ? src[i].inUs : max(0, (src[i].srcDurUs - need) / 2) }
        var p = Project(name: name); p.duck = false; p.recipe = r.raw
        p.clips = place(src, b, trans: { i in let t = transition(r.transitions[i % r.transitions.count]); return (t, transLen(t, r.transMs)) }, start: st).enumerated().map { i, c in
            var k = c; k.filter = color(r.colors[i % r.colors.count]); k.motion = r.motions[i % r.motions.count]; k.effect = r.effects.isEmpty ? "none" : r.effects[i % r.effects.count]; k.fill = true; k.volume = hasMusic ? 0.35 : 1; return k }
        let end = frameUs(b.last!)
        if let ts = r.titles { for t in ts { let a = Us(t.at * Double(end)); var l = Layer(.text, text: t.tx.text(russian), start: a, end: min(end, a + Us(t.len * 1e6))); l.cy = t.y; l.scale = t.scale; l.animIn = t.anim; l.animOut = "fade"; p.layers.append(t.style >= 0 ? Style.all[t.style].apply(l) : Style.title(l, r.titleStyle)) } }
        else { var l = Layer(.text, text: r.title.text(russian), end: min(end, max(1_500_000, min(3 * second, end / 4)))); l.scale = 1.5; l.animIn = "fade"; l.animOut = "fade"; p.layers.append(Style.title(l, r.titleStyle)) }
        return p
    }
}

// MARK: - Avtomontaj
public struct Mood: Identifiable, Sendable {
    public let id: String, name: Tx, icon: String, w: [Double], tr: [String], color: String, motion: [String], music: [String], fx: [String]
    public static let all = [
        Mood(id: "kino", name: Tx("Kino", "Кино"), icon: "🎬", w: [2, 3, 4, 3, 3], tr: ["dissolve", "from_black"], color: "cinema", motion: ["zoom_in", "pan", "zoom_out"], music: ["epik", "ufq", "silk", "visol"], fx: []),
        Mood(id: "quvnoq", name: Tx("Quvnoq", "Весёлый"), icon: "🎉", w: [2, 1, 2, 1, 3], tr: ["slideleft", "circleopen", "zoomin"], color: "vivid", motion: ["zoom_in", "zoom_out"], music: ["bahor", "oila", "bolalik", "kafe"], fx: []),
        Mood(id: "nafis", name: Tx("Nafis", "Нежный"), icon: "🌹", w: [3, 2, 3], tr: ["dissolve", "flash"], color: "warm", motion: ["zoom_in", "zoom_out"], music: ["visol", "oqlibos", "onajon"], fx: []),
        Mood(id: "energiya", name: Tx("Energiya", "Энергия"), icon: "⚡️", w: [2, 1, 1, 2, 1], tr: ["cut", "flash", "cut", "wiperight"], color: "drama", motion: ["zoom_in", "pan"], music: ["zarba", "gala", "mashq", "raqs"], fx: []),
        Mood(id: "blog", name: Tx("Blog", "Блог"), icon: "📱", w: [2, 2, 1, 2, 3], tr: ["cut", "slideleft", "cut", "slideup"], color: "original", motion: ["none", "zoom_in"], music: ["lofi", "kunim", "qahva"], fx: []),
        Mood(id: "retro", name: Tx("Retro", "Ретро"), icon: "📼", w: [3, 2, 2, 1], tr: ["pixelize", "dissolve"], color: "retro", motion: ["zoom_out"], music: ["neon", "retro", "lofi"], fx: ["vhs", "grain"]),
        Mood(id: "mem", name: Tx("Mem", "Мем"), icon: "😂", w: [2, 1, 2, 1, 1], tr: ["cut", "zoomin", "cut"], color: "vivid", motion: ["zoom_in", "none", "zoom_out"], music: ["kulgi", "ayyor", "retro"], fx: []),
    ]
}

/// Kichik o‘lchamdagi kadr bahosi: qorong‘i, xira, titragan va takror joylar past ball oladi.
public struct FrameScore: Sendable {
    public static let side = 48
    public var t: Us; public let luma: Double, sharp: Double, sig: [Int], fx: Double; public var diff: Double, score = 0.0
    /// gap — ikki kadr orasi (µs); farq 250 ms ga keltiriladi.
    public init(t: Us, pixels p: [UInt8], previous q: [UInt8]?, gap: Us = 250_000) {
        let n = Self.side; var s = 0, lap = 0.0, d = 0, g = [Int](repeating: 0, count: 64), col = [Double](repeating: 0, count: Self.side)
        for y in 0..<n { for x in 0..<n { let v = Int(p[y * n + x]); s += v; g[(y * 8 / n) * 8 + x * 8 / n] += v
            if x > 0, y > 0, x < n - 1, y < n - 1 { let l = 4 * v - Int(p[y * n + x - 1]) - Int(p[y * n + x + 1]) - Int(p[(y - 1) * n + x]) - Int(p[(y + 1) * n + x]); lap += Double(l * l); col[x] += Double(abs(l)) * 0.5 }
            if let q { let z = abs(v - Int(q[y * n + x])); d += z; col[x] += Double(z) * 2 } } }
        // Diqqat markazi: harakat va mayda tafsilot ko‘proq bo‘lgan ustun
        let avg = col.reduce(0, +) / Double(n); var mm = 0.0, mx = 0.0; for x in 0..<n { let z = max(0, col[x] - avg); mm += z; mx += z * (Double(x) + 0.5) / Double(n) }
        fx = mm > 0 ? 0.5 + (mx / mm - 0.5) * 0.8 : 0.5
        let k = Double(n * n); self.t = t; luma = Double(s) / k; sharp = (lap / k).squareRoot(); diff = Double(d) / k * min(2, max(0.5, 250_000 / Double(max(33_000, gap)))); sig = g.map { $0 * 64 / (n * n) }
    }
    public static func rate(_ f: [FrameScore]) -> [FrameScore] {
        guard !f.isEmpty else { return f }; let top = max(3, f.map(\.sharp).sorted()[min(f.count - 1, Int(Double(f.count) * 0.9))])
        return f.map { x in var r = x, s = min(1.1, x.sharp / top); if x.luma < 45 { s -= (45 - x.luma) / 45 * 1.1 }; if x.luma > 225 { s -= (x.luma - 225) / 30 * 0.8 }
            if x.diff > 22 { s -= min(1, (x.diff - 22) / 25) * 0.8 } else { s += x.diff / 22 * 0.15 }; r.score = s; return r }
    }
    static func distance(_ a: [Int], _ b: [Int]) -> Double { let ma = Double(a.reduce(0, +)) / 64, mb = Double(b.reduce(0, +)) / 64; return zip(a, b).reduce(0.0) { $0 + abs((Double($1.0) - ma) - (Double($1.1) - mb)) } / 64 }
    /// Faylning kadr tezligi va yozuv to‘xtab qayta boshlangan joylari.
    public struct Meta: Sendable { public var cuts: [Us], fps: Double; public init(cuts: [Us] = [], fps: Double = 60) { self.cuts = cuts; self.fps = fps } }
    /// Tayanch kadrlar teng oraliqda yoziladi; oraliq birdan qisqarsa, o‘sha yerda yozuv uzilgan.
    public static func breaks(_ s: [Us]) -> [Us] { guard s.count > 3 else { return [] }; let d = zip(s.dropFirst(), s).map { $0 - $1 }, m = Double(d.sorted()[d.count / 2]); return d.indices.filter { Double(d[$0]) < m * 0.8 }.map { s[$0 + 1] } }
    /// Shundan kichik farq — o‘sha sahnaning o‘zi: ular orasidan kesilsa, video sakragandek ko‘rinadi.
    static let far = 45.0
    /// Boshida va oxirida telefon ko‘tariladi yoki tushiriladi: bu joylar olinmaydi.
    static func usable(_ d: Us) -> (Us, Us) { d > 5 * second ? (300_000, d - 700_000) : (0, max(0, d - 40_000)) }
    static func near(_ f: [FrameScore], _ t: Us) -> FrameScore? { f.min { abs($0.t - t) < abs($1.t - t) } }
    /// O‘rtacha ball, eng yomon kadr, ichidagi uzilish va chetidagi keskin burilish.
    static func score(_ f: [FrameScore], _ cuts: [Us], _ a: Us, _ l: Us) -> Double {
        let x = f.filter { $0.t >= a - 250_000 && $0.t <= a + l + 150_000 }; var s = near(f, a + l / 2)?.score ?? 0.5
        if !x.isEmpty { s = x.map(\.score).reduce(0, +) / Double(x.count) * 0.6 + x.map(\.score).min()! * 0.4 }
        s -= Double(cuts.filter { $0 > a + 60_000 && $0 < a + l - 60_000 }.count) * 0.6
        return x.contains { ($0.t < a + 500_000 || $0.t > a + l - 900_000) && $0.diff > 16 } ? s - 0.25 : s
    }
    struct Zone { let a: Us; var b: Us, n = 1 }
    /// Videoni m qismga bo‘ladi; qo‘shni qismlarning eng yaxshi joylari o‘xshash bo‘lsa, ular birlashtiriladi.
    static func scenes(_ f: [FrameScore], _ cuts: [Us], _ lo: Us, _ hi: Us, _ m: Int, _ len: Us) -> [Zone] {
        guard m > 1, f.count > 3 else { return [Zone(a: lo, b: hi, n: max(1, m))] }; var o: [Zone] = [], prev: [Int]?; let w = hi - lo
        for j in 0..<m {
            let a = lo + w * Us(j) / Us(m), b = lo + w * Us(j + 1) / Us(m), l = min(len, b - a), st = max(100_000, (b - a - l) / 8 + 1); var best = a, v = -99.0, t = a
            while t <= b - l { let q = score(f, cuts, t, l); if q > v { v = q; best = t }; t += st }
            let g = near(f, best + l / 2)!.sig; if let p = prev, distance(p, g) < far { o[o.count - 1].b = b; o[o.count - 1].n += 1 } else { o.append(Zone(a: a, b: b)) }; prev = g
        }
        return o
    }
    /// Eng yaxshi uzluksiz joylar, balidan kamayish tartibida.
    public static func windows(_ f: [FrameScore], dur: Us, len: Us, used: [[Int]] = [], cuts: [Us] = []) -> [(start: Us, score: Double)] {
        let last = max(0, dur - len); if f.isEmpty { return [(last / 2, 0)] }
        var all: [(start: Us, score: Double)] = [], t: Us = 0; let step = max(100_000, min(500_000, last / 40 + 1))
        while true {
            let x = f.filter { $0.t >= t - 60_000 && $0.t < t + len }
            if !x.isEmpty { var s = score(f, cuts, t, len); if used.contains(where: { distance($0, x[x.count / 2].sig) < 7 }) { s -= 0.6 }; all.append((t, s)) }
            if t >= last { break }; t = min(last, t + step)
        }
        var o: [(start: Us, score: Double)] = []; for w in all.sorted(by: { $0.score > $1.score }) where !o.contains(where: { abs($0.start - w.start) < Us(Double(len) * 0.6) }) { o.append(w) }
        return o.isEmpty ? [(last / 2, 0)] : o
    }
}

public enum Auto {
    public static let lengths = [7, 15, 30, 60]
    /// Bitta fayldan bir nechta lavha faqat sahnalari rostdan har xil bo‘lsa olinadi: bir sahnaning ichidan kesilmaydi.
    static func expand(_ src: [Clip], _ total: Us, _ scores: [String: [FrameScore]] = [:], _ meta: [String: FrameScore.Meta] = [:]) -> [Clip] {
        let each = total / Us(src.count), k = each <= 5 * second ? 1 : Int((Double(each) / 4.5e6).rounded(.up))
        return src.flatMap { c -> [Clip] in let m = c.isPhoto ? 1 : min(k, max(1, Int(c.srcDurUs / (3 * second)))); if m == 1 { return [c] }
            let z = FrameScore.scenes(scores[c.path] ?? [], meta[c.path]?.cuts ?? [], 0, c.srcDurUs, m, each / Us(m)); if z.count == 1 { return [c] }
            return z.map { var x = c; x.id = newId(); x.inUs = $0.a; x.outUs = $0.b; return x } }
    }
    /// scores — fayl yo‘li bo‘yicha tahlil natijasi. prev berilsa, qulflangan lavhalar o‘zgarmaydi.
    public static func build(_ src: [Clip], mood m: Mood, total: Us, beats: [Us], hasMusic: Bool, scores: [String: [FrameScore]], meta: [String: FrameScore.Meta] = [:], seed: Int = 0, previous prev: Project? = nil, name: String) throws -> Project {
        func rot<T>(_ l: [T], _ i: Int) -> T { l[(i + seed) % l.count] }
        let part = expand(src, total, scores, meta), multi = part.count > src.count; func piece(_ c: Clip) -> Bool { multi && c.outUs - c.inUs < c.srcDurUs }
        let caps = part.map { !$0.isPhoto && piece($0) ? Int(($0.outUs - $0.inUs) * 30 / second) : Montage.cap($0) }
        let same = prev != nil && prev!.clips.count == part.count && prev!.clips.contains(where: \.locked) && abs(prev!.totalUs - total) < 1000
        let b: [Int]
        if same { let s = prev!.segs; b = [0] + s.map { frame($0.index < s.count - 1 ? s[$0.index + 1].startUs : $0.endUs, 30) } } else { b = Montage.snapFrames(try Montage.redistribute(Montage.bounds(m.w, part.count, total), caps), beats, caps) }
        var used: [[Int]] = [], st = [Us](repeating: 0, count: part.count)
        for (i, c) in part.enumerated() where !c.isPhoto {
            let f = scores[c.path] ?? [], lo = piece(c) ? c.inUs : 0, hi = piece(c) ? c.outUs : c.srcDurUs, slot = frameUs(b[i + 1] - b[i])
            let us = FrameScore.usable(c.srcDurUs), l2 = max(lo, us.0), h2 = min(hi, us.1), fit = h2 - l2 >= slot + 500_000, x0 = fit ? l2 : lo, x1 = fit ? h2 : hi
            let w = FrameScore.windows(f.filter { $0.t >= x0 && $0.t < x1 }.map { var x = $0; x.t -= x0; return x }, dur: x1 - x0, len: min(slot + 500_000, x1 - x0), used: used, cuts: (meta[c.path]?.cuts ?? []).map { $0 - x0 })
            // Oldingi lavha shu videodan bo‘lsa, yangisi boshqa sahna bo‘lishi shart
            let old = i > 0 && part[i - 1].path == c.path ? FrameScore.near(f, st[i - 1] + frameUs(b[i] - b[i - 1]))?.sig : nil
            func apart(_ t: Us) -> Bool { guard let old, let g = FrameScore.near(f, x0 + t) else { return true }; return FrameScore.distance(old, g.sig) >= FrameScore.far }
            var pick = w[seed == 0 ? 0 : (seed + i) % min(w.count, 4)].start; if !apart(pick) { pick = w.first { apart($0.start) }?.start ?? pick }
            st[i] = x0 + pick; if let s = FrameScore.near(f, st[i] + slot / 2) { used.append(s.sig) }
        }
        var p = Project(name: name); p.duck = false; p.layers = prev?.layers ?? []
        p.clips = Montage.place(part, b, trans: { var t = Montage.transition(rot(m.tr, $0)); if t == "none", $0 < part.count - 1, part[$0 + 1].path == part[$0].path { t = "dissolve" }; return (t, Montage.transLen(t)) }, start: { i, _ in st[i] }).enumerated().map { i, c in
            if same, prev!.clips[i].locked { return prev!.clips[i] }
            var k = c; k.id = newId(); k.filter = Montage.color(m.color); k.motion = rot(m.motion, i); k.effect = m.fx.isEmpty ? "none" : m.fx[i % m.fx.count]; k.fill = true; k.volume = hasMusic ? 0.35 : 1; k.keys = []; return k }
        return p
    }
    /// Lavhani almashtirish: uyasi va umumiy vaqt o‘zgarmaydi.
    public static func replace(_ p: Project, _ i: Int, _ c: Clip) throws -> Project {
        let o = p.clips[i], need = Us((Double(o.durUs) * c.speed).rounded()); if !c.isPhoto, c.srcDurUs < need { throw CoreError.tooShort(needUs: o.durUs) }
        var k = o; k.path = c.path; k.name = c.name; k.isPhoto = c.isPhoto; k.srcDurUs = c.srcDurUs; k.hasAudio = c.hasAudio; k.width = c.width; k.height = c.height; k.hdr = c.hdr; k.speed = c.speed; k.inUs = c.isPhoto ? 0 : (c.srcDurUs - need) / 2; k.outUs = k.inUs + need
        k.rotate = 0; k.cropL = 0; k.cropT = 0; k.cropR = 1; k.cropB = 1; k.zoom = 1; k.panX = 0; k.panY = 0; k.keys = []; k.origPath = ""; var r = p; r.clips[i] = k; return r
    }
}

public enum Beats {
    /// pcm — 11025 Hz mono.
    public static func detect(_ pcm: [Float]) -> [Us] {
        let sr = 11025, hop = 256, win = 512, k = (pcm.count - win) / hop; guard k >= 20 else { return [] }
        let e = (0..<k).map { i -> Double in var s = 0.0; for j in 0..<win { let v = Double(pcm[i * hop + j]); s += v * v }; return log(s / Double(win) + 1e-6) }
        let d = (0..<k).map { $0 == 0 ? 0 : max(0, e[$0] - e[$0 - 1]) }, s = (0..<k).map { i in let r = max(0, i - 1)...min(k - 1, i + 1); return r.reduce(0.0) { $0 + d[$1] } / Double(r.count) }
        let mx = s.max()!; if mx < 0.05 { return [] }; let r = sr / hop; var o: [Us] = [], last = -second
        for i in 1..<(k - 1) { let w = max(0, i - r / 2)..<min(k, i + r / 2); if s[i] <= w.reduce(0.0, { $0 + s[$1] }) / Double(w.count) * 1.5 + mx * 0.08 { continue }
            if (max(0, i - 4)...min(k - 1, i + 4)).contains(where: { s[$0] > s[i] }) { continue }; let t = Us(i * hop) * second / Us(sr); if t - last >= 280_000 { o.append(t); last = t } }
        return o.count < 4 ? [] : o
    }
    public static func timeline(_ a: AudioTrack) -> [Us] { a.beats.filter { $0 >= a.inUs && $0 <= a.outUs }.map { $0 - a.inUs + a.startUs } }
    public static func fit(_ p: Project, _ a: AudioTrack) -> Project {
        let bs = timeline(a); if bs.isEmpty { return p }; var t: Us = 0, r = p
        r.clips = p.clips.map { c in var k = c; k.transition = "none"; let cap = c.isPhoto ? photoMaxUs : Us(Double(c.srcDurUs - c.inUs) / c.speed)
            guard let e = bs.filter({ $0 - t >= 400_000 && $0 - t <= cap }).min(by: { abs($0 - t - c.durUs) < abs($1 - t - c.durUs) }) else { t += c.durUs; return k }
            k.outUs = min(c.srcDurUs, c.inUs + Us(Double(e - t) * c.speed)); t = e; return k }
        return r
    }
}
