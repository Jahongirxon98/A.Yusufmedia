import AYCore
import SwiftUI

@MainActor
final class Shelf: ObservableObject {
    @Published private(set) var list: [Project]?
    func load() { Task { list = await Task.detached { Media.list() }.value } }
    func act(_ f: @escaping () async throws -> Void) { Task { try? await f(); load() } }
}

struct Home: View {
    @EnvironmentObject private var nav: Nav
    @ObservedObject private var lang = Lang.shared
    @StateObject private var shelf = Shelf()
    @StateObject private var busy = Busy()
    @State private var help = false

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                Image("Logo").resizable().scaledToFit().frame(width: 46, height: 46).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) { T("A.Yusuf Media", 19, bold: true, lines: 1).minimumScaleFactor(0.7); T(tr("Montaj ustaxonasi", "Мастерская монтажа"), 12, C.dim, lines: 1) }
                Spacer()
                HStack(spacing: 0) { langBtn("UZ", false); langBtn("RU", true) }.padding(3).background(C.card, in: Capsule())
                IconBtn("questionmark.circle", tr("Yordam", "Помощь")) { help = true }
            }
            .padding(.leading, 16).padding(.trailing, 6).padding(.vertical, 8)
            Group {
                switch nav.tab {
                case 1: TemplatesTab { r in nav.go(.tray(.template(r), newId(), [])) }
                case 2: Projects(shelf: shelf) { nav.go(.tray(.manual, newId(), [])) }
                default: main
                }
            }
            .frame(maxHeight: .infinity)
            HStack(spacing: 0) { tabBtn(0, "house.fill", tr("Asosiy", "Главная")); tabBtn(1, "square.grid.2x2.fill", tr("Shablonlar", "Шаблоны")); tabBtn(2, "folder.fill", tr("Loyihalar", "Проекты")) }
                .padding(.top, 6).background(C.panel.ignoresSafeArea(edges: .bottom))
        }
        .onAppear { shelf.load() }
        .sheet(isPresented: $help) { Help() }
        .busy(busy)
    }

    private func langBtn(_ s: String, _ ru: Bool) -> some View {
        Button { lang.ru = ru } label: { T(s, 13, lang.ru == ru ? .black : C.dim, bold: true).frame(width: 40, height: 34).background(lang.ru == ru ? Color.white : .clear, in: Capsule()) }.accessibilityLabel(ru ? "Русский" : "O‘zbekcha")
    }
    private func tabBtn(_ i: Int, _ ic: String, _ s: String) -> some View {
        Button { nav.tab = i } label: {
            VStack(spacing: 3) { Image(systemName: ic).font(.system(size: 20)); Text(s).font(.system(size: 11, weight: .semibold)) }.foregroundStyle(nav.tab == i ? Color.white : C.off).frame(maxWidth: .infinity, minHeight: 50)
        }
        .accessibilityAddTraits(nav.tab == i ? .isSelected : [])
    }

    private var main: some View {
        ScrollView {
            VStack(spacing: 10) {
                big("wand.and.stars", tr("Avtomontaj", "Автомонтаж"), tr("Foto va videolarni tanlang, tayyor rolikni ilova yig‘adi", "Выберите фото и видео, ролик соберётся сам"), true) { nav.go(.tray(.auto, newId(), [])) }
                big("scissors", tr("Qo‘lda montaj", "Ручной монтаж"), tr("Vaqt chizig‘ida o‘zingiz kesing, matn va musiqa qo‘shing", "Режьте сами, добавляйте текст и музыку"), false) { nav.go(.tray(.manual, newId(), [])) }
                if let l = shelf.list, l.isEmpty {
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 3) { T(tr("Birinchi martami?", "Впервые здесь?"), 16, bold: true); T(tr("Tayyor namuna loyihani oching, tugmalarni bosib ko‘ring", "Откройте готовый пример и попробуйте кнопки"), 13, C.dim) }
                        Spacer(minLength: 0)
                        Chip(tr("Namuna", "Пример"), true) { sample() }
                    }
                    .padding(16).background(C.card, in: RoundedRectangle(cornerRadius: 18)).padding(.top, 8)
                }
                if let l = shelf.list, !l.isEmpty {
                    HStack { T(tr("Oxirgi loyihalar", "Последние проекты"), 17, bold: true); Spacer(); if l.count > 4 { Button(tr("Hammasi", "Все")) { nav.tab = 2 }.font(.system(size: 14)).foregroundStyle(C.dim).frame(minHeight: 44) } }.padding(.top, 12)
                    ForEach(l.prefix(4)) { ProjectRow(p: $0, shelf: shelf) }
                }
            }
            .padding(16)
        }
    }
    private func big(_ ic: String, _ t: String, _ s: String, _ light: Bool, _ go: @escaping () -> Void) -> some View {
        Button(action: go) {
            HStack(spacing: 16) {
                Image(systemName: ic).font(.system(size: 25, weight: .semibold)).foregroundStyle(.white).frame(width: 54, height: 54).background(light ? Color.black : C.card2, in: RoundedRectangle(cornerRadius: 16))
                VStack(alignment: .leading, spacing: 3) { T(t, 20, light ? .black : C.text, bold: true); T(s, 13, light ? Color(argb: 0xFF33353A) : C.dim).multilineTextAlignment(.leading) }
                Spacer(minLength: 0)
            }
            .padding(20).frame(minHeight: 112)
            .background { if light { RoundedRectangle(cornerRadius: 22).fill(C.metal) } else { RoundedRectangle(cornerRadius: 22).fill(C.card).overlay(RoundedRectangle(cornerRadius: 22).stroke(C.line, lineWidth: 1)) } }
        }
        .buttonStyle(Press())
    }
    private func sample() {
        busy.run(tr("Namuna tayyorlanmoqda", "Готовим пример")) { _ in
            let p = try await Sample.project()
            await MainActor.run { nav.go(.editor(p)) }
        }
    }
}

/// Namuna suratlari ilova uchun chizilgan, huquqiy cheklov yo‘q.
enum Sample {
    static let count = 8
    static func path(_ i: Int) -> String { "lib:namuna/s\(i % count).jpg" }
    static func clips(_ n: Int, seed: Int = 0) -> [Clip] {
        (0..<n).map { i in
            var c = Clip(path: path(i + seed), srcDurUs: photoMaxUs, isPhoto: true, name: "\(i + 1)")
            c.outUs = 3 * second
            c.width = 1080
            c.height = 1920
            return c
        }
    }
    static func project() async throws -> Project {
        let L = Library.shared
        var p = try L.build(L.template("ay-01") ?? L.templates[0], clips: clips(5), name: tr("Namuna loyiha", "Пример проекта"))
        p.recipe = ""
        try Media.save(p)
        await Media.writeCover(p)
        return p
    }
}

struct ProjectRow: View {
    let p: Project
    @ObservedObject var shelf: Shelf
    @EnvironmentObject private var nav: Nav
    @State private var del = false
    @State private var ren = false
    @State private var name = ""
    @State private var img: UIImage?
    var body: some View {
        HStack(spacing: 0) {
            Button { nav.go(.editor(p)) } label: {
                HStack(spacing: 14) {
                    ZStack { C.card2; if let img { Image(uiImage: img).resizable().scaledToFill() } else { Image(systemName: "film").foregroundStyle(C.off) } }.frame(width: 58, height: 76).clipShape(RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 3) { T(p.name, 15, bold: true, lines: 2).multilineTextAlignment(.leading); T("\(fmtTime(p.totalUs)) · \(p.ratio.label)", 13, C.dim); T(dateText(Date(timeIntervalSince1970: Double(p.updated) / 1000)), 12, C.off) }
                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(Press())
            Menu {
                Button(tr("Nomini o‘zgartirish", "Переименовать"), systemImage: "pencil") { name = p.name; ren = true }
                Button(tr("Nusxa olish", "Дублировать"), systemImage: "plus.square.on.square") { shelf.act { try Media.duplicate(p) } }
                Button(tr("O‘chirish", "Удалить"), systemImage: "trash", role: .destructive) { del = true }
            } label: { Image(systemName: "ellipsis").frame(width: 46, height: 46).contentShape(Rectangle()) }
                .accessibilityLabel(tr("Amallar", "Действия"))
        }
        .padding(10).background(C.panel, in: RoundedRectangle(cornerRadius: 16))
        .task(id: p.updated) {
            if !FileManager.default.fileExists(atPath: Media.coverURL(p.id).path) { await Media.writeCover(p) }
            img = UIImage(contentsOfFile: Media.coverURL(p.id).path)
        }
        .alert(tr("Loyiha o‘chirilsinmi?", "Удалить проект?"), isPresented: $del) {
            Button(tr("O‘chirish", "Удалить"), role: .destructive) { shelf.act { Media.delete(p.id) } }
            Button(tr("Bekor qilish", "Отмена"), role: .cancel) {}
        } message: { Text(tr("«\(p.name)» va undagi nusxa fayllar butunlay o‘chadi. Galereyadagi asl fayllar joyida qoladi.", "«\(p.name)» и его копии файлов удалятся навсегда. Оригиналы в галерее останутся.")) }
        .alert(tr("Loyiha nomi", "Название проекта"), isPresented: $ren) {
            TextField("", text: $name)
            Button(tr("Saqlash", "Сохранить")) { let n = name.trimmingCharacters(in: .whitespaces); if !n.isEmpty { shelf.act { var q = p; q.name = n; try Media.save(q) } } }
            Button(tr("Bekor qilish", "Отмена"), role: .cancel) {}
        }
    }
}

struct Projects: View {
    @ObservedObject var shelf: Shelf
    let new: () -> Void
    var body: some View {
        if let l = shelf.list, l.isEmpty {
            VStack(spacing: 8) {
                Image(systemName: "folder").font(.system(size: 40)).foregroundStyle(C.off)
                T(tr("Hali loyiha yo‘q", "Проектов пока нет"), 17, bold: true)
                T(tr("Yangi loyiha shu yerda avtomatik saqlanadi", "Новый проект сохранится здесь автоматически"), 13, C.dim).multilineTextAlignment(.center)
                Primary(tr("Yangi loyiha", "Новый проект"), icon: "plus", go: new).padding(.top, 10)
            }
            .padding(32)
        } else {
            ScrollView { LazyVStack(spacing: 10) { Ghost(tr("Yangi loyiha", "Новый проект"), icon: "plus", wide: true, go: new); ForEach(shelf.list ?? []) { ProjectRow(p: $0, shelf: shelf) } }.padding(16) }
        }
    }
}

// MARK: Shablonlar
struct TemplatesTab: View {
    let use: (Recipe) -> Void
    @State private var cat = ""
    @State private var show: Recipe?
    private static let pics = ["travel": [0, 1, 2, 4], "wedding": [7, 4], "energy": [3, 6], "family": [4, 7, 1], "blog": [1, 3, 4], "food": [5], "business": [3, 2, 1], "sport": [6, 2], "meme": [1, 6, 5, 3]]
    static func pic(_ r: Recipe) -> Int {
        if let c = r.cover { return c }
        let l = pics[r.category] ?? [2], n = Int(r.id.filter(\.isNumber)) ?? 0
        return l[n % l.count]
    }
    var body: some View {
        VStack(spacing: 0) {
            Chips(items: [("", tr("Hammasi", "Все"))] + Library.shared.categories.map { ($0.id, $0.title.s) }, sel: cat) { cat = $0 }.padding(.vertical, 8)
            ScrollView {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible())], spacing: 10) {
                    ForEach(Library.shared.templates.filter { cat.isEmpty || $0.category == cat }) { r in card(r) }
                }
                .padding(16)
            }
        }
        .fullScreenCover(item: $show) { r in TemplatePreview(r: r) { show = nil; use(r) } }
    }
    private func card(_ r: Recipe) -> some View {
        VStack(spacing: 0) {
            Button { show = r } label: {
                ZStack(alignment: .bottomLeading) {
                    TintedSample(i: Self.pic(r), filter: Montage.color(r.colors[0])).frame(height: 170).clipped()
                    LinearGradient(colors: [.black.opacity(0.2), .clear, .black.opacity(0.8)], startPoint: .top, endPoint: .bottom)
                    VStack(alignment: .leading, spacing: 2) { T(r.title.s, 17, bold: true, lines: 2).multilineTextAlignment(.leading); T(tr("\(fmtTime(r.durUs)) · \(r.assets) ta fayl", "\(fmtTime(r.durUs)) · файлов: \(r.assets)"), 12, C.silver, lines: 1) }.padding(12)
                }
                .overlay(alignment: .topLeading) { if r.pro { T(r.category == "meme" ? "😂" : "PRO", 11, .black, bold: true).padding(.horizontal, 7).padding(.vertical, 3).background(.white, in: RoundedRectangle(cornerRadius: 8)).padding(10) } }
            }
            .buttonStyle(Press())
            HStack(spacing: 6) {
                small(tr("Ko‘rish", "Смотреть"), false) { show = r }
                small(tr("Ishlatish", "Выбрать"), true) { use(r) }
            }
            .padding(8)
        }
        .background(C.panel).clipShape(RoundedRectangle(cornerRadius: 18))
    }
    private func small(_ s: String, _ light: Bool, _ go: @escaping () -> Void) -> some View {
        Button(action: go) { T(s, 13, light ? .black : C.text, bold: true, lines: 1).minimumScaleFactor(0.8).frame(maxWidth: .infinity, minHeight: 44).background(light ? Color.white : C.card2, in: RoundedRectangle(cornerRadius: 11)) }.buttonStyle(Press())
    }
}

/// Rang rejimi qo‘yilgan namuna surati.
struct TintedSample: View {
    let i: Int, filter: String
    @State private var img: CGImage?
    var body: some View {
        GeometryReader { g in ZStack { C.card2; if let img { Image(decorative: img, scale: 1).resizable().scaledToFill().frame(width: g.size.width, height: g.size.height).clipped() } } }
            .task(id: "\(i)\(filter)") { img = await tinted(Media.url("", Sample.path(i)), photo: true, at: 0, filter: filter, side: 260) }
    }
}
func tinted(_ u: URL, photo: Bool, at: Us, filter: String, side: CGFloat) async -> CGImage? {
    guard let g = await Thumbs.shared.frame(u, photo: photo, at: at, side: side) else { return nil }
    if filter == "none" { return g }
    var c = Clip(path: "", srcDurUs: 1)
    c.filter = filter
    let i = Painter.color(CIImage(cgImage: g, options: [.colorSpace: NSNull()]), ColorMath.matrix(c))
    return Painter.context.createCGImage(i, from: i.extent, format: .RGBA8, colorSpace: Painter.rgb)
}

struct TemplatePreview: View {
    let r: Recipe
    let use: () -> Void
    @Environment(\.dismiss) private var dismiss
    @StateObject private var pl = Player()
    @State private var bad = false
    var body: some View {
        VStack(spacing: 10) {
            HStack { T(r.title.s, 18, bold: true, lines: 1); Spacer(); IconBtn("xmark", tr("Yopish", "Закрыть")) { dismiss() } }.padding(.leading, 18).padding(.trailing, 6)
            PlayerView(player: pl.av).aspectRatio(9 / 16, contentMode: .fit).background(C.panel).clipShape(RoundedRectangle(cornerRadius: 16)).frame(maxHeight: .infinity).contentShape(Rectangle()).onTapGesture { pl.toggle() }
            T(tr("Namuna chizilgan suratlar bilan. O‘zingizning \(r.assets) ta faylingiz bilan ajoyib chiqadi.", "Пример на рисованных кадрах. Для своего ролика возьмите \(r.assets) файлов."), 12, C.dim).multilineTextAlignment(.center).padding(.horizontal, 20)
            Primary(tr("Ishlatish", "Использовать")) { use() }.padding(.horizontal, 16).padding(.bottom, 10)
        }
        .background(C.bg.ignoresSafeArea())
        .onAppear {
            pl.loops = true
            if let p = try? Library.shared.build(r, clips: Sample.clips(r.assets, seed: TemplatesTab.pic(r)), name: "") { pl.set(p); pl.play() }
        }
        .onDisappear { pl.close() }
    }
}

struct Help: View {
    @Environment(\.dismiss) private var dismiss
    @State private var lic = false
    var body: some View {
        VStack(spacing: 0) {
            HStack { T(lic ? tr("Litsenziyalar", "Лицензии") : tr("Qisqa qo‘llanma", "Краткая инструкция"), 18, bold: true); Spacer(); IconBtn("xmark", tr("Yopish", "Закрыть")) { dismiss() } }.padding(.leading, 18).padding(.trailing, 6).padding(.top, 10)
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if lic { T((try? String(contentsOf: Library.url("litsenziyalar_ios.txt"), encoding: .utf8)) ?? "", 12, C.dim) } else {
                        card(tr("Avtomontaj", "Автомонтаж"), tr("Fayllarni tanlang, uzunlik va kayfiyatni belgilang, «Yig‘ish»ni bosing. Yoqqan lavhani qulflab, «Boshqa variant» bilan qolganini almashtiring.", "Выберите файлы, длину и настроение, нажмите «Собрать». Закрепите удачные сцены и смените остальные кнопкой «Другой вариант»."))
                        card(tr("Qo‘lda montaj", "Ручной монтаж"), tr("Vaqt chizig‘ini bir barmoq bilan suring, ikki barmoq bilan kattalashtiring. Klipni bosing — pastda uning vositalari chiqadi. Oq chetini tortsangiz qisqaradi, bosib tursangiz ko‘chadi.", "Двигайте шкалу одним пальцем, масштабируйте двумя. Нажмите клип — внизу появятся инструменты. Тяните белый край, чтобы обрезать, удерживайте, чтобы перенести."))
                        card(tr("Xato bo‘lsa", "Если ошиблись"), tr("Tepadagi orqaga qaytarish tugmasi oxirgi 100 ta amalni qaytaradi. Loyiha o‘zi saqlanadi.", "Кнопка отмены сверху возвращает до 100 действий. Проект сохраняется сам."))
                        card(tr("Memlar", "Мемы"), tr("«Memlar» bo‘limida ovozli tayyor effektlar bor. O‘zingizdagi yashil fonli videoni ham qo‘shsangiz, foni avtomatik olinadi.", "В разделе «Мемы» есть готовые эффекты со звуком. Можно добавить своё видео на зелёном фоне — фон уберётся сам."))
                        card(tr("Maxfiylik", "Приватность"), tr("Foto, video va ovozingiz telefondan chiqmaydi. Internet faqat trendlar ro‘yxati uchun kerak.", "Фото, видео и голос не покидают телефон. Интернет нужен только для списка трендов."))
                    }
                    Ghost(lic ? tr("Qo‘llanmaga qaytish", "Вернуться к инструкции") : tr("Litsenziyalar", "Лицензии")) { lic.toggle() }
                    T("A.Yusuf Media \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")", 12, C.off)
                }
                .frame(maxWidth: .infinity, alignment: .leading).padding(18)
            }
        }
        .background(C.panel.ignoresSafeArea())
    }
    private func card(_ a: String, _ b: String) -> some View { VStack(alignment: .leading, spacing: 4) { T(a, 16, bold: true); T(b, 14, C.dim) }.frame(maxWidth: .infinity, alignment: .leading).padding(16).background(C.card, in: RoundedRectangle(cornerRadius: 16)) }
}
