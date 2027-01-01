import Foundation

/// Rang va ovoz hisoblari: grafik kutubxonasiz, shuning uchun istalgan tizimda sinaladi.
public enum ColorMath {
    /// 3 qator × (r, g, b, qo‘shimcha). Kontrast faqat yorug‘likka, to‘yinganlik faqat rangga ta’sir qiladi (FFmpeg eq kabi).
    public static func matrix(_ c: Clip) -> [[Double]] {
        let k = Looks.combine(c), l = [0.299, 0.587, 0.114]
        let off = 0.5 - 0.5 * k.c + k.b
        var out: [[Double]] = []
        for i in 0..<3 {
            var row = [0.0, 0.0, 0.0, off]
            for j in 0..<3 {
                var v = 0.0
                for m in 0..<3 {
                    let e = (k.c - k.s) * l[m] + (m == i ? k.s : 0)
                    v += e * k.mix[m * 3 + j]
                }
                row[j] = v
            }
            out.append(row)
        }
        return out
    }
    public static func identity(_ m: [[Double]]) -> Bool {
        for i in 0..<3 { for j in 0..<4 where abs(m[i][j] - (i == j ? 1 : 0)) > 0.0005 { return false } }
        return true
    }

    /// Xromakey uchun rang kubi (RGBA, alfaga ko‘paytirilgan). Tartib: r eng tez o‘zgaradi.
    public static func chromaCube(color: Int32, sim: Double, blend: Double, size n: Int = 32) -> [Float] {
        func uv(_ r: Double, _ g: Double, _ b: Double) -> (Double, Double) { (-0.168736 * r - 0.331264 * g + 0.5 * b, 0.5 * r - 0.418688 * g - 0.081312 * b) }
        let c = UInt32(bitPattern: color), kr = Double(c >> 16 & 255) / 255, kg = Double(c >> 8 & 255) / 255, kb = Double(c & 255) / 255
        let k = uv(kr, kg, kb), greenish = kg >= kb
        var o = [Float](repeating: 0, count: n * n * n * 4), i = 0
        let d = Double(n - 1)
        for bi in 0..<n {
            for gi in 0..<n {
                for ri in 0..<n {
                    var r = Double(ri) / d, g = Double(gi) / d, b = Double(bi) / d
                    let q = uv(r, g, b), du = q.0 - k.0, dv = q.1 - k.1
                    let dist = ((du * du + dv * dv) / 2).squareRoot()
                    let a = blend > 0.0001 ? min(1, max(0, (dist - sim) / blend)) : (dist > sim ? 1 : 0)
                    // Chetdagi yashil yoki ko‘k soyani bosish
                    if greenish, g > max(r, b) { g = max(r, b) + (g - max(r, b)) * 0.35 } else if !greenish, b > max(r, g) { b = max(r, g) + (b - max(r, g)) * 0.35 }
                    r *= a; g *= a; b *= a
                    o[i] = Float(r); o[i + 1] = Float(g); o[i + 2] = Float(b); o[i + 3] = Float(a)
                    i += 4
                }
            }
        }
        return o
    }

    /// Kadr chetlaridagi asosiy rang yashil yoki ko‘k bo‘lsa, shuni qaytaradi.
    public static func autoKey(_ px: [(r: Int, g: Int, b: Int)]) -> Int32? {
        var hit: [(r: Int, g: Int, b: Int)] = []
        for p in px {
            let mx = max(p.r, p.g, p.b), mn = min(p.r, p.g, p.b), d = mx - mn
            guard d > 0, Double(d) / Double(mx) > 0.45, mx > 63 else { continue }
            var h: Double
            if mx == p.r { h = 60 * Double(p.g - p.b) / Double(d) } else if mx == p.g { h = 120 + 60 * Double(p.b - p.r) / Double(d) } else { h = 240 + 60 * Double(p.r - p.g) / Double(d) }
            if h < 0 { h += 360 }
            if h >= 75, h <= 260 { hit.append(p) }
        }
        guard !px.isEmpty, Double(hit.count) >= Double(px.count) * 0.55 else { return nil }
        let m = hit.count / 2
        let r = hit.map(\.r).sorted()[m], g = hit.map(\.g).sorted()[m], b = hit.map(\.b).sorted()[m]
        return Int32(bitPattern: 0xFF00_0000 | UInt32(r) << 16 | UInt32(g) << 8 | UInt32(b))
    }
}

/// Bo‘lakli chiziqli ovoz balandligi.
public struct Gain: Equatable, Sendable {
    public var t: Us, v: Double
    public init(_ t: Us, _ v: Double) { self.t = t; self.v = v }

    public static func at(_ l: [Gain], _ t: Us) -> Double {
        guard let f = l.first, let e = l.last else { return 1 }
        if t <= f.t { return f.v }
        if t >= e.t { return e.v }
        var lo = 0, hi = l.count - 1
        while hi - lo > 1 { let m = (lo + hi) / 2; if l[m].t <= t { lo = m } else { hi = m } }
        let a = l[lo], b = l[hi]
        return a.v + (b.v - a.v) * Double(t - a.t) / Double(max(1, b.t - a.t))
    }
    /// Ohista kirish va chiqish.
    public static func fade(start s: Us, end e: Us, into: Us, out: Us, volume v: Double) -> [Gain] {
        let a = min(max(1, into), (e - s) / 2), b = min(max(1, out), (e - s) / 2)
        var r = [Gain(s, 0), Gain(s + a, v)]
        if e - b > s + a { r.append(Gain(e - b, v)) }
        r.append(Gain(e, 0))
        return r
    }
    /// Ikki egri chiziq ko‘paytmasi, faqat [s, e] oralig‘ida.
    public static func mul(_ a: [Gain], _ d: [Gain], _ s: Us, _ e: Us) -> [Gain] {
        if d.isEmpty { return a }
        let ts = Set(a.map(\.t) + d.map(\.t).filter { $0 > s && $0 < e }).sorted()
        return ts.map { Gain($0, at(a, $0) * at(d, $0)) }
    }
}

public enum Duck {
    public static let step: Us = 50_000
    public static let low = 0.22
    /// levels — har 50 ms dagi nutq cho‘qqisi (0…1). Nutq boshlanmasdan sal oldin pasayadi, tugagach asta ko‘tariladi.
    public static func curve(_ levels: [Float], threshold: Float = 0.06) -> [Gain] {
        guard !levels.isEmpty else { return [] }
        let n = levels.count
        var on = [Bool](repeating: false, count: n), last = -100
        for i in 0..<n {
            if levels[i] > threshold { last = i }
            on[i] = i - last <= 6
        }
        var r: [Gain] = [], i = 0
        while i < n {
            guard on[i] else { i += 1; continue }
            var j = i
            while j + 1 < n, on[j + 1] || (j + 6 < n && on[(j + 1)...(j + 6)].contains(true)) { j += 1 }
            let a = Us(i) * step, b = Us(j + 1) * step
            r += [Gain(max(0, a - 120_000), 1), Gain(a, low), Gain(b, low), Gain(b + 400_000, 1)]
            i = j + 1
        }
        // Yaqin joylar ustma-ust tushsa tartib buzilmasin
        var o: [Gain] = []
        for g in r { if let l = o.last, g.t <= l.t { if g.v < l.v { o[o.count - 1].v = g.v }; continue }; o.append(g) }
        return o
    }
}

public enum Silence {
    /// peaks — har 50 ms cho‘qqi. Saqlanadigan oraliqlar (klip boshidan, mikrosoniya).
    public static func keep(_ peaks: [Float], db: Double, minUs: Us, dur: Us, pad: Us = 80_000) -> [(Us, Us)] {
        let th = Float(pow(10, db / 20)), st = Duck.step
        var out: [(Us, Us)] = [], cur: Us = 0, i = 0
        while i < peaks.count {
            guard peaks[i] < th else { i += 1; continue }
            var j = i
            while j < peaks.count, peaks[j] < th { j += 1 }
            let a = Us(i) * st, b = j >= peaks.count ? dur : min(dur, Us(j) * st)
            if b - a >= minUs {
                let e = a == 0 ? 0 : min(dur, a + pad)
                if e - cur >= 100_000 { out.append((cur, e)) }
                cur = b >= dur ? dur : max(e, b - pad)
            }
            i = j
        }
        if dur - cur >= 100_000 { out.append((cur, dur)) }
        return out
    }
    public static func cut(_ c: Clip, _ peaks: [Float], db: Double, minUs: Us) -> [Clip] {
        let len = c.outUs - c.inUs, k = keep(peaks, db: db, minUs: minUs, dur: len)
        if k.isEmpty || (k.count == 1 && k[0].0 == 0 && k[0].1 == len) { return k.isEmpty ? [] : [c] }
        return k.enumerated().map { i, r in
            var x = c
            x.id = newId()
            x.inUs = c.inUs + r.0
            x.outUs = c.inUs + r.1
            x.keys = []
            x.transition = i == k.count - 1 ? c.transition : "none"
            return x
        }
    }
}

/// Ustma-ust tushmaydigan bo‘laklarni eng kam yo‘lakka joylaydi.
public enum Lanes {
    public static func assign(_ r: [(start: Us, end: Us)], gap: Us = 0) -> [Int] {
        var ends: [Us] = [], out = [Int](repeating: 0, count: r.count)
        for i in r.indices.sorted(by: { r[$0].start < r[$1].start }) {
            if let k = ends.firstIndex(where: { $0 + gap <= r[i].start }) { out[i] = k; ends[k] = r[i].end } else { out[i] = ends.count; ends.append(r[i].end) }
        }
        return out
    }
}

public struct Curve: Identifiable, Sendable {
    public let id: String, name: Tx, v: [Double]
    init(_ id: String, _ uz: String, _ ru: String, _ v: [Double]) { self.id = id; name = Tx(uz, ru); self.v = v }
    public static let all = [
        Curve("up", "Asta tezlashish", "Плавное ускорение", [0.5, 0.6, 0.7, 0.9, 1.1, 1.4, 1.7, 2, 2.4, 2.8]),
        Curve("down", "Asta sekinlashish", "Плавное замедление", [2.8, 2.4, 2, 1.7, 1.4, 1.1, 0.9, 0.7, 0.6, 0.5]),
        Curve("montage", "Montaj", "Монтаж", [1.6, 1.6, 1.2, 0.6, 0.35, 0.35, 0.6, 1.2, 1.6, 1.6]),
        Curve("hero", "Qahramon", "Герой", [1, 1, 1, 0.45, 0.25, 0.25, 0.45, 1, 1, 1]),
        Curve("bullet", "O‘q", "Пуля", [2.5, 2.5, 1.5, 0.3, 0.25, 0.25, 0.3, 1.5, 2.5, 2.5]),
        Curve("jump", "Sakrash", "Прыжок", [0.5, 0.6, 1, 2, 3, 3, 2, 1, 0.6, 0.5]),
        Curve("flash", "Chaqmoq", "Молния", [0.4, 0.4, 3, 3, 0.4, 0.4, 3, 3, 0.4, 0.4]),
    ]
    public func at(_ x: Double) -> Double {
        let q = min(1, max(0, x)) * Double(v.count - 1), i = min(v.count - 2, Int(q))
        return v[i] + (v[i + 1] - v[i]) * (q - Double(i))
    }
    /// Manba bo‘laklari va ularning natijaviy uzunligi.
    public func pieces(_ len: Us, count n: Int = 40) -> [(from: Us, to: Us, dur: Us)] {
        (0..<n).map { i in
            let a = len * Us(i) / Us(n), b = len * Us(i + 1) / Us(n)
            return (a, b, Us(Double(b - a) / at((Double(i) + 0.5) / Double(n))))
        }
    }
}

public struct CollageLayout: Identifiable, Sendable {
    public typealias Cell = (x: Double, y: Double, w: Double, h: Double)
    public let id: String, name: Tx, cells: [Cell]
    init(_ id: String, _ uz: String, _ ru: String, _ c: [Cell]) { self.id = id; name = Tx(uz, ru); cells = c }
    public static let all = [
        CollageLayout("2v", "2 yonma-yon", "2 рядом", [(0, 0, 0.5, 1), (0.5, 0, 0.5, 1)]),
        CollageLayout("2h", "2 ustma-ust", "2 друг над другом", [(0, 0, 1, 0.5), (0, 0.5, 1, 0.5)]),
        CollageLayout("3h", "3 qator", "3 ряда", [(0, 0, 1, 1 / 3.0), (0, 1 / 3.0, 1, 1 / 3.0), (0, 2 / 3.0, 1, 1 / 3.0)]),
        CollageLayout("3m", "1 katta + 2", "1 большой + 2", [(0, 0, 1, 0.6), (0, 0.6, 0.5, 0.4), (0.5, 0.6, 0.5, 0.4)]),
        CollageLayout("4", "4 katak", "4 ячейки", [(0, 0, 0.5, 0.5), (0.5, 0, 0.5, 0.5), (0, 0.5, 0.5, 0.5), (0.5, 0.5, 0.5, 0.5)]),
        CollageLayout("6", "6 katak", "6 ячеек", (0..<6).map { (Double($0 % 2) * 0.5, Double($0 / 2) / 3, 0.5, 1 / 3.0) }),
    ]
    /// Kataklar qatlam sifatida: loyiha kompozitori shu qatlamlarni o‘zi yig‘adi.
    public func layers(_ src: [Clip], aspect: Double, len: Us) -> [Layer] {
        let base = min(1, aspect) // kadr balandligi 1 bo‘lgandagi qisqa tomon
        return zip(cells, src).map { r, c in
            var l = Layer(c.isPhoto ? .image : .video, text: c.name, path: c.path, start: 0, end: c.isPhoto ? len : min(len, c.srcDurUs))
            l.vw = c.width
            l.vh = c.height
            l.srcDurUs = c.srcDurUs
            l.hasAudio = c.hasAudio
            l.cx = r.x + r.w / 2
            l.cy = r.y + r.h / 2
            let cell = r.w * aspect / r.h, a = Double(max(1, c.width)) / Double(max(1, c.height))
            if a > cell { let k = cell / a; l.cropL = (1 - k) / 2; l.cropR = (1 + k) / 2 } else { let k = a / cell; l.cropT = (1 - k) / 2; l.cropB = (1 + k) / 2 }
            l.scale = r.w * aspect / (base * 0.5)
            return l
        }
    }
}

public struct Quick: Identifiable, Sendable {
    public let id: String, name: Tx, c1: UInt32, c2: UInt32, title: Tx
    let filter: String, effect: String, motion: String, tr: [String], ms: Us, emoji: [String], style: Int
    init(_ id: String, _ uz: String, _ ru: String, _ c1: UInt32, _ c2: UInt32, _ filter: String, _ effect: String, _ motion: String, _ tr: [String], _ ms: Us, _ emoji: [String], _ style: Int, _ tu: String, _ trr: String) {
        self.id = id; name = Tx(uz, ru); self.c1 = c1; self.c2 = c2; self.filter = filter; self.effect = effect; self.motion = motion; self.tr = tr; self.ms = ms; self.emoji = emoji; self.style = style; title = Tx(tu, trr)
    }
    public static let all = [
        Quick("kino", "Kino", "Кино", 0xFF134E66, 0xFF111827, "cine", "bars", "none", ["fadeblack"], 900, [], 9, "Kino", "Кино"),
        Quick("vlog", "Vlog", "Влог", 0xFFF59E0B, 0xFFEF4444, "warm", "none", "none", ["slideleft", "slideright"], 400, ["✨"], 0, "Mening kunim", "Мой день"),
        Quick("retro", "Retro", "Ретро", 0xFFD97706, 0xFF7C3AED, "retro", "vhs", "none", ["pixelize"], 600, ["📼"], 4, "Retro", "Ретро"),
        Quick("dinamik", "Dinamik", "Динамика", 0xFF22D3EE, 0xFF8B5CF6, "vivid", "none", "zoom_in", ["zoomin", "wiperight"], 300, ["⚡"], 6, "Boshladik!", "Поехали!"),
        Quick("sevgi", "Sevgi", "Любовь", 0xFFEC4899, 0xFFFBCFE8, "pink", "glow", "none", ["dissolve"], 1000, ["❤️", "💕"], 8, "Seni sevaman", "Люблю тебя"),
        Quick("toy", "To‘y", "Свадьба", 0xFFEAB308, 0xFFFFFBEB, "gold", "glow", "zoom_in", ["fadewhite"], 1000, ["💍", "🌹"], 14, "Baxtli kun", "Счастливый день"),
        Quick("sport", "Sport", "Спорт", 0xFFDC2626, 0xFF111827, "drama", "none", "zoom_in", ["wipeleft"], 300, ["🔥"], 12, "G‘alaba!", "Победа!"),
        Quick("xotira", "Xotiralar", "Воспоминания", 0xFF6B7280, 0xFF1F2937, "mono", "grain", "zoom_out", ["fade"], 1200, [], 8, "Xotiralar…", "Воспоминания…"),
        Quick("tugilgan", "Tug‘ilgan kun", "День рождения", 0xFF8B5CF6, 0xFFFACC15, "vivid", "none", "zoom_in", ["circleopen", "slideup"], 500, ["🎂", "🎉", "🎈"], 7, "Tug‘ilgan kuning bilan!", "С днём рождения!"),
    ]
    public func apply(_ p: Project, russian: Bool) -> Project {
        guard !p.clips.isEmpty else { return p }
        var r = p
        for i in r.clips.indices {
            r.clips[i].filter = filter
            r.clips[i].filterAmount = 1
            r.clips[i].effect = effect
            r.clips[i].motion = motion
            r.clips[i].transition = i < r.clips.count - 1 ? tr[i % tr.count] : "none"
            r.clips[i].transUs = ms * 1000
        }
        let e = min(r.totalUs, 3 * second)
        for (i, s) in emoji.enumerated() {
            var l = Layer(.emoji, text: s, start: 300_000 * Us(i), end: e)
            l.cx = i % 2 == 0 ? 0.2 : 0.8
            l.cy = i < 2 ? 0.3 : 0.65
            l.scale = 0.8
            l.animIn = "pop"
            l.animOut = "fade"
            r.layers.append(l)
        }
        var t = Layer(.text, text: title.text(russian), end: e)
        t.cy = 0.45
        t.scale = 1.3
        t.animIn = "pop"
        t.animOut = "fade"
        t.textAnim = id == "xotira" ? "typewriter" : "none"
        r.layers.append(Style.all[style].apply(t))
        return r
    }
}

/// Titroqni olish: kadrlar orasidagi siljishlardan silliq yo‘l hisoblanadi.
public enum Steady {
    /// moves — oldingi kadrga nisbatan siljish (kadr ulushida). Natija — har kadrni qancha surish kerakligi; chetdan chiqmaydi.
    public static func offsets(_ moves: [(x: Double, y: Double)], radius: Int, limit: Double) -> [(x: Double, y: Double)] {
        var px: [Double] = [], py: [Double] = [], x = 0.0, y = 0.0
        for m in moves { x += m.x; y += m.y; px.append(x); py.append(y) }
        func smooth(_ p: [Double]) -> [Double] {
            var o = p
            for i in p.indices {
                var s = 0.0, w = 0.0
                for j in max(0, i - radius)...min(p.count - 1, i + radius) {
                    let d = Double(j - i) / (Double(radius) * 0.5), g = exp(-0.5 * d * d)
                    s += p[j] * g
                    w += g
                }
                o[i] = s / w
            }
            return o
        }
        guard !px.isEmpty else { return [] }
        let sx = smooth(px), sy = smooth(py)
        func lim(_ v: Double) -> Double { min(limit, max(-limit, v)) }
        return px.indices.map { (lim(sx[$0] - px[$0]), lim(sy[$0] - py[$0])) }
    }
}

/// Stereo cho‘qqi cheklagich: ovozlar qo‘shilganda ham buzilish chiqmaydi. Kechikishi bir blok, oxirida qaytarib olinadi.
public struct Limiter {
    static let block = 256
    let limit: Float
    private var hold: [Float] = [], gain: Float = 1
    public init(limit: Float = 0.97) { self.limit = limit }

    private func need(_ b: ArraySlice<Float>) -> Float {
        var m: Float = 0
        for v in b { m = max(m, abs(v)) }
        return m > limit ? limit / m : 1
    }
    public mutating func process(_ x: [Float], last: Bool = false) -> [Float] {
        hold += x
        let n = Self.block * 2
        var out: [Float] = [], i = 0
        out.reserveCapacity(hold.count)
        while hold.count - i >= n * 2 || (last && i < hold.count) {
            let a = hold[i..<min(hold.count, i + n)], b = hold[min(hold.count, i + n)..<min(hold.count, i + n * 2)]
            // Keyingi blok balandroq bo‘lsa, pasayish oldindan tugaydi
            let now = min(gain, need(a)), target = min(need(a), need(b)), to = target < now ? target : min(target, now + 0.02)
            let c = a.count
            for (k, v) in a.enumerated() { out.append(max(-limit, min(limit, v * (now + (to - now) * Float(k) / Float(c))))) }
            gain = to
            i += c
        }
        hold.removeFirst(i)
        return out
    }
}
