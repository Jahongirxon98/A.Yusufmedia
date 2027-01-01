import Foundation

public struct Named: Identifiable, Sendable { public let id: String, name: Tx; init(_ id: String, _ uz: String, _ ru: String) { self.id = id; name = Tx(uz, ru) } }
public struct FilterPreset: Identifiable, Sendable {
    public let id: String, name: Tx, mix: [Double], b: Double, c: Double, s: Double
    static let ident: [Double] = [1, 0, 0, 0, 1, 0, 0, 0, 1]
    init(_ id: String, _ uz: String, _ ru: String, _ mix: [Double] = ident, b: Double = 0, c: Double = 1, s: Double = 1) { self.id = id; name = Tx(uz, ru); self.mix = mix; self.b = b; self.c = c; self.s = s }
}

public enum Looks {
    private static func named(_ l: [Kesma.Opt]) -> [Named] { l.map { Named($0.id, $0.title.uz, $0.title.ru) } }
    public static var filters: [FilterPreset] { ownFilters + Kesma.filterNames.map { FilterPreset($0.id, $0.title.uz, $0.title.ru) } }
    public static var effects: [Named] { ownEffects + named(Kesma.cfx) }
    public static var motions: [Named] { ownMotions + named(Kesma.kb) }
    public static var transitions: [Named] { ownTransitions + named(Kesma.tr) }
    public static var textAnimsK: [Named] { named(Kesma.anim) }
    static let mono = [0.3, 0.59, 0.11, 0.3, 0.59, 0.11, 0.3, 0.59, 0.11]
    static let ownFilters = [FilterPreset("none", "Asl", "Оригинал"), .init("warm", "Iliq", "Тёплый", [1.1, 0, 0, 0, 1.02, 0, 0, 0, 0.85], s: 1.1), .init("cool", "Sovuq", "Холодный", [0.9, 0, 0, 0, 1, 0, 0, 0, 1.12]),
        .init("cine", "Kino", "Кино", [1.08, 0, 0, 0, 1, 0.02, 0, 0.04, 0.98], c: 1.15, s: 0.88), .init("retro", "Retro", "Ретро", [0.75, 0.25, 0.05, 0.15, 0.8, 0.05, 0.1, 0.2, 0.6], b: 0.03, c: 0.92, s: 0.85), .init("mono", "Qora-oq", "Ч/б", mono),
        .init("vivid", "Yorqin", "Яркий", c: 1.1, s: 1.4), .init("gold", "Oltin", "Золото", [1.15, 0, 0, 0, 1.05, 0, 0, 0, 0.8], s: 1.1), .init("noir", "Nuar", "Нуар", mono, b: -0.03, c: 1.4), .init("sepia", "Sepiya", "Сепия", [0.39, 0.77, 0.19, 0.35, 0.69, 0.17, 0.27, 0.53, 0.13]),
        .init("fade", "So‘lg‘in", "Выцвет", b: 0.06, c: 0.8, s: 0.75), .init("drama", "Drama", "Драма", b: -0.03, c: 1.35, s: 0.75), .init("pink", "Pushti", "Розовый", [1.08, 0, 0, 0, 0.95, 0, 0, 0, 1.05], s: 1.05), .init("forest", "Yashil", "Лес", [0.92, 0, 0, 0, 1.08, 0, 0, 0, 0.92], s: 1.1),
        .init("night", "Tun", "Ночь", [0.8, 0, 0, 0, 0.9, 0, 0, 0, 1.2], b: -0.05, c: 1.1), .init("pastel", "Pastel", "Пастель", b: 0.08, c: 0.85, s: 0.6), .init("sunset", "Shafaq", "Закат", [1.12, 0.05, 0, 0, 0.95, 0, 0.05, 0, 0.95], c: 1.05, s: 1.2)]
    static let ownEffects = [Named("none", "Yo‘q", "Нет"), Named("blur", "Xira", "Размытие"), Named("bars", "Kino polosa", "Кинополосы"), Named("grain", "Donador", "Зерно"), Named("vhs", "VHS", "VHS"), Named("negate", "Negativ", "Негатив"), Named("shake", "Silkinish", "Тряска"), Named("glow", "Porlash", "Свечение"), Named("mirror", "Oyna", "Зеркало"), Named("strobe", "Miltillash", "Мерцание")]
    static let ownMotions = [Named("none", "Yo‘q", "Нет"), Named("zoom_in", "Yaqinlashish", "Приближение"), Named("zoom_out", "Uzoqlashish", "Отдаление"), Named("pan", "Yonga siljish", "Панорама"), Named("pulse", "Puls", "Пульс"), Named("punch", "Zarb", "Удар")]
    static let ownTransitions = [Named("none", "Oddiy kesim", "Склейка"), Named("fade", "Mayin", "Плавный"), Named("fadewhite", "Chaqnash", "Вспышка"), Named("fadeblack", "Qorong‘idan", "Из чёрного"), Named("vertopen", "Parda", "Занавес"), Named("circleopen", "Doira", "Круг"), Named("wipeup", "Pastdan", "Снизу"), Named("blinds", "Jalyuzi", "Жалюзи"),
        Named("dissolve", "Erish", "Растворение"), Named("slideleft", "Siljish ←", "Сдвиг ←"), Named("slideright", "Siljish →", "Сдвиг →"), Named("slideup", "Siljish ↑", "Сдвиг ↑"), Named("slidedown", "Siljish ↓", "Сдвиг ↓"), Named("wipeleft", "Surish ←", "Шторка ←"), Named("wiperight", "Surish →", "Шторка →"), Named("smoothleft", "Silliq ←", "Мягкий ←"), Named("smoothright", "Silliq →", "Мягкий →"),
        Named("circleclose", "Doira yopilish", "Круг внутрь"), Named("radial", "Radial", "Радиальный"), Named("zoomin", "Kattalashish", "Наезд"), Named("pixelize", "Piksel", "Пиксели"), Named("hblur", "Xira o‘tish", "Размытие"), Named("diagtl", "Diagonal", "Диагональ"), Named("squeezev", "Siqilish", "Сжатие"), Named("rectcrop", "To‘rtburchak", "Прямоугольник")]
    public static let voiceFx = [Named("none", "Yo‘q", "Нет"), Named("robot", "Robot", "Робот"), Named("chipmunk", "Multfilm", "Мульт"), Named("deep", "Yo‘g‘on", "Низкий"), Named("monster", "Maxluq", "Монстр"), Named("echo", "Aks-sado", "Эхо"), Named("hall", "Zal", "Зал"), Named("phone", "Telefon", "Телефон"), Named("radio", "Radio", "Радио"), Named("megaphone", "Megafon", "Мегафон"), Named("underwater", "Suv ostida", "Под водой")]
    public static let masks = [Named("none", "Yo‘q", "Нет"), Named("circle", "Doira", "Круг"), Named("rounded", "Yumaloq", "Скруглённый"), Named("heart", "Yurak", "Сердце"), Named("star", "Yulduz", "Звезда"), Named("diamond", "Romb", "Ромб")]
    public static let blends = [Named("normal", "Oddiy", "Обычный"), Named("screen", "Ekran", "Экран"), Named("multiply", "Ko‘paytirish", "Умножение"), Named("addition", "Qo‘shish", "Сложение"), Named("lighten", "Yoritish", "Светлее"), Named("darken", "Qoraytirish", "Темнее"), Named("overlay", "Ustma-ust", "Перекрытие"), Named("softlight", "Yumshoq nur", "Мягкий свет"), Named("difference", "Farq", "Разница")]
    public static let layerIn = [Named("none", "Yo‘q", "Нет"), Named("fade", "Paydo bo‘lish", "Появление"), Named("pop", "Sakrab chiqish", "Прыжок"), Named("slideup", "Pastdan", "Снизу"), Named("slideright", "Chapdan", "Слева")]
    public static let layerOut = [Named("none", "Yo‘q", "Нет"), Named("fade", "Yo‘qolish", "Исчезание"), Named("pop", "Kichrayib", "Сжатие"), Named("slidedown", "Pastga", "Вниз"), Named("slideleft", "Chapga", "Влево")]
    public static let textAnims = [Named("none", "Yo‘q", "Нет"), Named("typewriter", "Yozuv mashinkasi", "Печать"), Named("karaoke", "Karaoke", "Караоке")]

    public static func filter(_ id: String) -> FilterPreset { ownFilters.first { $0.id == id } ?? ownFilters[0] }
    /// 3×3 aralashtirish, yorug‘lik, kontrast, to‘yinganlik: Android bilan bir xil hisob.
    public static func combine(_ c: Clip) -> (mix: [Double], b: Double, c: Double, s: Double) {
        let f = filter(c.filter), a = min(1, max(0, c.filterAmount)); var x = (0..<9).map { FilterPreset.ident[$0] + (f.mix[$0] - FilterPreset.ident[$0]) * a }; let w = c.adjust.warmth * 0.12
        if w != 0 { for i in 0..<3 { x[i] *= 1 + w; x[i + 6] *= 1 - w } }
        return (x, c.adjust.brightness + f.b * a, c.adjust.contrast * (1 + (f.c - 1) * a), c.adjust.saturation * (1 + (f.s - 1) * a))
    }
    /// Harakat: masshtab va gorizontal siljish (0…1). p — klipdagi ulush, t — soniya.
    public static func motion(_ id: String, p: Double, t: Double) -> (z: Double, x: Double) {
        switch id {
        case "zoom_in": return (1 + 0.2 * p, 0.5)
        case "zoom_out": return (1.2 - 0.2 * p, 0.5)
        case "pan": return (1.18, p)
        case "pulse": return (1.04 + 0.04 * sin(2 * .pi * t), 0.5)
        case "punch": let k = 1 - min(1, max(0, t / 0.28)); return (1 + 0.22 * k * k, 0.5)
        default: return (1, 0.5)
        }
    }
    public static func popCurve(_ p: Double) -> Double { 1 - pow(1 - p, 3) * 0.5 + 0.12 * sin(p * .pi) }
    public struct Anim: Sendable { public var s = 1.0, o = 1.0, dx = 0.0, dy = 0.0 }
    public static func anim(_ l: Layer, t: Us, dur: Us) -> Anim {
        let x = Double(t) / 1e6, r = Double(dur - t) / 1e6, f = max(0.001, min(0.4, Double(dur) / 2e6)); func k(_ v: Double) -> Double { min(1, max(0, v)) }; let a = k(x / f), b = k(r / f); var z = Anim()
        switch l.animIn { case "fade": z.o *= a; case "pop": z.s *= popCurve(k(x / 0.35)); case "slideup": z.dy += 0.12 * (1 - a); z.o *= a; case "slideright": z.dx -= 0.2 * (1 - a); z.o *= a; default: break }
        switch l.animOut { case "fade": z.o *= b; case "pop": z.s *= popCurve(k(r / 0.35)); case "slidedown": z.dy += 0.12 * (1 - b); z.o *= b; case "slideleft": z.dx -= 0.2 * (1 - b); z.o *= b; default: break }
        return z
    }
    public static func reveal(_ l: Layer, t: Us, dur: Us) -> Int { let n = l.text.count, d = max(1, min(Double(dur) * 0.8, 70_000 * Double(n) + 200_000)); return min(n, max(0, Int((Double(t) / d * Double(n)).rounded(.up)))) }
}

public struct Style: Identifiable, Sendable {
    public let id: Int, name: Tx; let color: UInt32, bg: UInt32?, outline: UInt32?, shadow: Bool, font: Int, bold: Bool, italic: Bool, caps: Bool
    init(_ id: Int, _ uz: String, _ ru: String, _ color: UInt32, bg: UInt32? = nil, outline: UInt32? = nil, shadow: Bool = false, font: Int = 0, bold: Bool = true, italic: Bool = false, caps: Bool = false) { self.id = id; name = Tx(uz, ru); self.color = color; self.bg = bg; self.outline = outline; self.shadow = shadow; self.font = font; self.bold = bold; self.italic = italic; self.caps = caps }
    public static let all = [Style(0, "Klassik", "Классика", 0xFFFFFFFF, outline: 0xFF000000), Style(1, "Soya", "Тень", 0xFFFFFFFF, shadow: true), Style(2, "Sariq", "Жёлтый", 0xFFFFD60A, outline: 0xFF000000, shadow: true, font: 1, bold: false), Style(3, "Qora quti", "Чёрный бокс", 0xFFFFFFFF, bg: 0xE6000000), Style(4, "Oq quti", "Белый бокс", 0xFF111111, bg: 0xF2FFFFFF),
        Style(5, "Qizil", "Красный", 0xFFFFFFFF, bg: 0xFFFF3B30, font: 1, bold: false), Style(6, "Neon", "Неон", 0xFF00FFD0, outline: 0xFF5E00FF, shadow: true, font: 2), Style(7, "Pushti", "Розовый", 0xFFFF2D92, outline: 0xFFFFFFFF, font: 1, bold: false), Style(8, "Yozma", "Рукопись", 0xFFFFFFFF, shadow: true, font: 5), Style(9, "Kino", "Кино", 0xFFFFE8A3, shadow: true, font: 3, bold: false, italic: true),
        Style(10, "Ko‘k quti", "Синий бокс", 0xFFFFFFFF, bg: 0xFF0A84FF), Style(11, "Yashil", "Зелёный", 0xFF34C759, outline: 0xFF000000, font: 1, bold: false), Style(12, "Sport", "Спорт", 0xFFFFFFFF, outline: 0xFFFF3B30, font: 9, bold: false, caps: true), Style(13, "Mem", "Мем", 0xFFFFFFFF, outline: 0xFF000000, font: 2, caps: true), Style(14, "Nafis", "Изящный", 0xFFFFFFFF, shadow: true, font: 10, bold: false)]
    public func apply(_ l: Layer) -> Layer { var r = l; r.color = Int32(bitPattern: color); r.bgOn = bg != nil; r.bgColor = Int32(bitPattern: bg ?? 0xCC000000); r.outline = outline != nil; r.outlineColor = Int32(bitPattern: outline ?? 0xFF000000); r.shadow = shadow; r.font = font; r.bold = bold; r.italic = italic; r.caps = caps; return r }
    public static func title(_ l: Layer, _ id: String) -> Layer { var r = l; r.outline = false
        switch id { case "italic_serif": r.font = 3; r.italic = true; r.bold = false; r.shadow = true; case "uppercase": r.font = 2; r.caps = true; r.shadow = true; case "box": r.bgOn = true; r.bgColor = Int32(bitPattern: 0xF2FFFFFF); r.color = Int32(bitPattern: 0xFF111111); default: r.font = 1; r.bold = false; r.shadow = true }; return r }
}

public struct Meme: Identifiable, Sendable {
    public let id: String, name: Tx, durUs: Us, sfx: String, scale: Double, hw: Double, caption: Tx
    init(_ id: String, _ uz: String, _ ru: String, _ d: Us, _ sfx: String, _ scale: Double = 1.2, _ hw: Double = 1, _ cu: String = "", _ cr: String = "") { self.id = id; name = Tx(uz, ru); durUs = d * 1000; self.sfx = sfx; self.scale = scale; self.hw = hw; caption = Tx(cu, cr) }
    public static let all = [Meme("boom", "Portlash", "Взрыв", 1500, "boom", 1.8, 1, "BOOM!", "БУМ!"), Meme("later", "Vaqt o‘tib…", "Спустя время…", 2200, "suspense", 2, 0.6, "3 soat o‘tib…", "3 часа спустя…"), Meme("wrong", "Xato!", "Неверно!", 1400, "buzzer", 1.3, 0.6, "XATO!", "НЕТ!"), Meme("right", "To‘g‘ri!", "Верно!", 1600, "correct", 1.3, 0.6, "TO‘G‘RI!", "ВЕРНО!"),
        Meme("laugh", "Kulgi yomg‘iri", "Дождь смеха", 2600, "boing", 2, 1.6, "😂", "😂"), Meme("money", "Pul yomg‘iri", "Дождь денег", 2600, "cash", 2, 1.6, "💸", "💸"), Meme("love", "Yurakchalar", "Сердечки", 2600, "ding", 2, 1.6, "❤️", "❤️"), Meme("confetti", "Konfetti", "Конфетти", 2600, "tada", 2, 1.6), Meme("focus", "Shok chiziqlar", "Шок-линии", 1500, "hit", 2.1, 1.7777),
        Meme("ring", "Mana bu!", "Смотри сюда!", 2000, "pop", 1, 1, "Mana!", "Вот!"), Meme("load", "Yuklanmoqda…", "Загрузка…", 2600, "typing", 1.3, 0.55, "Miya yuklanmoqda…", "Мозг загружается…"), Meme("chat", "Xabar", "Сообщение", 2200, "message", 1.4, 0.45, "Nima?! 😳", "Что?! 😳"), Meme("count", "3-2-1", "3-2-1", 3000, "count", 1.1), Meme("pulse", "Yurak urishi", "Пульс", 2400, "heart", 1.8, 0.4),
        Meme("quest", "Savollar", "Вопросы", 2200, "boing", 1.6, 1, "❓", "❓"), Meme("cont", "Davomi bor…", "Продолжение…", 2400, "scratch", 1.6, 0.3, "Davomi bor", "Продолжение следует"), Meme("sub", "Obuna bo‘ling", "Подпишись", 2600, "ding", 1.3, 0.32, "Obuna bo‘ling", "Подпишись"), Meme("rec", "REC ramka", "Рамка REC", 4000, "beep", 2, 1.7777), Meme("glitch", "Glitch matn", "Глитч-текст", 1800, "glitch", 1.7, 0.4, "ERROR 404", "ОШИБКА 404"), Meme("skull", "Tamom", "Конец", 1800, "sad", 1.2, 1, "💀", "💀")]
    public static func find(_ id: String) -> Meme { all.first { $0.id == id } ?? all[0] }
    public static func split(_ l: Layer) -> (id: String, caption: String) { let p = l.text.split(separator: "|", maxSplits: 1, omittingEmptySubsequences: false).map(String.init); return (p.first ?? "", p.count > 1 ? p[1] : "") }
    public func layer(at t: Us, russian: Bool) -> Layer { var l = Layer(.meme, text: "\(id)|\(caption.text(russian))", start: t, end: t + durUs); l.scale = scale; l.outline = false; l.animOut = "fade"; l.cy = ["cont": 0.8, "sub": 0.78, "chat": 0.3][id] ?? 0.5; return l }
}
