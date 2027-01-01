import AVFoundation
import AYCore
import SwiftUI
import UIKit

/// Interfeys tili. Almashganda ochiq loyiha va kursor joyida qoladi.
final class Lang: ObservableObject {
    static let shared = Lang()
    @Published var ru: Bool { didSet { UserDefaults.standard.set(ru, forKey: "ru") } }
    private init() {
        if let v = UserDefaults.standard.object(forKey: "ru") as? Bool { ru = v } else { ru = Locale.preferredLanguages.first?.hasPrefix("ru") ?? false }
    }
}

/// Har bir matn ikki tilda yonma-yon yoziladi.
func tr(_ uz: String, _ ru: String) -> String { Lang.shared.ru ? ru : uz }
extension Tx { var s: String { text(Lang.shared.ru) } }

struct AppError: LocalizedError {
    let message: String
    init(_ m: String) { message = m }
    var errorDescription: String? { message }
}

struct Track: Identifiable {
    let id: String, title: Tx, mood: String, bpm: Double, durUs: Us, file: String, rights: String
    var offUs: Us = 0
    /// Tempo ma’lum, shuning uchun urishlar aniq hisoblanadi.
    var beats: [Us] {
        let step = 60_000_000.0 / bpm
        var r: [Us] = [], i = 0.0
        while i * step < Double(durUs) { r.append(offUs + Us((i * step).rounded())); i += 1 }
        return r
    }
}

struct Sfx: Identifiable { let id: String, title: Tx, durUs: Us, file: String }
struct Hit: Identifiable { let id = UUID(); let name: String, artist: String, url: URL }
struct Chart { let hits: [Hit], loaded: Date, stale: Bool }

/// Ilova ichidagi kataloglar: shablon, musiqa, tovush, shrift.
final class Library {
    static let shared = Library()
    let base: Catalog, extra: Catalog, tracks: [Track], sfx: [Sfx]
    let templates: [Recipe], categories: [(id: String, title: Tx)]
    private(set) var fonts: [UIFontDescriptor?] = []

    static let moods: [(id: String, title: Tx)] = [("travel", Tx("Sayohat", "Поездки")), ("wedding", Tx("To‘y", "Той")), ("energy", Tx("Harakat", "Драйв")), ("family", Tx("Oila", "Семья")), ("blog", Tx("Blog", "Блог")), ("food", Tx("Taom", "Еда")), ("business", Tx("Biznes", "Бизнес")), ("sport", Tx("Sport", "Спорт")), ("cinema", Tx("Kino", "Кино")), ("meme", Tx("Kulgili", "Юмор"))]
    static let fontNames = [Tx("Oddiy", "Обычный"), Tx("Qalin", "Жирный"), Tx("Tor", "Узкий"), Tx("Serif", "Serif"), Tx("Mono", "Mono"), Tx("Yozma", "Рукопись"), Tx("Yumaloq", "Круглый"), Tx("Ingichka", "Тонкий"), Tx("Lobster", "Lobster"), Tx("Sport", "Спорт"), Tx("Qo‘lyozma", "Каллиграфия")]

    static func url(_ rel: String) -> URL { Bundle.main.bundleURL.appendingPathComponent("shared").appendingPathComponent(rel) }

    private init() {
        func catalog(_ n: String) -> Catalog {
            guard let d = try? Data(contentsOf: Library.url(n)), let c = try? Catalog(d) else { fatalError("Katalog yo‘q: \(n)") }
            return c
        }
        base = catalog("AYusuf_48_shablon.json")
        extra = catalog("AYusuf_qoshimcha.json")

        func rows(_ n: String, _ key: String) -> [[String: Any]] {
            guard let d = try? Data(contentsOf: Library.url(n)), let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else { return [] }
            return j[key] as? [[String: Any]] ?? []
        }
        func tx(_ j: [String: Any]) -> Tx {
            let t = j["title"] as? [String: String] ?? [:]
            return Tx(t["uz"] ?? "", t["ru"] ?? "")
        }
        // iOS ogg faylni ochmaydi, shuning uchun m4a nusxasi ishlatiladi
        func m4a(_ j: [String: Any]) -> String { "ios_" + ((j["file"] as? String ?? "") as NSString).deletingPathExtension + ".m4a" }
        func num(_ v: Any?) -> Double { (v as? NSNumber)?.doubleValue ?? 0 }

        let mine = rows("music/katalog.json", "tracks").map { j in
            Track(id: j["id"] as? String ?? "", title: tx(j), mood: j["mood"] as? String ?? "", bpm: num(j["bpm"]), durUs: Us(num(j["durationUs"])), file: m4a(j), rights: j["rights"] as? String ?? "")
        }
        // Kesma uslubidagi shablonlar va ularning musiqasi
        if let d = try? Data(contentsOf: Library.url("kesma/kesma.json")) { try? Kesma.load(d, recipes: extra.templates + base.templates, beats: Dictionary(mine.map { ($0.id, 60 / $0.bpm) }, uniquingKeysWith: { a, _ in a })) }
        tracks = mine + Kesma.music.map { m in
            var t = Track(id: m.id, title: Tx(m.title, m.title), mood: m.mood, bpm: 60 / m.beat, durUs: Us(m.dur * 1e6), file: "ios_music/\(m.id).m4a", rights: "CC0: \(m.by), \(m.src)")
            t.offUs = Us(m.off * 1e6)
            return t
        }
        templates = Kesma.recipes + extra.templates + base.templates
        categories = Array(Kesma.categories.prefix(1)) + extra.categories + Array(Kesma.categories.dropFirst()) + base.categories
        sfx = rows("sfx/katalog.json", "sfx").map { j in
            Sfx(id: j["id"] as? String ?? "", title: tx(j), durUs: Us(num(j["durationUs"])), file: m4a(j))
        }
        for n in ["", "black", "oswald", "playfair", "mono", "caveat", "comfortaa", "light", "lobster", "russo", "pacifico"] {
            if n.isEmpty { fonts.append(nil); continue }
            let u = Library.url("fonts/\(n).ttf")
            _ = CTFontManagerRegisterFontsForURL(u as CFURL, .process, nil)
            let d = CTFontManagerCreateFontDescriptorsFromURL(u as CFURL) as? [CTFontDescriptor]
            fonts.append(d?.first.map { $0 as UIFontDescriptor })
        }
    }

    /// Fayllarni tahlil qiladi: shablon eng yaxshi joylarni shundan tanlaydi.
    func media(_ pid: String, _ l: [Clip], _ on: @escaping (Double, String) -> Void) async -> [Kesma.Media] {
        for c in l where !c.isPhoto { let u = Media.url(pid, c.path), d = c.srcDurUs; Task.detached { _ = await Analyzer.shared.scores(u, d) } }
        var r: [Kesma.Media] = []
        for (i, c) in l.enumerated() {
            on(Double(i) / Double(l.count), tr("Eng yaxshi joylar tanlanmoqda \(i + 1)/\(l.count)", "Выбираем лучшие места \(i + 1)/\(l.count)"))
            r.append(Kesma.Media(c, c.isPhoto ? [] : await Analyzer.shared.scores(Media.url(pid, c.path), c.srcDurUs), c.isPhoto ? .init() : await Analyzer.shared.meta(Media.url(pid, c.path))))
        }
        return r
    }
    /// Bir yoki bir nechta shablondan rolik: musiqa va mem tovushlari bilan.
    func build(_ k: Kesma.Pick, media: [Kesma.Media], name: String, ratio: Ratio = .r9_16, keep: Project? = nil) -> Project? {
        let own = keep?.audios.first { !$0.auto && !$0.voice && $0.beats.count > 4 }
        var beat: Double?
        if let b = own?.beats, b.count > 4 { var v = Double(b[b.count - 1] - b[0]) / Double(b.count - 1) / 1e6; while v < 0.3 { v *= 2 }; while v > 0.9 { v /= 2 }; beat = v }
        guard var p = Kesma.build(media, k, name: name, ratio: ratio, russian: Lang.shared.ru, keep: keep, ownBeat: beat) else { return nil }
        let end = p.totalUs
        var au: [AudioTrack] = []
        if own == nil, let t = Kesma.find(k.ids[0]).flatMap({ track($0.music) }) {
            var a = audio(t)
            a.inUs = t.offUs
            a.outUs = min(a.srcDurUs, t.offUs + end)
            a.fadeOutUs = min(900_000, end / 5)
            a.auto = true
            au.append(a)
        }
        for l in p.layers where l.auto && l.kind == .meme { if var s = audio(sfx: Meme.find(Meme.split(l).id).sfx, at: l.startUs) { s.auto = true; au.append(s) } }
        p.audios = au + p.audios
        return p
    }

    func template(_ id: String) -> Recipe? { templates.first { $0.id == id } }
    func track(_ id: String) -> Track? { tracks.first { $0.id == id } }

    func audio(_ t: Track) -> AudioTrack {
        var a = AudioTrack(path: "lib:" + t.file, name: t.title.s, srcDurUs: t.durUs)
        a.fadeOutUs = second
        a.beats = t.beats
        return a
    }
    func audio(sfx id: String, at: Us) -> AudioTrack? {
        guard let s = sfx.first(where: { $0.id == id }) else { return nil }
        var a = AudioTrack(path: "lib:" + s.file, name: s.title.s, srcDurUs: s.durUs)
        a.startUs = max(0, at)
        a.volume = 0.8
        return a
    }

    /// Shablondan to‘liq loyiha: kliplar, sarlavha, musiqa, mem va o‘tish tovushlari.
    func build(_ r: Recipe, clips: [Clip], name: String, total: Us? = nil, start: ((Int, Us) -> Us)? = nil) throws -> Project {
        let m = track(r.music)
        let beats = r.beat ? (m?.beats ?? []) : []
        var p = try Montage.build(clips, r, name: name, total: total, beats: beats, russian: Lang.shared.ru, hasMusic: m != nil, start: start)
        let end = p.totalUs
        if let m {
            var a = audio(m)
            a.outUs = min(a.srcDurUs, end)
            a.fadeOutUs = min(1_200_000, end / 5)
            p.audios.append(a)
        }
        for k in r.memes {
            let at = min(max(0, Us(k.at * Double(end))), max(0, end - 500_000)), meme = Meme.find(k.id)
            var l = meme.layer(at: at, russian: Lang.shared.ru)
            l.endUs = min(end, l.endUs)
            p.layers.append(l)
            if let s = audio(sfx: meme.sfx, at: at) { p.audios.append(s) }
        }
        if !r.cutSfx.isEmpty {
            for s in p.segs.dropFirst() {
                if var a = audio(sfx: r.cutSfx, at: s.startUs - 180_000) { a.volume = 0.5; p.audios.append(a) }
            }
        }
        return p
    }

    /// Apple Music ochiq ro‘yxati: faqat nom, ijrochi va havola. Aloqa bo‘lmasa oxirgi saqlangani ko‘rsatiladi.
    func chart(_ region: String) async -> Chart? {
        let cache = Media.support.appendingPathComponent("trend_\(region).json")
        func parse(_ d: Data, _ at: Date, _ stale: Bool) -> Chart? {
            guard let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any], let f = j["feed"] as? [String: Any], let a = f["results"] as? [[String: Any]] else { return nil }
            let h = a.compactMap { x -> Hit? in
                guard let n = x["name"] as? String, let u = URL(string: x["url"] as? String ?? ""), u.scheme == "https" else { return nil }
                return Hit(name: n, artist: x["artistName"] as? String ?? "", url: u)
            }
            return Chart(hits: h, loaded: at, stale: stale)
        }
        let u = URL(string: "https://rss.marketingtools.apple.com/api/v2/\(region)/music/most-played/25/songs.json")!
        var q = URLRequest(url: u)
        q.timeoutInterval = 10
        if let (d, _) = try? await URLSession.shared.data(for: q), let c = parse(d, Date(), false) {
            try? d.write(to: cache)
            return c
        }
        guard let d = try? Data(contentsOf: cache) else { return nil }
        let at = (try? FileManager.default.attributesOfItem(atPath: cache.path)[.modificationDate] as? Date) ?? Date()
        return parse(d, at, true)
    }
}
