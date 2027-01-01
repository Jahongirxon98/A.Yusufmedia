import Foundation

public let schemaVersion = 1
/// Barcha vaqtlar butun mikrosoniyada: Android bilan bir xil project.json.
public typealias Us = Int64
public let second: Us = 1_000_000
public let photoMaxUs: Us = 60 * second
public let minClipUs: Us = 100_000

public func newId() -> String { String(UUID().uuidString.lowercased().prefix(12)) }

public struct Tx: Hashable, Sendable {
    public let uz: String, ru: String
    public init(_ uz: String, _ ru: String) { self.uz = uz; self.ru = ru }
    public func text(_ russian: Bool) -> String { russian ? ru : uz }
}

public typealias JSONDict = [String: Any]

extension Dictionary where Key == String, Value == Any {
    func str(_ k: String, _ d: String = "") -> String { self[k] as? String ?? d }
    func dbl(_ k: String, _ d: Double = 0) -> Double { (self[k] as? NSNumber)?.doubleValue ?? d }
    func int(_ k: String, _ d: Int = 0) -> Int { (self[k] as? NSNumber)?.intValue ?? d }
    func us(_ k: String, _ d: Us = 0) -> Us { (self[k] as? NSNumber)?.int64Value ?? d }
    func bool(_ k: String, _ d: Bool = false) -> Bool { (self[k] as? NSNumber)?.boolValue ?? d }
    func list(_ k: String) -> [JSONDict] { self[k] as? [JSONDict] ?? [] }
}

/// Kalit kadr: t klip yoki qatlam boshidan; x, y kadr ulushida.
public struct Key: Equatable, Sendable {
    public var t: Us, x: Double, y: Double, s: Double, r: Double, o: Double
    public init(_ t: Us, _ x: Double, _ y: Double, _ s: Double, _ r: Double = 0, _ o: Double = 1) { self.t = t; self.x = x; self.y = y; self.s = s; self.r = r; self.o = o }
}

public enum Keys {
    public static func ease(_ p: Double) -> Double { p * p * (3 - 2 * p) }
    public static func at(_ l: [Key], _ t: Us, _ def: Key) -> Key {
        guard let f = l.first, let e = l.last else { return def }
        if t <= f.t { return f }
        if t >= e.t { return e }
        let i = l.lastIndex { $0.t <= t }!; let a = l[i], b = l[i + 1]
        let p = ease(min(1, max(0, Double(t - a.t) / Double(max(1, b.t - a.t)))))
        func m(_ x: Double, _ y: Double) -> Double { x + (y - x) * p }
        return Key(t, m(a.x, b.x), m(a.y, b.y), m(a.s, b.s), m(a.r, b.r), m(a.o, b.o))
    }
    public static func near(_ l: [Key], _ t: Us, _ tol: Us = 100_000) -> Key? { l.first { abs($0.t - t) <= tol } }
    public static func upsert(_ l: [Key], _ k: Key, _ tol: Us = 60_000) -> [Key] { (l.filter { abs($0.t - k.t) > tol } + [k]).sorted { $0.t < $1.t } }
    static func json(_ l: [Key]) -> [[Any]] { l.map { [$0.t, $0.x, $0.y, $0.s, $0.r, $0.o] } }
    static func of(_ a: Any?) -> [Key] {
        guard let a = a as? [[NSNumber]] else { return [] }
        return a.map { k in
            func d(_ i: Int, _ v: Double) -> Double { i < k.count ? k[i].doubleValue : v }
            return Key(k.first?.int64Value ?? 0, d(1, 0), d(2, 0), d(3, 1), d(4, 0), d(5, 1))
        }.sorted { $0.t < $1.t }
    }
}

public struct Adjust: Equatable, Sendable {
    public var brightness = 0.0, contrast = 1.0, saturation = 1.0, warmth = 0.0, vignette = 0.0, sharpen = 0.0
    public init() {}
    var json: JSONDict { ["b": brightness, "c": contrast, "s": saturation, "w": warmth, "v": vignette, "sh": sharpen] }
    static func of(_ a: Any?) -> Adjust {
        var r = Adjust(); guard let j = a as? JSONDict else { return r }
        r.brightness = j.dbl("b"); r.contrast = j.dbl("c", 1); r.saturation = j.dbl("s", 1); r.warmth = j.dbl("w"); r.vignette = j.dbl("v"); r.sharpen = j.dbl("sh"); return r
    }
}

public struct Clip: Equatable, Identifiable, Sendable {
    public var id = newId()
    /// Loyiha papkasidagi fayl nomi (iOS ilova papkasi yo‘li o‘zgarib turadi, shuning uchun to‘liq yo‘l saqlanmaydi).
    public var path: String
    public var name = ""
    public var isPhoto = false
    public var srcDurUs: Us
    public var hasAudio = true
    public var width = 1080, height = 1920
    public var inUs: Us = 0, outUs: Us
    public var speed = 1.0, volume = 1.0, muted = false
    public var filter = "none", filterAmount = 1.0, adjust = Adjust(), effect = "none", motion = "none"
    public var fill = false, rotate = 0, flipH = false, flipV = false
    public var transition = "none", transUs: Us = 600_000
    public var cropL = 0.0, cropT = 0.0, cropR = 1.0, cropB = 1.0
    public var zoom = 1.0, panX = 0.0, panY = 0.0
    public var keys: [Key] = []
    public var audioFx = "none", denoise = false, hdr = false, locked = false
    public var origPath = "", origIn: Us = 0, origOut: Us = 0
    /// Ko‘rinishi olingan shablon va tezlik egri chizig‘i
    public var tpl = "", ramp = "none"

    public init(path: String, srcDurUs: Us, isPhoto: Bool = false, name: String = "") { self.path = path; self.srcDurUs = srcDurUs; self.outUs = srcDurUs; self.isPhoto = isPhoto; self.name = name; if isPhoto { hasAudio = false } }

    public var durUs: Us { max(minClipUs / 2, Us((Double(outUs - inUs) / speed).rounded())) }
    public var cropW: Double { cropR - cropL }
    public var cropH: Double { cropB - cropT }
    public var aspect: Double {
        let turned = rotate % 180 != 0
        return max(1, Double(turned ? height : width) * cropW) / max(1, Double(turned ? width : height) * cropH)
    }
    public var base: Key { Key(0, panX, panY, zoom) }

    public var json: JSONDict {
        ["id": id, "sourceId": (path as NSString).lastPathComponent, "path": path, "name": name, "photo": isPhoto, "srcUs": srcDurUs, "aud": hasAudio, "w": width, "h": height,
         "inUs": inUs, "outUs": outUs, "speed": speed, "vol": volume, "mute": muted, "filter": filter, "fa": filterAmount, "adj": adjust.json, "fx": effect, "motion": motion,
         "fill": fill, "rot": rotate, "fh": flipH, "fv": flipV, "tr": transition, "trUs": transUs, "cl": cropL, "ct": cropT, "cr": cropR, "cb": cropB, "z": zoom, "px": panX, "py": panY,
         "keys": Keys.json(keys), "afx": audioFx, "dn": denoise, "hdr": hdr, "lock": locked, "op": origPath, "oi": origIn, "oo": origOut, "tpl": tpl, "ramp": ramp]
    }
    public static func of(_ j: JSONDict) -> Clip {
        let src = j.us("srcUs", second); var c = Clip(path: j.str("path"), srcDurUs: src, isPhoto: j.bool("photo"), name: j.str("name"))
        c.id = j.str("id", newId()); c.hasAudio = j.bool("aud", true); c.width = j.int("w", 1080); c.height = j.int("h", 1920); c.inUs = j.us("inUs"); c.outUs = j.us("outUs", src)
        c.speed = max(0.05, j.dbl("speed", 1)); c.volume = j.dbl("vol", 1); c.muted = j.bool("mute"); c.filter = j.str("filter", "none"); c.filterAmount = j.dbl("fa", 1); c.adjust = .of(j["adj"])
        c.effect = j.str("fx", "none"); c.motion = j.str("motion", "none"); c.fill = j.bool("fill"); c.rotate = j.int("rot"); c.flipH = j.bool("fh"); c.flipV = j.bool("fv")
        c.transition = j.str("tr", "none"); c.transUs = j.us("trUs", 600_000); c.cropL = j.dbl("cl"); c.cropT = j.dbl("ct"); c.cropR = j.dbl("cr", 1); c.cropB = j.dbl("cb", 1)
        c.zoom = j.dbl("z", 1); c.panX = j.dbl("px"); c.panY = j.dbl("py"); c.keys = Keys.of(j["keys"]); c.audioFx = j.str("afx", "none"); c.denoise = j.bool("dn"); c.hdr = j.bool("hdr"); c.locked = j.bool("lock")
        c.origPath = j.str("op"); c.origIn = j.us("oi"); c.origOut = j.us("oo"); c.tpl = j.str("tpl"); c.ramp = j.str("ramp", "none"); return c
    }
}

public enum LayerKind: String, Sendable { case text = "TEXT", emoji = "EMOJI", image = "IMAGE", video = "VIDEO", meme = "MEME", bezak = "BEZAK" }

public struct Layer: Equatable, Identifiable, Sendable {
    public var id = newId()
    public var kind: LayerKind
    public var text = "", path = ""
    public var startUs: Us = 0, endUs: Us = 3 * second
    public var cx = 0.5, cy = 0.5, scale = 1.0, rotation = 0.0, opacity = 1.0
    public var color: Int32 = -1, font = 0, bold = true, italic = false, caps = false
    public var bgOn = false, bgColor = Int32(bitPattern: 0xCC00_0000)
    public var outline = true, outlineColor = Int32(bitPattern: 0xFF00_0000), shadow = false, align = 1
    public var animIn = "none", animOut = "none", textAnim = "none", karaokeColor = Int32(bitPattern: 0xFFFF_D60A)
    public var srcDurUs: Us = 0, inUs: Us = 0, speed = 1.0, vw = 0, vh = 0, volume = 1.0, hasAudio = false
    public var cropL = 0.0, cropT = 0.0, cropR = 1.0, cropB = 1.0
    public var border = 0.0, borderColor: Int32 = -1, mask = "none", blend = "normal"
    public var chroma = false, chromaColor = Int32(bitPattern: 0xFF00_FF00), chromaSim = 0.2, chromaBlend = 0.1
    public var keys: [Key] = []
    public var pin = false, sub = false
    /// Shablon yozuvining uslubi, bir urish soniyasi, shablon qo‘ygan qatlam belgisi
    public var kst = "", beat = 0.5, auto = false

    public init(_ kind: LayerKind, text: String = "", path: String = "", start: Us = 0, end: Us = 3 * second) { self.kind = kind; self.text = text; self.path = path; startUs = start; endUs = end }
    public var durUs: Us { max(1, endUs - startUs) }
    public var base: Key { Key(0, cx, cy, scale, rotation, opacity) }
    public var media: Bool { kind == .image || kind == .video }
    public var ratioHW: Double { Double(vh > 0 ? vh : 9) * (cropB - cropT) / max(0.01, Double(vw > 0 ? vw : 16) * (cropR - cropL)) }

    public var json: JSONDict {
        ["id": id, "k": kind.rawValue, "t": text, "path": path, "sUs": startUs, "eUs": endUs, "cx": cx, "cy": cy, "sc": scale, "r": rotation, "op": opacity, "col": color, "font": font, "b": bold, "i": italic, "caps": caps,
         "bg": bgOn, "bgc": bgColor, "ol": outline, "olc": outlineColor, "sh": shadow, "al": align, "ai": animIn, "ao": animOut, "ta": textAnim, "kc": karaokeColor, "srcUs": srcDurUs, "inUs": inUs, "sp": speed, "vw": vw, "vh": vh,
         "vol": volume, "aud": hasAudio, "cl": cropL, "ct": cropT, "cr": cropR, "cb": cropB, "bw": border, "bwc": borderColor, "mask": mask, "blend": blend, "ck": chroma, "ckc": chromaColor, "cks": chromaSim, "ckb": chromaBlend,
         "keys": Keys.json(keys), "pin": pin, "sub": sub, "kst": kst, "beat": beat, "auto": auto]
    }
    public static func of(_ j: JSONDict) -> Layer {
        func c(_ k: String, _ d: Int32) -> Int32 { (j[k] as? NSNumber).map { Int32(truncatingIfNeeded: $0.int64Value) } ?? d }
        var l = Layer(LayerKind(rawValue: j.str("k", "TEXT")) ?? .text, text: j.str("t"), path: j.str("path"), start: j.us("sUs"), end: j.us("eUs", 3 * second)); let d = l
        l.id = j.str("id", newId()); l.cx = j.dbl("cx", 0.5); l.cy = j.dbl("cy", 0.5); l.scale = j.dbl("sc", 1); l.rotation = j.dbl("r"); l.opacity = j.dbl("op", 1); l.color = c("col", -1); l.font = j.int("font"); l.bold = j.bool("b", true); l.italic = j.bool("i"); l.caps = j.bool("caps")
        l.bgOn = j.bool("bg"); l.bgColor = c("bgc", d.bgColor); l.outline = j.bool("ol", true); l.outlineColor = c("olc", d.outlineColor); l.shadow = j.bool("sh"); l.align = j.int("al", 1); l.animIn = j.str("ai", "none"); l.animOut = j.str("ao", "none"); l.textAnim = j.str("ta", "none"); l.karaokeColor = c("kc", d.karaokeColor)
        l.srcDurUs = j.us("srcUs"); l.inUs = j.us("inUs"); l.speed = max(0.05, j.dbl("sp", 1)); l.vw = j.int("vw"); l.vh = j.int("vh"); l.volume = j.dbl("vol", 1); l.hasAudio = j.bool("aud"); l.cropL = j.dbl("cl"); l.cropT = j.dbl("ct"); l.cropR = j.dbl("cr", 1); l.cropB = j.dbl("cb", 1)
        l.border = j.dbl("bw"); l.borderColor = c("bwc", -1); l.mask = j.str("mask", "none"); l.blend = j.str("blend", "normal"); l.chroma = j.bool("ck"); l.chromaColor = c("ckc", d.chromaColor); l.chromaSim = j.dbl("cks", 0.2); l.chromaBlend = j.dbl("ckb", 0.1); l.keys = Keys.of(j["keys"]); l.pin = j.bool("pin"); l.sub = j.bool("sub"); l.kst = j.str("kst"); l.beat = j.dbl("beat", 0.5); l.auto = j.bool("auto"); return l
    }
}

public struct AudioTrack: Equatable, Identifiable, Sendable {
    public var id = newId()
    public var path: String, name: String
    public var srcDurUs: Us, startUs: Us = 0, inUs: Us = 0, outUs: Us
    public var volume = 1.0, muted = false, fadeInUs: Us = 0, fadeOutUs: Us = 0, voice = false, audioFx = "none", denoise = false
    public var beats: [Us] = [], auto = false
    public init(path: String, name: String, srcDurUs: Us) { self.path = path; self.name = name; self.srcDurUs = srcDurUs; outUs = srcDurUs }
    public var durUs: Us { max(1, outUs - inUs) }
    public var endUs: Us { startUs + durUs }
    public var json: JSONDict { ["id": id, "path": path, "name": name, "srcUs": srcDurUs, "sUs": startUs, "inUs": inUs, "outUs": outUs, "vol": volume, "mute": muted, "fi": fadeInUs, "fo": fadeOutUs, "voice": voice, "afx": audioFx, "dn": denoise, "beats": beats, "auto": auto] }
    public static func of(_ j: JSONDict) -> AudioTrack {
        var a = AudioTrack(path: j.str("path"), name: j.str("name"), srcDurUs: j.us("srcUs", second)); a.id = j.str("id", newId()); a.startUs = j.us("sUs"); a.inUs = j.us("inUs"); a.outUs = j.us("outUs", a.srcDurUs); a.volume = j.dbl("vol", 1); a.muted = j.bool("mute")
        a.fadeInUs = j.us("fi"); a.fadeOutUs = j.us("fo"); a.voice = j.bool("voice"); a.audioFx = j.str("afx", "none"); a.denoise = j.bool("dn"); a.beats = (j["beats"] as? [NSNumber])?.map(\.int64Value) ?? []; a.auto = j.bool("auto"); return a
    }
}

public enum Ratio: String, CaseIterable, Sendable {
    case r9_16 = "R9_16", r16_9 = "R16_9", r1_1 = "R1_1", r4_5 = "R4_5", r3_4 = "R3_4", r4_3 = "R4_3", r21_9 = "R21_9", original = "ORIGINAL"
    public var size: (w: Int, h: Int) { switch self { case .r9_16: (9, 16); case .r16_9: (16, 9); case .r1_1: (1, 1); case .r4_5: (4, 5); case .r3_4: (3, 4); case .r4_3: (4, 3); case .r21_9: (47, 20); case .original: (0, 0) } }
    public var label: String { self == .original ? "" : self == .r21_9 ? "2.35:1" : "\(size.w):\(size.h)" }
}

public struct ExportOpts: Equatable, Sendable {
    public var short = 1080, fps = 30, quality = 1, format = "mp4"
    public init(short: Int = 1080, fps: Int = 30, quality: Int = 1, format: String = "mp4") { self.short = short; self.fps = fps; self.quality = quality; self.format = format }
    var json: JSONDict { ["short": short, "fps": fps, "q": quality, "format": format] }
    static func of(_ a: Any?) -> ExportOpts { guard let j = a as? JSONDict else { return .init() }; return .init(short: j.int("short", 1080), fps: j.int("fps", 30), quality: j.int("q", 1), format: j.str("format", "mp4")) }
}

/// Vaqt chizig‘idagi joylashgan klip; overlapUs — keyingi klip bilan o‘tish davomida ustma-ust vaqt.
public struct Seg: Equatable, Sendable { public let index: Int, clip: Clip, startUs: Us, endUs: Us, overlapUs: Us }

public struct Project: Equatable, Identifiable, Sendable {
    public var id = newId(), name: String
    public var created: Us, updated: Us
    public var ratio = Ratio.r9_16, bgBlur = true, bgColor = Int32(bitPattern: 0xFF00_0000)
    public var clips: [Clip] = [], layers: [Layer] = [], audios: [AudioTrack] = []
    public var duck = true, coverUs: Us = -1, fps = 30, recipe = "", export = ExportOpts()

    public init(name: String, clips: [Clip] = []) { self.name = name; self.clips = clips; created = Us(Date().timeIntervalSince1970 * 1000); updated = created }

    public func transAt(_ i: Int) -> Us {
        guard i >= 0, i < clips.count - 1, clips[i].transition != "none" else { return 0 }
        let v = min(clips[i].transUs, min(clips[i].durUs, clips[i + 1].durUs) / 2 + 2); return v < 66_000 ? 0 : v
    }
    public var segs: [Seg] {
        var t: Us = 0, r: [Seg] = []; r.reserveCapacity(clips.count)
        for (i, c) in clips.enumerated() { let o = transAt(i), d = c.durUs; r.append(Seg(index: i, clip: c, startUs: t, endUs: t + d, overlapUs: o)); t += d - o }
        return r
    }
    public var totalUs: Us { segs.last?.endUs ?? 0 }
    /// Shablon ko‘rinishi bor: kadr shader bilan chiziladi
    public var gl: Bool { clips.contains { !$0.tpl.isEmpty || $0.ramp != "none" || $0.filter.hasPrefix("k_") || $0.effect.hasPrefix("k_") || $0.motion.hasPrefix("k_") || $0.transition.hasPrefix("k_") } || layers.contains { $0.kind == .bezak || !$0.kst.isEmpty } }
    public func start(_ l: Layer) -> Us { l.pin ? 0 : l.startUs }
    public func end(_ l: Layer) -> Us { l.pin ? totalUs : l.endUs }
    public var aspect: Double { ratio != .original ? Double(ratio.size.w) / Double(ratio.size.h) : min(2.6, max(0.4, clips.first?.aspect ?? 9 / 16)) }
    public func size(_ short: Int) -> (w: Int, h: Int) { let a = aspect, e = { (v: Double) in max(2, Int(v / 2) * 2) }; return a >= 1 ? (e(Double(short) * a), e(Double(short))) : (e(Double(short)), e(Double(short) / a)) }
    public func frames(_ fps: Int) -> Int { frame(totalUs, fps) }
    public var files: Set<String> { Set((clips.map(\.path) + clips.map(\.origPath) + layers.map(\.path) + audios.map(\.path)).filter { !$0.isEmpty }) }

    public var json: JSONDict {
        ["schemaVersion": schemaVersion, "id": id, "name": name, "created": created, "updated": updated, "format": ratio.rawValue, "fps": fps, "bgBlur": bgBlur, "bgColor": bgColor, "duck": duck, "coverUs": coverUs,
         "sources": files.sorted(), "recipe": recipe, "export": export.json, "clips": clips.map(\.json), "layers": layers.map(\.json), "audios": audios.map(\.json)]
    }
    public static func of(_ j: JSONDict) throws -> Project {
        guard j.int("schemaVersion", 1) <= schemaVersion else { throw CoreError.newerSchema }
        var p = Project(name: j.str("name")); p.id = j.str("id", newId()); p.created = j.us("created"); p.updated = j.us("updated"); p.ratio = Ratio(rawValue: j.str("format")) ?? .r9_16; p.fps = j.int("fps", 30); p.bgBlur = j.bool("bgBlur", true)
        p.bgColor = Int32(truncatingIfNeeded: j.us("bgColor", Us(Int32(bitPattern: 0xFF00_0000)))); p.duck = j.bool("duck", true); p.coverUs = j.us("coverUs", -1); p.recipe = j.str("recipe"); p.export = .of(j["export"])
        p.clips = j.list("clips").map(Clip.of); p.layers = j.list("layers").map(Layer.of); p.audios = j.list("audios").map(AudioTrack.of); return p
    }
    public func data() throws -> Data { try JSONSerialization.data(withJSONObject: json) }
    public static func of(_ d: Data) throws -> Project { guard let j = try JSONSerialization.jsonObject(with: d) as? JSONDict else { throw CoreError.damaged }; return try of(j) }
}

public enum CoreError: Error { case newerSchema, damaged, tooShort(needUs: Us), shortage(needUs: Us, possibleUs: Us) }

public func frame(_ us: Us, _ fps: Int) -> Int { Int((Double(us) * Double(fps) / 1e6).rounded()) }
public func frameUs(_ f: Int, _ fps: Int = 30) -> Us { Us((Double(f) * 1e6 / Double(fps)).rounded()) }

public func fmtTime(_ us: Us, tenths: Bool = false) -> String {
    let t = max(0, us) / 100_000, s = Int(t / 10)
    let b = s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String(format: "%02d:%02d", s / 60, s % 60)
    return tenths ? "\(b).\(t % 10)" : b
}
