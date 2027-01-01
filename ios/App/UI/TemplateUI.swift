import AYCore
import ImageIO
import CoreImage
import SwiftUI
import UIKit

/// Shablonning harakatlanuvchi namunasi (animatsiyali webp).
struct TemplateAnim: UIViewRepresentable {
    let id: String
    final class V: UIImageView {
        var id = ""
        override var intrinsicContentSize: CGSize { CGSize(width: UIView.noIntrinsicMetric, height: UIView.noIntrinsicMetric) }
    }
    private static let cache: NSCache<NSString, UIImage> = { let c = NSCache<NSString, UIImage>(); c.countLimit = 24; return c }()
    func makeUIView(context: Context) -> V {
        let v = V()
        v.contentMode = .scaleAspectFill
        v.clipsToBounds = true
        v.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        v.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        return v
    }
    func updateUIView(_ v: V, context: Context) {
        guard v.id != id else { return }
        v.id = id
        v.image = nil
        if let i = Self.cache.object(forKey: id as NSString) { v.image = i; return }
        let id = id
        DispatchQueue.global(qos: .userInitiated).async {
            guard let s = CGImageSourceCreateWithURL(Library.url("kesma/anim/\(id).webp") as CFURL, nil) else { return }
            // Xotira uchun har ikkinchi kadr yetadi
            let n = CGImageSourceGetCount(s), f = stride(from: 0, to: n, by: 2).compactMap { CGImageSourceCreateImageAtIndex(s, $0, [kCGImageSourceShouldCacheImmediately: true] as CFDictionary).map { UIImage(cgImage: $0) } }
            guard let i = UIImage.animatedImage(with: f, duration: Double(f.count) * 0.2) else { return }
            DispatchQueue.main.async { Self.cache.setObject(i, forKey: id as NSString); if v.id == id { v.image = i } }
        }
    }
    func sizeThatFits(_ p: ProposedViewSize, uiView: V, context: Context) -> CGSize? { p.replacingUnspecifiedDimensions(by: CGSize(width: 90, height: 160)) }
}

/// Tanlangan tartib raqami.
struct OrderBadge: View {
    let n: Int
    var body: some View { T("\(n)", 14, .black, bold: true).frame(width: 28, height: 28).background(.white, in: Circle()) }
}

/// Ixcham ro‘yxat: bir qatorda uchta, kartaning o‘zi bosiladi.
struct TemplatesTab: View {
    let use: ([Recipe]) -> Void
    @State private var cat = ""
    @State private var show: Recipe?
    @State private var multi = false
    @State private var picked: [String] = []
    private var list: [Recipe] { Library.shared.templates.filter { cat.isEmpty || $0.category == cat } }
    private func pick(_ r: Recipe) { if let i = picked.firstIndex(of: r.id) { picked.remove(at: i) } else if picked.count < Kesma.maxPick { picked.append(r.id) } }
    var body: some View {
        VStack(spacing: 0) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    Chip(multi ? tr("Bir nechta: yoniq", "Несколько: вкл.") : tr("Bir nechta tanlash", "Выбрать несколько"), multi) { multi.toggle(); picked = [] }
                    ForEach([("", tr("Hammasi", "Все"))] + Library.shared.categories.map { ($0.id, $0.title.s) }, id: \.0) { c in Chip(c.1, cat == c.0) { cat = c.0 } }
                }
                .padding(.horizontal, 14)
            }
            .padding(.vertical, 8)
            ScrollView {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 16) { ForEach(list) { card($0) } }.padding(.horizontal, 14).padding(.bottom, 20)
            }
            if multi {
                HStack(spacing: 10) {
                    T(picked.isEmpty ? tr("Shablonlarni ketma-ket bosing", "Нажимайте шаблоны по очереди") : tr("\(picked.count) ta shablon tanlandi", "Выбрано шаблонов: \(picked.count)"), 14, C.dim).frame(maxWidth: .infinity, alignment: .leading)
                    Primary(tr("Davom etish", "Продолжить"), enabled: !picked.isEmpty) { use(picked.compactMap { Library.shared.template($0) }) }.frame(width: 170)
                }
                .padding(.horizontal, 16).padding(.vertical, 8).background(C.panel)
            }
        }
        .fullScreenCover(item: $show) { r in TemplatePreview(r: r) { show = nil; use([r]) } }
    }
    private func card(_ r: Recipe) -> some View {
        let n = picked.firstIndex(of: r.id)
        return VStack(alignment: .leading, spacing: 0) {
            Color.clear.aspectRatio(9 / 16, contentMode: .fit).overlay { TemplateAnim(id: r.id) }.background(C.card2).clipShape(RoundedRectangle(cornerRadius: 14))
                .overlay { if n != nil { RoundedRectangle(cornerRadius: 14).stroke(.white, lineWidth: 3) } }
                .overlay(alignment: .topTrailing) { if let n { OrderBadge(n: n + 1).padding(7) } }
            T(r.title.s, 14, bold: true, lines: 1).padding(.top, 7)
            T(tr("\(r.durUs / second) soniya", "\(r.durUs / second) секунд"), 12, C.dim, lines: 1)
        }
        .contentShape(Rectangle())
        .onTapGesture { if multi { pick(r) } else { use([r]) } }
        .onLongPressGesture { if !multi { show = r } }
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
    }
}

/// Kattaroq namuna: kartani bosib turganda ochiladi.
struct TemplatePreview: View {
    let r: Recipe
    let use: () -> Void
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(spacing: 10) {
            HStack { T(r.title.s, 18, bold: true, lines: 1); Spacer(); IconBtn("xmark", tr("Yopish", "Закрыть")) { dismiss() } }.padding(.leading, 18).padding(.trailing, 6)
            Color.clear.aspectRatio(9 / 16, contentMode: .fit).overlay { TemplateAnim(id: r.id) }.clipShape(RoundedRectangle(cornerRadius: 16)).frame(maxHeight: .infinity)
            T(r.kesma ? tr("\(r.durUs / second) soniya. Bitta video ham, bir nechta ham bo‘ladi.", "\(r.durUs / second) секунд. Подойдёт и одно видео, и несколько.") : tr("\(r.durUs / second) soniya. Tavsiya: \(r.assets) ta fayl.", "\(r.durUs / second) секунд. Рекомендуем файлов: \(r.assets)."), 12, C.dim).multilineTextAlignment(.center).padding(.horizontal, 20)
            Primary(tr("Ishlatish", "Использовать")) { use() }.padding(.horizontal, 16).padding(.bottom, 10)
        }
        .background(C.bg.ignoresSafeArea())
    }
}

/// Tahrirlashdagi shablonlar qatori: har biri odamning o‘z kadri ustida ko‘rinadi, bosilganda rolik qayta yig‘iladi.
struct TemplatePanel: View {
    @ObservedObject var m: EditorModel
    let captions: () -> Void
    @State private var multi = false
    @State private var cat = ""
    @State private var cap = true
    @State private var frame: CGImage?
    @State private var shots: [String: UIImage] = [:]
    private var now: Kesma.Pick? { Kesma.Pick.of(m.p.recipe) }
    private var ids: [String] { now?.ids ?? [] }

    private func build(_ k: Kesma.Pick) { m.applyTemplate(k) }
    private func tap(_ id: String) {
        let own = now?.own ?? [:], seed = now?.seed ?? 0
        if !multi { build(.init([id], captions: cap, own: own)) }
        else if ids.contains(id) { if ids.count > 1 { build(.init(ids.filter { $0 != id }, seed: seed, captions: cap, own: own)) } }
        else if ids.count >= Kesma.maxPick { m.busy.say(tr("Ko‘pi bilan \(Kesma.maxPick) ta shablon", "Не больше \(Kesma.maxPick) шаблонов")) }
        else { build(.init(ids + [id], seed: seed, captions: cap, own: own)) }
    }
    var body: some View {
        VStack(spacing: 8) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    Chip(cap ? tr("Yozuv yoniq", "Текст включён") : tr("Yozuv o‘chiq", "Текст выключен"), cap) { cap.toggle(); if var k = now { k.captions = cap; build(k) } }
                    Chip(tr("Yozuvni almashtirish", "Изменить текст"), false) { if !cap, var k = now { cap = true; k.captions = true; build(k) }; captions() }
                    Chip(tr("Boshqacha", "Иначе"), false) { if var k = now { k.seed += 1; build(k) } else { m.busy.say(tr("Avval shablon tanlang", "Сначала выберите шаблон")) } }
                    Chip(tr("Bir nechta", "Несколько"), multi) { multi.toggle(); if !multi, ids.count > 1, var k = now { k.ids = [ids[0]]; build(k) } else if multi { m.busy.say(tr("Shablonlarni ketma-ket bosing", "Нажимайте шаблоны по очереди")) } }
                }
                .padding(.horizontal, 16)
            }
            Chips(items: [("", tr("Hammasi", "Все"))] + Library.shared.categories.map { ($0.id, $0.title.s) }, sel: cat) { cat = $0 }
            ScrollViewReader { sc in
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(alignment: .top, spacing: 10) { ForEach(Library.shared.templates.filter { cat.isEmpty || $0.category == cat }) { card($0).id($0.id) } }.padding(.horizontal, 16)
                }
                .frame(height: 176)
                .onAppear { if let f = ids.first { sc.scrollTo(f, anchor: .center) } }
            }
        }
        .onAppear { multi = ids.count > 1; cap = now?.captions ?? true }
        .task(id: m.p.clips.first?.path) {
            guard let c = m.p.clips.first else { return }
            frame = await Shots.frame(m.p.id, c)
        }
    }
    private func card(_ r: Recipe) -> some View {
        let n = ids.firstIndex(of: r.id), key = "\(r.id)\(cap)"
        return VStack(spacing: 5) {
            ZStack { C.card2; if let i = shots[key] { Image(uiImage: i).resizable().scaledToFill() } }.frame(width: 84, height: 136).clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay { if n != nil { RoundedRectangle(cornerRadius: 12).stroke(.white, lineWidth: 3) } }
                .overlay(alignment: .topTrailing) { if let n, ids.count > 1 { OrderBadge(n: n + 1).padding(6) } }
            T(r.title.s, 11, n != nil ? C.text : C.dim, bold: n != nil, lines: 2).multilineTextAlignment(.center)
        }
        .frame(width: 84).contentShape(Rectangle()).onTapGesture { tap(r.id) }
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
        .task(id: "\(key)\(frame == nil)") {
            guard shots[key] == nil, let frame, let t = Kesma.find(r.id) else { return }
            let c = cap
            if let i = await Shots.make(frame, t, captions: c) { shots[key] = UIImage(cgImage: i) }
        }
    }
}

/// Shablonning kichik rasmi: odamning o‘z kadri shu ko‘rinishda.
enum Shots {
    private static let queue = DispatchQueue(label: "uz.ramzfilm.namuna", qos: .userInitiated)
    static func frame(_ pid: String, _ c: Clip) async -> CGImage? {
        let u = Media.url(pid, c.path)
        if c.isPhoto { return Media.image(u, side: 480) }
        return await Thumbs.shared.frame(u, photo: false, at: c.srcDurUs / 3, side: 480)
    }
    static func make(_ f: CGImage, _ t: Kesma.Tpl, captions: Bool) async -> CGImage? {
        await withCheckedContinuation { k in queue.async { k.resume(returning: render(f, t, captions)) } }
    }
    static func render(_ f: CGImage, _ t: Kesma.Tpl, _ captions: Bool) -> CGImage? {
        var c = Clip(path: "x", srcDurUs: photoMaxUs, isPhoto: true)
        c.outUs = 10 * second; c.width = f.width; c.height = f.height; c.fill = true; c.tpl = t.look ? t.id : ""; c.filter = t.filters.first ?? "none"
        c.effect = t.cfx.first { !["none", "k_invert", "k_blurin"].contains($0) } ?? "none"
        var p = Project(name: "", clips: [c])
        for o in t.ov { var l = Layer(.bezak, text: o, end: 10 * second); l.beat = 0.5; p.layers.append(l) }
        if captions, let x = t.tx.first { var l = Kesma.text(x, 0, 10 * second, 0.5, Lang.shared.ru); l.textAnim = "none"; p.layers.append(l) }
        let s = CGSize(width: 168, height: 272), img = Painter(p).render(at: 2_400_000, size: s, frames: [c.id: CIImage(cgImage: f, options: [.colorSpace: NSNull()])])
        return Painter.context.createCGImage(img, from: CGRect(origin: .zero, size: s), format: .RGBA8, colorSpace: Painter.rgb)
    }
}

/// Rolikdagi hamma yozuv bitta ro‘yxatda: almashtirish, o‘chirish, o‘z yozuvini qo‘shish.
struct CaptionsPanel: View {
    @ObservedObject var m: EditorModel
    let add: () -> Void
    private var list: [Layer] { m.p.layers.filter { $0.kind == .text && !$0.sub }.sorted { $0.startUs < $1.startUs } }
    var body: some View {
        VStack(spacing: 8) {
            if list.isEmpty { Label2(tr("Bu rolikda yozuv yo‘q", "В этом ролике нет текста")) }
            ForEach(list) { l in
                HStack(spacing: 8) {
                    Button { m.player.pause(); m.player.seek(mid(l)) } label: { T(fmtTime(l.startUs, tenths: true), 12, C.dim).frame(width: 52, height: 44) }
                    TextField(tr("Matn kiriting", "Введите текст"), text: Binding(get: { l.text }, set: { s in
                        m.player.pause(); if !(l.startUs..<l.endUs).contains(m.player.t) { m.player.seek(mid(l)) }
                        m.live { p in if s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { if let i = p.layers.firstIndex(where: { $0.id == l.id }) { p.layers[i].text = s } } else { p = Kesma.caption(p, l.id, s) } }
                    }), axis: .vertical).lineLimit(1...2).font(.system(size: 15)).padding(.horizontal, 12).padding(.vertical, 10).background(C.card, in: RoundedRectangle(cornerRadius: 12)).foregroundStyle(C.text)
                    IconBtn("trash", tr("O‘chirish", "Удалить")) { m.live { $0 = Kesma.caption($0, l.id, "") } }
                }
                .padding(.horizontal, 12)
            }
            Ghost(tr("Yozuv qo‘shish", "Добавить текст"), icon: "plus", go: add).padding(.horizontal, 16)
        }
    }
    private func mid(_ l: Layer) -> Us { min(l.startUs + 700_000, l.endUs - 50_000) }
}

/// Ramka, qor, konfetti kabi bezaklar.
struct BezakPanel: View {
    let pick: (String) -> Void
    var body: some View {
        ScrollView {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
                ForEach(Kesma.ov) { o in
                    Button { pick(o.id) } label: {
                        VStack(spacing: 3) {
                            ZStack { Color(argb: 0xFF55595F); if let i = Self.shot(o.id) { Image(uiImage: i).resizable() } }.aspectRatio(0.75, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 12))
                            T(o.title.s, 11, C.dim, lines: 1)
                        }
                    }
                    .buttonStyle(Press())
                }
            }
            .padding(12)
        }
    }
    private static var cache: [String: UIImage] = [:]
    private static func shot(_ id: String) -> UIImage? {
        if let c = cache[id] { return c }
        var l = Layer(.bezak, text: id, end: 5 * second)
        l.beat = 0.5
        let i = Bezak.image(l, size: CGSize(width: 150, height: 200), t: 2_350_000, dur: 5 * second, abs: 2_350_000).map { UIImage(cgImage: $0) }
        cache[id] = i
        return i
    }
}

/// Shablon yozuvlari uslubi.
struct KstRow: View {
    let l: Layer, set: (String) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Kesma.styles) { s in
                    Button { set(s.id) } label: {
                        ZStack { Color(argb: 0xFF55595F); if let i = shot(s) { Image(uiImage: i).resizable() } }.frame(width: 112, height: 52).clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay { if l.kst == s.id { RoundedRectangle(cornerRadius: 12).stroke(.white, lineWidth: 2.5) } }
                    }
                    .buttonStyle(Press()).accessibilityLabel(s.title.s)
                }
            }
            .padding(.horizontal, 16)
        }
    }
    private func shot(_ s: Kesma.Opt) -> UIImage? {
        var x = Layer(.text, text: s.title.s, end: 9 * second)
        x.kst = s.id; x.color = l.color; x.scale = 0.34 / 0.065
        return Bezak.image(x, size: CGSize(width: 224, height: 104), t: 3 * second, dur: 9 * second, abs: 3 * second).map { UIImage(cgImage: $0) }
    }
}

/// Rang rejimi qo‘yilgan kichik rasm.
func tinted(_ u: URL, photo: Bool, at: Us, filter: String, side: CGFloat) async -> CGImage? {
    guard let g = await Thumbs.shared.frame(u, photo: photo, at: at, side: side) else { return nil }
    if filter == "none" { return g }
    let src = CIImage(cgImage: g, options: [.colorSpace: NSNull()])
    var c = Clip(path: "x", srcDurUs: photoMaxUs, isPhoto: true)
    c.filter = filter
    var i: CIImage
    if filter.hasPrefix("k_") {
        c.width = g.width; c.height = g.height; c.fill = true
        var p = Project(name: "", clips: [c])
        p.ratio = .original
        i = Painter(p).render(at: 0, size: CGSize(width: g.width, height: g.height), frames: [c.id: src])
    } else { i = Painter.color(src, ColorMath.matrix(c)) }
    return Painter.context.createCGImage(i, from: src.extent, format: .RGBA8, colorSpace: Painter.rgb)
}
