import AYCore
import SwiftUI
import UniformTypeIdentifiers

struct TopBar: View {
    let title: String
    let back: () -> Void
    var body: some View { HStack(spacing: 2) { IconBtn("chevron.left", tr("Orqaga", "Назад"), go: back); T(title, 17, bold: true, lines: 1); Spacer() }.frame(height: 52).padding(.leading, 4) }
}

struct Short: Identifiable { let id = UUID(); let need: Us, possible: Us }

/// Material yetmasa: roziliksiz takrorlanmaydi va qora joy qolmaydi.
struct ShortAlert: ViewModifier {
    @Binding var s: Short?
    let more: () -> Void, shorter: (Us) -> Void
    func body(content: Content) -> some View {
        content.alert(tr("Material yetmayapti", "Не хватает материала"), isPresented: Binding(get: { s != nil }, set: { if !$0 { s = nil } }), presenting: s) { x in
            Button(tr("Yana fayl qo‘shish", "Добавить файлы")) { more() }
            let n = x.possible / second * second
            if n >= second { Button(tr("Qisqaroq rolik (\(fmtTime(n)))", "Короче (\(fmtTime(n)))")) { shorter(n) } }
            Button(tr("Bekor qilish", "Отмена"), role: .cancel) {}
        } message: { x in Text(tr("Rolik \(fmtTime(x.need)) bo‘lishi kerak, tanlangan videolar esa \(fmtTime(x.possible, tenths: true)). Yana fayl qo‘shing yoki qisqaroq rolik yig‘ing.", "Ролик должен длиться \(fmtTime(x.need)), а выбрано \(fmtTime(x.possible, tenths: true)). Добавьте файлы или соберите короче.")) }
    }
}

/// Material tanlash: tartib raqami, tortib tartiblash, olib tashlash.
struct Tray: View {
    let mode: Mode, pid: String
    @EnvironmentObject private var nav: Nav
    @StateObject private var busy = Busy()
    @StateObject private var pick = Picker()
    @State private var clips: [Clip]
    @State private var bad: [String] = []
    @State private var short: Short?
    @State private var drag: String?
    @State private var asked: Bool

    init(mode: Mode, pid: String, start: [Clip]) { self.mode = mode; self.pid = pid; _clips = State(initialValue: start); _asked = State(initialValue: !start.isEmpty) }

    private var title: String { if mode.recipes.count > 1 { return tr("\(mode.recipes.count) ta shablon", "Шаблонов: \(mode.recipes.count)") }; if let r = mode.recipe { return r.title.s }; return mode.isAuto ? tr("Avtomontaj", "Автомонтаж") : tr("Yangi loyiha", "Новый проект") }
    private var hint: String {
        if clips.isEmpty { return tr("Foto va videolarni belgilang", "Отметьте фото и видео") }
        if let r = mode.recipe, !mode.kesma { return tr("Tanlandi: \(clips.count). Tavsiya: \(r.assets) ta. Bosib turib tartiblang.", "Выбрано: \(clips.count). Рекомендуем: \(r.assets). Удерживайте, чтобы переставить.") }
        return tr("Tanlandi: \(clips.count). Bosib turib tartiblang.", "Выбрано: \(clips.count). Удерживайте, чтобы переставить.")
    }

    var body: some View {
        VStack(spacing: 0) {
            TopBar(title: title) { leave() }
            Label2(hint)
            if !bad.isEmpty {
                VStack(alignment: .leading, spacing: 4) { ForEach(bad, id: \.self) { T("• \($0)", 13, C.bad) }; T(tr("Qolgan fayllar joyida. Shu faylni boshqasi bilan almashtiring.", "Остальные файлы на месте. Замените этот файл другим."), 12, C.dim) }
                    .frame(maxWidth: .infinity, alignment: .leading).padding(14).background(C.badBg, in: RoundedRectangle(cornerRadius: 14)).padding(.horizontal, 16).padding(.vertical, 6)
            }
            ScrollView {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 3), spacing: 8) {
                    ForEach(Array(clips.enumerated()), id: \.element.id) { i, c in cell(i, c) }
                    Button { gallery() } label: { RoundedRectangle(cornerRadius: 14).stroke(C.line, lineWidth: 1).aspectRatio(0.8, contentMode: .fit).overlay(Image(systemName: "plus").font(.system(size: 26)).foregroundStyle(C.dim)).contentShape(Rectangle()) }.accessibilityLabel(tr("Qo‘shish", "Добавить"))
                }
                .padding(16)
            }
            HStack(spacing: 8) { Ghost(tr("Galereya", "Галерея"), icon: "photo.on.rectangle", wide: true) { gallery() }; Ghost(tr("Fayllardan", "Из файлов"), icon: "folder", wide: true) { pick.docs([.movie, .image], many: true) { take($0) } } }.padding(.horizontal, 16).padding(.bottom, 8)
            Primary(mode.recipe != nil ? tr("Yig‘ish", "Собрать") : mode.isAuto ? tr("Davom etish", "Продолжить") : tr("Montajni boshlash", "Начать монтаж"), enabled: !clips.isEmpty) { if mode.isAuto { nav.go(.auto(pid, clips)) } else { make(nil) } }.padding(.horizontal, 16).padding(.bottom, 10)
        }
        .background(C.bg.ignoresSafeArea()).busy(busy).picker(pick)
        .modifier(ShortAlert(s: $short, more: gallery, shorter: { make($0) }))
        .onAppear { if !asked { asked = true; gallery() } }
    }

    private func cell(_ i: Int, _ c: Clip) -> some View {
        Thumb(url: Media.url(pid, c.path), photo: c.isPhoto, at: c.srcDurUs / 3, side: 260).aspectRatio(0.8, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(alignment: .topLeading) { T("\(i + 1)", 13, .black, bold: true).frame(width: 26, height: 26).background(.white, in: Circle()).padding(6) }
            .overlay(alignment: .topTrailing) { Button { clips.removeAll { $0.id == c.id } } label: { Image(systemName: "xmark").font(.system(size: 11, weight: .bold)).frame(width: 26, height: 26).background(.black.opacity(0.7), in: Circle()).frame(width: 44, height: 44) }.accessibilityLabel(tr("Olib tashlash", "Убрать")) }
            .overlay(alignment: .bottomLeading) { T(c.isPhoto ? tr("Foto", "Фото") : fmtTime(c.srcDurUs), 11).padding(.horizontal, 6).padding(.vertical, 2).background(.black.opacity(0.7), in: RoundedRectangle(cornerRadius: 6)).padding(6) }
            .opacity(drag == c.id ? 0.4 : 1)
            .onDrag { drag = c.id; return NSItemProvider(object: c.id as NSString) }
            .onDrop(of: [.text], delegate: Reorder(to: c.id, list: $clips, drag: $drag))
    }
    private func leave() { if Media.load(pid) == nil { Media.delete(pid) }; nav.go(.home) }
    private func gallery() { pick.photos(50) { take($0) } }
    private func take(_ l: [Picker.Pick]) {
        busy.run(tr("Fayllar o‘qilmoqda", "Читаем файлы")) { on in
            let b = try await importMany(l, pid, on) { c in
                clips.append(c)
                if !c.isPhoto, mode.recipe != nil || mode.isAuto { let u = Media.url(pid, c.path), d = c.srcDurUs; Task.detached { _ = await Analyzer.shared.scores(u, d) } }
            }
            await MainActor.run { bad = b }
        }
    }
    private func make(_ total: Us?) {
        let list = clips
        busy.run(tr("Loyiha yig‘ilmoqda", "Собираем проект")) { on in
            do {
                var p: Project
                if mode.kesma {
                    let md = await Library.shared.media(pid, list, on)
                    guard let q = Library.shared.build(Kesma.Pick(mode.recipes.map(\.id)), media: md, name: title) else { throw AppError(tr("Shablon topilmadi", "Шаблон не найден")) }
                    p = q
                } else if let r = mode.recipe {
                    let tot = total ?? r.durUs
                    var st = [Us](repeating: 0, count: list.count)
                    for (i, c) in list.enumerated() where !c.isPhoto {
                        on(Double(i) / Double(list.count), tr("Eng yaxshi joylar tanlanmoqda \(i + 1)/\(list.count)", "Выбираем лучшие места \(i + 1)/\(list.count)"))
                        let f = await Analyzer.shared.scores(Media.url(pid, c.path), c.srcDurUs)
                        st[i] = FrameScore.windows(f, dur: c.srcDurUs, len: min(c.srcDurUs, tot / Us(list.count) + 300_000))[0].start
                    }
                    p = try Library.shared.build(r, clips: list, name: r.title.s, total: tot) { i, _ in st[i] }
                } else {
                    p = Project(name: newName(), clips: list)
                }
                p.id = pid
                try Media.save(p)
                await Media.writeCover(p)
                let q = p
                await MainActor.run { nav.go(.editor(q)) }
            } catch CoreError.shortage(let n, let m) { await MainActor.run { short = Short(need: n, possible: m) } }
        }
    }
}

struct Reorder: DropDelegate {
    let to: String
    @Binding var list: [Clip]
    @Binding var drag: String?
    func dropEntered(info: DropInfo) {
        guard let d = drag, d != to, let a = list.firstIndex(where: { $0.id == d }), let b = list.firstIndex(where: { $0.id == to }) else { return }
        withAnimation { let c = list.remove(at: a); list.insert(c, at: b) }
    }
    func dropUpdated(info: DropInfo) -> DropProposal? { DropProposal(operation: .move) }
    func performDrop(info: DropInfo) -> Bool { drag = nil; return true }
}

/// Avtomontaj sozlamasi va natijasi.
struct AutoScreen: View {
    let pid: String, clips: [Clip]
    @EnvironmentObject private var nav: Nav
    @StateObject private var busy = Busy()
    @StateObject private var pick = Picker()
    @StateObject private var pl = Player()
    @State private var sec = 15
    @State private var mood = 0
    @State private var music: AudioTrack?
    @State private var none = false
    @State private var sheet = false
    @State private var hist: [Project] = []
    @State private var at = -1
    @State private var seed = 0
    @State private var total: Us = 0
    @State private var short: Short?
    @State private var name = newName()
    private var p: Project? { hist.indices.contains(at) ? hist[at] : nil }

    var body: some View {
        VStack(spacing: 0) {
            TopBar(title: p == nil ? tr("Avtomontaj", "Автомонтаж") : tr("Tayyor rolik", "Готовый ролик")) { if p != nil { pl.pause(); at = -1; hist = [] } else { nav.go(.tray(.auto, pid, clips)) } }
            if let p { ready(p) } else { setup }
        }
        .background(C.bg.ignoresSafeArea()).busy(busy).picker(pick)
        .modifier(ShortAlert(s: $short, more: { nav.go(.tray(.auto, pid, clips)) }, shorter: { build(again: false, us: $0) }))
        .sheet(isPresented: $sheet) { MusicSheet(phone: { sheet = false; phone() }) { t in sheet = false; music = Library.shared.audio(t); none = false } }
        .onDisappear { pl.close() }
    }

    private var setup: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Label2(tr("Kayfiyat", "Настроение"))
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 3), spacing: 8) {
                        ForEach(Array(Mood.all.enumerated()), id: \.element.id) { i, m in
                            Button { mood = i } label: { VStack(spacing: 4) { Text(m.icon).font(.system(size: 26)); T(m.name.s, 14, mood == i ? .black : C.text, bold: true) }.frame(maxWidth: .infinity, minHeight: 84).background(mood == i ? Color.white : C.card, in: RoundedRectangle(cornerRadius: 16)) }.buttonStyle(Press())
                        }
                    }
                    .padding(.horizontal, 16)
                    Label2(tr("Uzunligi", "Длительность")).padding(.top, 8)
                    Chips(items: Auto.lengths.map { ($0, tr("\($0) s", "\($0) с")) }, sel: sec) { sec = $0 }
                    Label2(tr("Musiqa", "Музыка")).padding(.top, 8)
                    Flow { Chip(tr("O‘zi tanlasin", "Подобрать"), music == nil && !none) { music = nil; none = false }; Chip(music?.name ?? tr("Tanlash…", "Выбрать…"), music != nil) { sheet = true }; Chip(tr("Musiqasiz", "Без музыки"), none) { none = true; music = nil } }.padding(.horizontal, 16)
                    Label2(tr("\(clips.count) ta material: qorong‘i, xira va titragan joylar tashlab ketiladi, kesimlar musiqa urishiga tushadi.", "Материалов: \(clips.count). Тёмные, смазанные и дрожащие места пропускаются, склейки попадают в ритм.")).padding(.top, 6)
                }
                .padding(.vertical, 8)
            }
            Primary(tr("Yig‘ish", "Собрать"), icon: "wand.and.stars") { build(again: false) }.padding(.horizontal, 16).padding(.bottom, 10)
        }
    }

    private func ready(_ p: Project) -> some View {
        VStack(spacing: 6) {
            ZStack {
                PlayerView(player: pl.av)
                if !pl.playing { Image(systemName: "play.fill").font(.system(size: 28)).frame(width: 64, height: 64).background(.black.opacity(0.6), in: Circle()).allowsHitTesting(false) }
            }
            .aspectRatio(p.aspect, contentMode: .fit).frame(maxWidth: .infinity, maxHeight: .infinity).contentShape(Rectangle()).onTapGesture { pl.toggle() }
            T("\(fmtTime(pl.t, tenths: true)) / \(fmtTime(p.totalUs, tenths: true))", 13, C.dim).monospacedDigit()
            T(tr("Yoqqan lavhani qulflang, qolgani «Boshqa variant»da o‘zgaradi", "Закрепите удачные сцены — остальные сменятся"), 12, C.off).multilineTextAlignment(.center)
            ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 8) { ForEach(Array(p.clips.enumerated()), id: \.element.id) { i, c in scene(p, i, c) } }.padding(.horizontal, 16) }.frame(height: 128)
            HStack(spacing: 8) {
                IconBtn("chevron.left.circle", tr("Oldingi variant", "Предыдущий вариант"), enabled: at > 0) { at -= 1; show(hist[at]) }
                Ghost(tr("Boshqa variant", "Другой вариант"), icon: "arrow.triangle.2.circlepath", wide: true) { build(again: true) }
                IconBtn("chevron.right.circle", tr("Keyingi variant", "Следующий вариант"), enabled: at < hist.count - 1) { at += 1; show(hist[at]) }
            }
            .padding(.horizontal, 10)
            HStack(spacing: 8) { Ghost(tr("Tahrirlash", "Редактировать"), icon: "slider.horizontal.3", wide: true) { pl.pause(); nav.go(.editor(p)) }; Primary(tr("Saqlash", "Сохранить"), icon: "square.and.arrow.down") { pl.pause(); nav.go(.export(p, fromAuto: clips)) } }.padding(.horizontal, 16).padding(.bottom, 10)
        }
    }
    private func scene(_ p: Project, _ i: Int, _ c: Clip) -> some View {
        let s = p.segs[i], on = pl.t >= s.startUs && pl.t < s.endUs - s.overlapUs
        return VStack(spacing: 2) {
            Thumb(url: Media.url(pid, c.path), photo: c.isPhoto, at: c.inUs, side: 180).frame(width: 66, height: 88).clipShape(RoundedRectangle(cornerRadius: 12)).overlay(RoundedRectangle(cornerRadius: 12).stroke(on ? Color.white : .clear, lineWidth: 2)).onTapGesture { pl.seek(s.startUs + (i > 0 ? p.segs[i - 1].overlapUs : 0)) }
                .overlay(alignment: .topTrailing) {
                    Button { edit { $0.clips[i].locked.toggle() } } label: { Image(systemName: c.locked ? "lock.fill" : "lock.open").font(.system(size: 12, weight: .bold)).foregroundStyle(c.locked ? Color.black : .white).frame(width: 26, height: 26).background(c.locked ? Color.white : .black.opacity(0.65), in: Circle()).frame(width: 40, height: 40) }
                        .accessibilityLabel(c.locked ? tr("Qulfni ochish", "Открепить") : tr("Qulflash", "Закрепить"))
                }
            Button { pick.photos(1) { l in swap(i, l[0]) } } label: { T(tr("Almashtir", "Заменить"), 11, C.dim).frame(width: 66, height: 34) }
        }
    }
    private func show(_ x: Project, play: Bool = true) { pl.set(x); if play { pl.seek(0); pl.play() }; let q = x; Task.detached { try? Media.save(q); await Media.writeCover(q) } }
    private func put(_ x: Project, play: Bool = true) { hist = Array(hist.prefix(at + 1)) + [x]; at = hist.count - 1; show(x, play: play) }
    private func edit(_ f: (inout Project) -> Void) { guard var x = p else { return }; f(&x); hist[at] = x; pl.set(x); let q = x; Task.detached { try? Media.save(q) } }

    private func build(again: Bool, us: Us = 0) {
        pl.pause()
        if us > 0 { total = us } else if !again { total = Us(sec) * second }
        seed = again ? seed + 1 : 0
        let m = Mood.all[mood], prev = again ? p : nil, sd = seed, tot = total
        busy.run(tr("Rolik yig‘ilmoqda", "Собираем ролик")) { on in
            var a: AudioTrack? = none ? nil : music ?? Library.shared.track(m.music[sd % m.music.count]).map { Library.shared.audio($0) }
            if let x = a, x.beats.isEmpty { on(0.02, tr("Ritm aniqlanmoqda", "Определяем ритм")); a!.beats = Beats.detect((try? await PCM.read(Media.url(pid, x.path), rate: 11025)) ?? []) }
            var sc: [String: [FrameScore]] = [:], mt: [String: FrameScore.Meta] = [:]
            for (i, c) in clips.enumerated() where !c.isPhoto {
                try Task.checkCancellation()
                on(0.05 + 0.9 * Double(i) / Double(clips.count), tr("Lavhalar tanlanmoqda \(i + 1)/\(clips.count)", "Выбираем сцены \(i + 1)/\(clips.count)"))
                sc[c.path] = await Analyzer.shared.scores(Media.url(pid, c.path), c.srcDurUs)
                mt[c.path] = await Analyzer.shared.meta(Media.url(pid, c.path))
            }
            do {
                var x = try Auto.build(clips, mood: m, total: tot, beats: a.map { Beats.timeline($0) } ?? [], hasMusic: a != nil, scores: sc, meta: mt, seed: sd, previous: prev, name: name)
                x.id = pid
                let end = x.totalUs
                if var b = a { b.id = newId(); b.startUs = 0; b.outUs = min(b.srcDurUs, b.inUs + end); b.fadeOutUs = min(1_200_000, end / 5); x.audios = [b] }
                if let q = prev, music == nil, q.clips.contains(where: \.locked), q.clips.count == x.clips.count { x.audios = q.audios }
                let r = x
                await MainActor.run { put(r) }
            } catch CoreError.shortage(let n, let h) { await MainActor.run { short = Short(need: n, possible: h) } }
        }
    }
    private func swap(_ i: Int, _ x: Picker.Pick) {
        guard let q = p else { return }
        busy.run(tr("Almashtirilmoqda", "Заменяем")) { _ in
            let c = try await Media.importVisual(try await x.url(), pid)
            do { let r = try Auto.replace(q, i, c); await MainActor.run { put(r, play: false) } } catch CoreError.tooShort(let n) { throw AppError(tr("Bu video lavhadan qisqa: \(fmtTime(n, tenths: true)) kerak", "Видео короче сцены: нужно \(fmtTime(n, tenths: true))")) }
        }
    }
    private func phone() { pick.docs([.audio, .movie]) { l in busy.run(tr("Audio qo‘shilmoqda", "Добавляем аудио")) { _ in let a = try await Media.importAudio(try await l[0].url(), pid); await MainActor.run { music = a; none = false } } } }
}
