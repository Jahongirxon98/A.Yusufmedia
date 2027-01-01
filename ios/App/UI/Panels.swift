import AYCore
import SwiftUI

struct PanelBox<V: View>: View {
    let title: String
    var maxH: CGFloat = 290
    let cancel: (() -> Void)?, ok: () -> Void
    @ViewBuilder let content: () -> V
    var body: some View {
        VStack(spacing: 0) {
            HStack {
                if let cancel { IconBtn("xmark", tr("O‘zgarishni qaytarish", "Вернуть как было"), go: cancel) } else { Color.clear.frame(width: 46, height: 46) }
                Spacer()
                T(title, 15, bold: true, lines: 1)
                Spacer()
                IconBtn("checkmark", tr("Tasdiqlash", "Готово"), go: ok)
            }
            .padding(.horizontal, 6)
            ScrollView { VStack(alignment: .leading, spacing: 6) { content() }.padding(.bottom, 12) }.frame(maxHeight: maxH).fixedSize(horizontal: false, vertical: true)
        }
    }
}

struct NamedGrid: View {
    let l: [Named], sel: String
    let pick: (String) -> Void
    var body: some View { Flow { ForEach(l) { i in Chip(i.name.s, i.id == sel) { pick(i.id) } } }.padding(.horizontal, 16).padding(.vertical, 4) }
}

struct PanelHost: View {
    @ObservedObject var m: EditorModel
    let x: Panel
    @State private var slow = 0.5
    @State private var power = 3.0
    @State private var mosaic = false
    @State private var db = -35.0
    @State private var gap = 0.5
    @State private var lang = Lang.shared.ru ? 0 : 3
    @State private var txt = ""
    @FocusState private var typing: Bool

    private func box<V: View>(_ t: String, _ h: CGFloat = 290, cancel: Bool = true, @ViewBuilder _ c: @escaping () -> V) -> some View {
        PanelBox(title: t, maxH: h, cancel: cancel ? { m.close(false) } : nil, ok: { typing = false; m.close(true) }, content: c)
    }
    private func row<V: View>(@ViewBuilder _ c: () -> V) -> some View { HStack(spacing: 8) { c() }.padding(.horizontal, 16).padding(.vertical, 4) }
    private func apply(_ t: String = tr("Qo‘llash", "Применить"), _ f: @escaping () -> Void) -> some View { Primary(t, go: f).padding(.horizontal, 16).padding(.vertical, 8) }

    var body: some View {
        switch x {
        case .speed: box(tr("Tezlik", "Скорость")) { speed }
        case .volume: box(tr("Klip ovozi", "Звук клипа")) { volume }
        case .fit: box(tr("Kadrga joylash", "Кадр")) { fit }
        case .filter: box(tr("Rang rejimi", "Цветовой режим")) { filter }
        case .adjust: box(tr("Sozlash", "Настройка")) { adjust }
        case .effect: box(tr("Effekt", "Эффект")) { NamedGrid(l: Looks.effects, sel: m.core.clip?.effect ?? "") { v in m.clip { $0.effect = v } }; all { k in { $0.effect = k.effect } } }
        case .motion: box(tr("Kadr harakati", "Движение кадра")) { NamedGrid(l: Looks.motions, sel: m.core.clip?.motion ?? "") { v in m.clip { $0.motion = v } }; all { k in { $0.motion = k.motion } } }
        case .transition(let id): box(tr("O‘tish", "Переход")) { transition(id) }
        case .bg: box(tr("Kadr foni", "Фон кадра")) { background }
        case .ratio: box(tr("Kadr formati", "Формат кадра")) { ratio }
        case .photo: box(tr("Rasm davomiyligi", "Длительность фото")) { photo }
        case .voiceFx: box(tr("Ovoz effekti", "Эффект голоса")) { NamedGrid(l: Looks.voiceFx, sel: m.core.clip?.audioFx ?? "") { v in m.clip { $0.audioFx = v } }; row { Ghost(tr("Natijani tinglash", "Прослушать результат"), icon: "play.fill") { m.listen(false) } } }
        case .audioFx: box(tr("Ovoz effekti", "Эффект голоса")) { NamedGrid(l: Looks.voiceFx, sel: m.core.audio?.audioFx ?? "") { v in m.audio { $0.audioFx = v } }; row { Ghost(tr("Natijani tinglash", "Прослушать результат"), icon: "play.fill") { m.listen(false) } } }
        case .curve: box(tr("Tezlik egri chizig‘i", "Кривая скорости"), cancel: false) { curves }
        case .slow: box(tr("Silliq sekinlashtirish", "Плавное замедление"), cancel: false) {
            Label2(tr("Kadrlar orasiga aralash kadrlar qo‘shiladi, sekin harakat silliqroq chiqadi", "Между кадрами добавляются смешанные, поэтому замедление плавнее"))
            Chips(items: [(0.5, "0.50×"), (0.33, "0.33×"), (0.25, "0.25×")], sel: slow) { slow = $0 }
            apply { let f = slow; m.bake(tr("Sekinlashtirilmoqda", "Замедляем")) { try await Proc.slow($0, $1, f, $2) } }
        }
        case .stable: box(tr("Titroqni kamaytirish", "Стабилизация"), cancel: false) { stable }
        case .face: box(tr("Yuzni yashirish", "Скрыть лицо"), cancel: false) {
            Label2(tr("Videodagi hamma yuz topiladi va yopib boriladi. Internet kerak emas.", "Все лица находятся и скрываются. Интернет не нужен."))
            row { Chip(tr("Xira", "Размытие"), !mosaic) { mosaic = false }; Chip(tr("Mozaika", "Мозаика"), mosaic) { mosaic = true } }
            apply { let q = mosaic; m.bake(tr("Yuzlar yopilmoqda", "Скрываем лица")) { try await Proc.faceBlur($0, $1, mosaic: q, $2) } }
        }
        case .person: box(tr("Odam orqasidagi fon", "Фон за человеком"), cancel: false) { person }
        case .silence: box(tr("Jimlikni kesish", "Убрать паузы"), cancel: false) {
            Label2(tr("Gap orasidagi jim joylar kesib tashlanadi", "Тихие паузы между фразами вырезаются"))
            Slide(tr("Jimlik chegarasi", "Порог тишины"), db, -55 ... -20, { "\(Int($0)) dB" }) { db = $0 }
            Slide(tr("Eng qisqa jimlik", "Минимальная пауза"), gap, 0.2...2, Slide.s) { gap = $0 }
            apply { m.cutSilence(db, gap) }
        }
        case .text: box(m.core.layer?.kind == .meme ? tr("Mem yozuvi", "Надпись мема") : tr("Matn", "Текст"), 230) { text }
        case .style: box(tr("Uslub", "Стиль")) { style }
        case .anim: box(tr("Animatsiya", "Анимация")) { anim }
        case .place: box(tr("Joylashuv", "Положение")) { place }
        case .frame: box(tr("Ramka va shakl", "Рамка и форма")) { frame }
        case .blend: box(tr("Aralashtirish", "Смешивание")) { NamedGrid(l: Looks.blends, sel: m.core.layer?.blend ?? "") { v in m.layer { $0.blend = v } } }
        case .chroma: box(tr("Rangli fonni olish", "Хромакей")) { chroma }
        case .audio: box(tr("Ovoz", "Звук")) { if let l = m.core.layer { Slide(tr("Balandlik", "Громкость"), l.volume, 0...2) { v in m.layer { $0.volume = v } } } else { audio } }
        case .layerSpeed: box(tr("Tezlik", "Скорость")) { if let l = m.core.layer { Slide(tr("Tezlik", "Скорость"), l.speed, 0.25...4, Slide.x) { v in let s = (v * 20).rounded() / 20; m.layer { $0.speed = s; $0.endUs = min($0.endUs, $0.startUs + Us(Double($0.srcDurUs - $0.inUs) / s)) } } } }
        case .cover: box(tr("Muqova", "Обложка")) {
            Label2(tr("Vaqt chizig‘ini kerakli kadrga suring va tugmani bosing. Rolikka ortiqcha kadr qo‘shilmaydi.", "Прокрутите к нужному кадру и нажмите кнопку. Лишний кадр в ролик не добавится."))
            T(m.p.coverUs < 0 ? tr("Muqova tanlanmagan", "Обложка не выбрана") : tr("Muqova: ", "Обложка: ") + fmtTime(m.p.coverUs, tenths: true), 14).padding(.horizontal, 18)
            row { Primary(tr("Shu kadr", "Этот кадр")) { let t = m.t; m.mutate { $0.edit(live: true) { $0.coverUs = t } } }; if m.p.coverUs >= 0 { Ghost(tr("Olib tashlash", "Убрать")) { m.mutate { $0.edit(live: true) { $0.coverUs = -1 } } } } }
        }
        case .beat: box(tr("Musiqa ritmi", "Ритм музыки"), cancel: false) { beat }
        case .subs: box(tr("Subtitrlar", "Субтитры"), 290, cancel: false) { subs }
        case .subAuto: box(tr("Nutqdan subtitr", "Субтитры из речи"), cancel: false) {
            let g = SpeechSubs.languages[lang], ok = SpeechSubs.ready(g)
            Label2(tr("Nutq telefonning o‘zida matnga aylanadi, ovoz hech qayerga yuborilmaydi.", "Речь распознаётся на телефоне, звук никуда не отправляется."))
            Chips(items: SpeechSubs.languages.enumerated().map { ($0.offset, $0.element.name.s) }, sel: lang) { lang = $0 }
            if !ok { Label2(SpeechSubs.why(g)) }
            Primary(tr("Subtitr yaratish", "Создать субтитры"), enabled: ok) { m.autoSubs(g) }.padding(.horizontal, 16).padding(.vertical, 8)
        }
        case .quick: box(tr("Tezkor uslublar", "Быстрые стили")) {
            Label2(tr("Rang, effekt, o‘tish va sarlavha birdan qo‘yiladi", "Цвет, эффект, переходы и заголовок сразу"))
            Flow { ForEach(Quick.all) { q in
                Button { m.mutate { $0.revert(); let n = q.apply($0.project, russian: Lang.shared.ru); $0.live(n) }; m.player.seek(0); m.player.play() } label: {
                    T(q.name.s, 14, q.id == "toy" ? .black : .white, bold: true, lines: 2).multilineTextAlignment(.center).frame(width: 104, height: 64).background(LinearGradient(colors: [Color(argb: q.c1), Color(argb: q.c2)], startPoint: .topLeading, endPoint: .bottomTrailing), in: RoundedRectangle(cornerRadius: 12))
                }.buttonStyle(Press())
            } }.padding(.horizontal, 16)
        }
        case .collage: box(tr("Kollaj", "Коллаж"), cancel: false) {
            Label2(tr("Turini tanlang, keyin videolar yoki rasmlarni belgilang", "Выберите сетку, затем отметьте видео или фото"))
            Flow(gap: 12) { ForEach(CollageLayout.all) { l in
                Button { m.collage(l) } label: {
                    VStack(spacing: 5) {
                        Canvas { c, z in for r in l.cells { c.fill(Path(roundedRect: CGRect(x: r.x * z.width + 1.5, y: r.y * z.height + 1.5, width: r.w * z.width - 3, height: r.h * z.height - 3), cornerRadius: 3), with: .color(C.silver)) } }.frame(width: 46, height: 70)
                        T(l.name.s, 11, C.dim, lines: 2).multilineTextAlignment(.center)
                    }.frame(width: 88)
                }.buttonStyle(Press())
            } }.padding(.horizontal, 16)
        }
        case .sticker(let edit): box(tr("Stikerlar", "Стикеры"), 300, cancel: false) {
            row { Ghost(tr("Telefondan rasm yoki PNG stiker", "Фото или PNG-стикер с телефона"), icon: "photo") { m.addLayer { $0.scale = 0.8 } } }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 50))], spacing: 2) { ForEach(Array(Art.emojis.enumerated()), id: \.offset) { _, e in Button { if edit { m.mutate { $0.editLayer { $0.text = e } }; m.panel = nil } else { m.addSticker(e) } } label: { Text(e).font(.system(size: 30)).frame(width: 50, height: 50) } } }.padding(.horizontal, 12)
        }
        case .meme: box(tr("Memlar", "Мемы"), 290, cancel: false) {
            row { Ghost(tr("O‘z mem videongiz (yashil fon avtomatik olinadi)", "Своё мем-видео (зелёный фон уберётся сам)"), icon: "video.badge.plus") { m.addMemeVideo() } }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 3), spacing: 8) { ForEach(Meme.all) { q in MemeCell(q: q) { m.addMeme(q) } } }.padding(.horizontal, 12)
        }
        case .template: box(tr("Shablonlar", "Шаблоны"), 300, cancel: false) { TemplatePanel(m: m) { m.open(.captions) } }
        case .captions: box(tr("Yozuvlar", "Тексты"), 290) { CaptionsPanel(m: m) { m.addText() } }
        case .bezak(let e): box(tr("Bezak", "Декор"), 300, cancel: false) { BezakPanel { m.addBezak($0, edit: e) } }
        case .record: box(tr("Ovoz yozish", "Запись голоса"), cancel: false) { RecordPanel(m: m, rec: m.rec) }
        }
    }

    // MARK: Klip panellari
    @ViewBuilder private func all(_ f: @escaping (Clip) -> (inout Clip) -> Void) -> some View {
        row { Ghost(tr("Hammasiga qo‘llash", "Применить ко всем")) { if let k = m.core.clip { m.allClips(f(k)) } } }
    }
    @ViewBuilder private var speed: some View {
        if let k = m.core.clip {
            Slide(tr("Tezlik", "Скорость"), k.speed, 0.25...4, Slide.x) { v in m.clip { $0.speed = (v * 20).rounded() / 20 } }
            Chips(items: [0.25, 0.5, 0.75, 1, 1.5, 2, 3, 4].map { ($0, Slide.x($0)) }, sel: k.speed) { v in m.clip { $0.speed = v } }
            if !k.isPhoto { Label2(tr("Klip ichida", "Внутри клипа")); Chips(items: Kesma.ramp.map { ($0.id, $0.title.s) }, sel: k.ramp) { v in m.clip { $0.ramp = v } } }
            Label2(tr("Natijaviy uzunlik: ", "Длина: ") + fmtTime(k.durUs, tenths: true))
        }
    }
    @ViewBuilder private var volume: some View {
        if let k = m.core.clip {
            if !k.hasAudio { Label2(tr("Bu klipda ovoz yo‘q", "В этом клипе нет звука")) } else {
                Switch(tr("Ovoz yoqilgan", "Звук включён"), !k.muted) { v in m.clip { $0.muted = !v } }
                Slide(tr("Balandlik", "Громкость"), k.volume, 0...2) { v in m.clip { $0.volume = v } }
                Switch(tr("Shovqinni tozalash", "Очистка шума"), k.denoise) { v in m.clip { $0.denoise = v } }
                Label2(tr("Tozalashni qo‘llashdan oldin solishtiring:", "Сравните до применения:"))
                Compare(m: m)
                all { k in { $0.volume = k.volume; $0.muted = k.muted } }
            }
        }
    }
    @ViewBuilder private var fit: some View {
        if let k = m.core.clip {
            let b = Keys.at(k.keys, m.local, k.base)
            Flow {
                Chip(tr("Sig‘dirish", "Вместить"), !k.fill) { m.clip { $0.fill = false } }
                Chip(tr("To‘ldirish", "Заполнить"), k.fill) { m.clip { $0.fill = true } }
                Chip(tr("90° burish", "Повернуть 90°"), false) { m.clip { $0.rotate = ($0.rotate + 90) % 360 } }
                Chip(tr("Ko‘zgu ↔", "Зеркало ↔"), k.flipH) { m.clip { $0.flipH.toggle() } }
                Chip(tr("Ko‘zgu ↕", "Зеркало ↕"), k.flipV) { m.clip { $0.flipV.toggle() } }
            }.padding(.horizontal, 16)
            Slide(tr("Masshtab", "Масштаб"), b.s, 0.3...4) { v in m.place { $0.s = v } }
            Slide(tr("Gorizontal", "По горизонтали"), b.x, -0.8...0.8) { v in m.place { $0.x = v } }
            Slide(tr("Vertikal", "По вертикали"), b.y, -0.8...0.8) { v in m.place { $0.y = v } }
            Label2(tr("Kadrni barmoq bilan ham suring va kattalashtiring. Kalit kadr qo‘ysangiz, harakat shu nuqtalar orasida silliq bo‘ladi.", "Кадр можно двигать и масштабировать пальцами. С ключевыми кадрами движение будет плавным."))
            row { Ghost(tr("Tiklash", "Сбросить")) { m.clip { $0.zoom = 1; $0.panX = 0; $0.panY = 0; $0.rotate = 0; $0.flipH = false; $0.flipV = false; $0.keys = [] } }; Ghost(tr("Hammasi: to‘ldirish", "Все: заполнить")) { m.allClips { $0.fill = true } } }
        }
    }
    @ViewBuilder private var filter: some View {
        if let k = m.core.clip {
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 8) { ForEach(Looks.filters) { f in
                    Button { m.clip { $0.filter = f.id } } label: { VStack(spacing: 4) { FilterThumb(u: m.url(k.path), photo: k.isPhoto, at: k.inUs, f: f.id).frame(width: 70, height: 84).clipShape(RoundedRectangle(cornerRadius: 10)).overlay(RoundedRectangle(cornerRadius: 10).stroke(k.filter == f.id ? .white : .clear, lineWidth: 2.5)); T(f.name.s, 11, k.filter == f.id ? C.text : C.dim, lines: 1) }.frame(width: 72) }.buttonStyle(Press())
                } }.padding(.horizontal, 16)
            }.frame(height: 108)
            if k.filter != "none" { Slide(tr("Kuchi", "Сила"), k.filterAmount, 0...1) { v in m.clip { $0.filterAmount = v } } }
            all { k in { $0.filter = k.filter; $0.filterAmount = k.filterAmount } }
        }
    }
    @ViewBuilder private var adjust: some View {
        if let a = m.core.clip?.adjust {
            let z: (Double) -> String = { String(format: "%+d", Int(($0 * 100).rounded())) }
            Slide(tr("Yorug‘lik", "Яркость"), a.brightness, -0.5...0.5, { z($0 * 2) }) { v in m.clip { $0.adjust.brightness = v } }
            Slide(tr("Kontrast", "Контраст"), a.contrast, 0.4...1.6, { z(($0 - 1) / 0.6) }) { v in m.clip { $0.adjust.contrast = v } }
            Slide(tr("Harorat", "Температура"), a.warmth, -1...1, z) { v in m.clip { $0.adjust.warmth = v } }
            Slide(tr("To‘yinganlik", "Насыщенность"), a.saturation, 0...2, { z($0 - 1) }) { v in m.clip { $0.adjust.saturation = v } }
            Slide(tr("Vinyetka", "Виньетка"), a.vignette, 0...1) { v in m.clip { $0.adjust.vignette = v } }
            Slide(tr("Keskinlik", "Резкость"), a.sharpen, 0...1) { v in m.clip { $0.adjust.sharpen = v } }
            row { Ghost(tr("Tiklash", "Сбросить")) { m.clip { $0.adjust = Adjust() } }; Ghost(tr("Hammasiga", "Ко всем")) { m.allClips { $0.adjust = a } } }
        }
    }
    @ViewBuilder private func transition(_ id: String) -> some View {
        if let i = m.p.clips.firstIndex(where: { $0.id == id }), i < m.p.clips.count - 1 {
            let k = m.p.clips[i], lim = Double(min(k.durUs, m.p.clips[i + 1].durUs)) / 2e6
            NamedGrid(l: Looks.transitions, sel: k.transition) { v in m.mutate { $0.editClip(live: true, id) { $0.transition = v } } }
            if k.transition != "none" { Slide(tr("Uzunligi", "Длительность"), min(Double(k.transUs) / 1e6, lim), 0.1...max(0.2, min(2, lim)), Slide.s) { v in m.mutate { $0.editClip(live: true, id) { $0.transUs = Us(v * 1e6) } } } }
            row { Ghost(tr("Hammasiga qo‘llash", "Применить ко всем")) { m.mutate { c in c.done(); c.edit { p in for j in 0..<(p.clips.count - 1) { p.clips[j].transition = k.transition; p.clips[j].transUs = k.transUs } } } } }
        } else { Label2(tr("Bu oxirgi klip — undan keyin o‘tish yo‘q", "Это последний клип — перехода после него нет")) }
    }
    @ViewBuilder private var background: some View {
        Label2(tr("Video kadrga to‘liq sig‘maganda bo‘sh joy shu fon bilan to‘ladi", "Пустое место вокруг видео заполняется этим фоном"))
        Switch(tr("Xira fon", "Размытый фон"), m.p.bgBlur) { v in m.mutate { $0.edit(live: true) { $0.bgBlur = v } } }
        if !m.p.bgBlur { Swatches(m.p.bgColor) { c in m.mutate { $0.edit(live: true) { $0.bgColor = c } } } }
    }
    private var ratio: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) { ForEach(Ratio.allCases, id: \.self) { r in
                let on = m.p.ratio == r, a = r == .original ? 0.8 : Double(r.size.w) / Double(r.size.h)
                let app = r == .r9_16 ? "Reels, TikTok" : r == .r16_9 ? "YouTube" : r == .r1_1 || r == .r4_5 ? "Instagram" : r == .r21_9 ? tr("Kino", "Кино") : " "
                Button { m.mutate { $0.edit(live: true) { $0.ratio = r } } } label: {
                    VStack(spacing: 4) { RoundedRectangle(cornerRadius: 4).stroke(on ? Color.white : C.off, lineWidth: 2).aspectRatio(a, contentMode: .fit).frame(width: 48, height: 48); T(r == .original ? tr("Asl", "Исходный") : r.label, 13, bold: on, lines: 1); T(app, 10, C.off, lines: 1) }.frame(width: 80).padding(.vertical, 8).background(on ? C.card2 : .clear, in: RoundedRectangle(cornerRadius: 12))
                }.buttonStyle(Press())
            } }.padding(.horizontal, 14)
        }
    }
    @ViewBuilder private var photo: some View {
        if let k = m.core.clip {
            Slide(tr("Davomiylik", "Длительность"), Double(k.durUs) / 1e6, 0.3...15, Slide.s) { v in m.clip { $0.inUs = 0; $0.outUs = Us((v * 10).rounded()) * 100_000 } }
            row { Ghost(tr("Hamma rasmga", "Ко всем фото")) { let d = k.durUs; m.allClips { if $0.isPhoto { $0.inUs = 0; $0.outUs = d } } } }
        }
    }
    @ViewBuilder private var curves: some View {
        Label2(tr("Klip ichida tezlik silliq o‘zgaradi", "Скорость плавно меняется внутри клипа"))
        Flow { ForEach(Curve.all) { c in
            Button { m.bake(tr("Tezlik o‘zgartirilmoqda", "Меняем скорость")) { try await Proc.speedCurve($0, $1, c, $2) } } label: {
                VStack(spacing: 4) {
                    Path { p in for (i, v) in c.v.enumerated() { let q = CGPoint(x: 80 * Double(i) / Double(c.v.count - 1), y: 40 * (1 - v / 3.2)); if i == 0 { p.move(to: q) } else { p.addLine(to: q) } } }.stroke(.white, lineWidth: 2.5).frame(width: 80, height: 40)
                    T(c.name.s, 11, lines: 2).multilineTextAlignment(.center)
                }.frame(width: 100, height: 82).background(C.card2, in: RoundedRectangle(cornerRadius: 12))
            }.buttonStyle(Press())
        } }.padding(.horizontal, 16)
    }
    @ViewBuilder private var stable: some View {
        if let k = m.core.clip, !k.origPath.isEmpty {
            Label2(tr("Natijani solishtiring:", "Сравните результат:"))
            row {
                Chip(tr("Oldin", "До"), m.comparing) { if !m.comparing, Media.exists(m.pid, k.origPath) { m.comparing = true; m.mutate { $0.editClip(live: true) { $0.path = k.origPath; $0.inUs = k.origIn; $0.outUs = k.origOut } } } }
                Chip(tr("Keyin", "После"), !m.comparing) { m.mutate { $0.revert() }; m.comparing = false }
            }
            row { Ghost(tr("Asl holiga qaytarish", "Вернуть исходник")) { m.mutate { $0.revert() }; m.comparing = false; let u = m.url(k.origPath); Task { let d = await Media.probe(u)?.durUs ?? k.origOut; m.mutate { $0.editClip { $0.path = k.origPath; $0.inUs = k.origIn; $0.outUs = k.origOut; $0.srcDurUs = max(d, k.origOut); $0.origPath = "" } } } } }
        } else {
            Label2(tr("Qo‘lda olingan titroq videoni tekislaydi, chetlari biroz kesiladi. 60 soniyagacha.", "Сглаживает дрожание рук, края немного обрежутся. До 60 секунд."))
            Slide(tr("Kuchi", "Сила"), power, 1...6, { "\(Int($0.rounded()))" }) { power = $0 }
            apply { let s = Int(power.rounded()); m.bake(tr("Tahlil qilinmoqda", "Анализируем")) { try await Proc.stabilize($0, $1, strength: s, $2) } }
        }
    }
    @ViewBuilder private var person: some View {
        Label2(tr("Odam ajratiladi, orqa fon almashadi. Internet kerak emas.", "Человек отделяется, фон заменяется. Интернет не нужен."))
        Flow(gap: 12) { ForEach(Proc.backgrounds) { b in
            Button {
                if b.id == "image" {
                    let id = m.pid
                    m.pick.photos(1) { l in m.bake(tr("Rasm tayyorlanmoqda", "Готовим фото")) { pid, k, on in
                        let y = try await Media.importLayer(try await l[0].url(), id)
                        if y.kind != .image { throw AppError(tr("Fon uchun rasm tanlang", "Для фона выберите фото")) }
                        return try await Proc.background(pid, k, b, image: y.path, on)
                    } }
                } else { m.bake(tr("Odam ajratilmoqda", "Выделяем человека")) { try await Proc.background($0, $1, b, image: nil, $2) } }
            } label: { VStack(spacing: 4) { RoundedRectangle(cornerRadius: 13).fill(Color(b.color)).frame(width: 54, height: 54).overlay(RoundedRectangle(cornerRadius: 13).stroke(C.line)).overlay { if b.id == "image" { Image(systemName: "photo") } }; T(b.name.s, 12, C.dim) }.frame(width: 66) }.buttonStyle(Press())
        } }.padding(.horizontal, 16)
    }

    // MARK: Qatlam panellari
    @ViewBuilder private var text: some View {
        if let l = m.core.layer {
            let meme = l.kind == .meme
            TextField(tr("Matn kiriting", "Введите текст"), text: Binding(get: { txt }, set: { s in txt = s; if Kesma.captionNo(l) != nil, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { m.live { $0 = Kesma.caption($0, l.id, s) } } else { m.layer { $0.text = meme ? Meme.split($0).id + "|" + s : s } } }), axis: .vertical)
                .lineLimit(1...4).focused($typing).font(.system(size: 17)).padding(12).background(C.card, in: RoundedRectangle(cornerRadius: 12)).padding(.horizontal, 16)
                .onAppear { txt = meme ? Meme.split(l).caption : l.text; typing = true }
                .onChange(of: l.id) { txt = meme ? Meme.split(l).caption : l.text }
            if !meme {
                HStack(spacing: 6) { ForEach(["‘", "’", "«", "»", "—", "№"], id: \.self) { c in Button { txt += c; let s = txt; m.layer { $0.text = s } } label: { T(c, 17).frame(maxWidth: .infinity, minHeight: 42).background(C.card2, in: RoundedRectangle(cornerRadius: 10)) } } }.padding(.horizontal, 16)
                HStack(spacing: 10) { time(l, true); time(l, false) }.padding(.horizontal, 16)
            }
        }
    }
    private func time(_ l: Layer, _ s: Bool) -> some View {
        HStack(spacing: 0) {
            IconBtn("chevron.left", tr("0.1 s oldin", "на 0.1 с раньше")) { m.mutate { $0.trimLayer(l.id, left: s, by: -100_000); $0.done() } }
            VStack(spacing: 1) { T(s ? tr("Boshi", "Начало") : tr("Oxiri", "Конец"), 11, C.dim); T(fmtTime(s ? l.startUs : l.endUs, tenths: true), 14, bold: true).monospacedDigit() }.frame(maxWidth: .infinity)
            IconBtn("chevron.right", tr("0.1 s keyin", "на 0.1 с позже")) { m.mutate { $0.trimLayer(l.id, left: s, by: 100_000); $0.done() } }
        }.background(C.card, in: RoundedRectangle(cornerRadius: 12))
    }
    @ViewBuilder private var style: some View {
        if let l = m.core.layer {
            if l.kind == .text {
                KstRow(l: l) { s in m.layer { $0.kst = s; if !$0.textAnim.hasPrefix("k_") { $0.textAnim = "k_pop" }; $0.animIn = "none"; $0.animOut = "none" } }
                if !l.kst.isEmpty { Label2(tr("Rang", "Цвет")); Swatches(l.color) { c in m.layer { $0.color = c } }; Label2(tr("Oddiy uslublar", "Обычные стили")) }
            }
            ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 8) { ForEach(Style.all) { s in Button { m.layer { $0 = s.apply($0); $0.kst = ""; if $0.textAnim.hasPrefix("k_") { $0.textAnim = "none" } } } label: { StyleThumb(s: s) }.buttonStyle(Press()) } }.padding(.horizontal, 16) }
            Label2(tr("Shrift", "Шрифт"))
            Chips(items: Library.fontNames.enumerated().map { ($0.offset, $0.element.s) }, sel: l.font) { v in m.layer { $0.font = v } }
            Label2(tr("Rang", "Цвет"))
            Swatches(l.color) { c in m.layer { $0.color = c } }
            Flow {
                Chip(tr("Qalin", "Жирный"), l.bold) { m.layer { $0.bold.toggle() } }
                Chip(tr("Kursiv", "Курсив"), l.italic) { m.layer { $0.italic.toggle() } }
                Chip(tr("KATTA", "ЗАГЛАВНЫЕ"), l.caps) { m.layer { $0.caps.toggle() } }
                Chip(tr("Soya", "Тень"), l.shadow) { m.layer { $0.shadow.toggle() } }
                Chip([tr("Chapga", "Влево"), tr("Markazda", "По центру"), tr("O‘ngga", "Вправо")][min(2, max(0, l.align))], false) { m.layer { $0.align = ($0.align + 1) % 3 } }
            }.padding(.horizontal, 16)
            Switch(tr("Fon", "Фон"), l.bgOn) { v in m.layer { $0.bgOn = v } }
            if l.bgOn { Swatches(l.bgColor | Int32(bitPattern: 0xFF000000)) { c in m.layer { $0.bgColor = (c & 0xFFFFFF) | Int32(bitPattern: 0xE6000000) } } }
            Switch(tr("Kontur", "Контур"), l.outline) { v in m.layer { $0.outline = v } }
            if l.outline { Swatches(l.outlineColor) { c in m.layer { $0.outlineColor = c } } }
            if l.sub { row { Ghost(tr("Hamma subtitrga shu uslub", "Стиль для всех субтитров")) { m.mutate { c in c.done(); c.edit { p in for i in p.layers.indices where p.layers[i].sub { let o = p.layers[i]; var n = l; n.id = o.id; n.text = o.text; n.startUs = o.startUs; n.endUs = o.endUs; n.keys = []; p.layers[i] = n } } } } } }
        }
    }
    @ViewBuilder private var anim: some View {
        if let l = m.core.layer {
            Label2(tr("Kirish", "Появление"))
            NamedGrid(l: Looks.layerIn, sel: l.animIn) { v in m.layer { $0.animIn = v } }
            Label2(tr("Chiqish", "Исчезание"))
            NamedGrid(l: Looks.layerOut, sel: l.animOut) { v in m.layer { $0.animOut = v } }
            if l.kind == .text {
                Label2(tr("Matn effekti", "Эффект текста"))
                NamedGrid(l: l.kst.isEmpty ? Looks.textAnims : Looks.textAnimsK, sel: l.textAnim) { v in m.layer { $0.textAnim = v } }
                if l.textAnim == "karaoke" { Label2(tr("Karaoke rangi", "Цвет караоке")); Swatches(l.karaokeColor) { c in m.layer { $0.karaokeColor = c } } }
            }
        }
    }
    @ViewBuilder private var place: some View {
        if let l = m.core.layer {
            let k = Keys.at(l.keys, m.local, l.base)
            Slide(tr("O‘lcham", "Размер"), k.s, 0.1...5) { v in m.place { $0.s = v } }
            Slide(tr("Burilish", "Поворот"), k.r, -180...180, { "\(Int($0))°" }) { v in m.place { $0.r = v } }
            Slide(tr("Shaffoflik", "Непрозрачность"), k.o, 0...1) { v in m.place { $0.o = v } }
            Slide(tr("Gorizontal", "По горизонтали"), k.x, 0...1) { v in m.place { $0.x = v } }
            Slide(tr("Vertikal", "По вертикали"), k.y, 0...1) { v in m.place { $0.y = v } }
            row {
                Ghost(tr("O‘rtaga", "В центр")) { m.place { $0.x = 0.5; $0.y = 0.5 } }
                Ghost(tr("To‘liq kadr", "На весь кадр")) {
                    let a = m.p.aspect, w = a < 1 ? 2 : 2 * a, h = (a < 1 ? 2 / a : 2) / l.ratioHW
                    m.place { $0.x = 0.5; $0.y = 0.5; $0.r = 0; if l.media { $0.s = max(w, h) } }
                }
            }
        }
    }
    @ViewBuilder private var frame: some View {
        if let l = m.core.layer {
            Label2(tr("Shakl (niqob)", "Форма (маска)"))
            NamedGrid(l: Looks.masks, sel: l.mask) { v in m.layer { $0.mask = v } }
            Slide(tr("Ramka", "Рамка"), l.border, 0...0.12, { "\(Int($0 * 100))" }) { v in m.layer { $0.border = v } }
            if l.border > 0 { Swatches(l.borderColor) { c in m.layer { $0.borderColor = c } } }
        }
    }
    @ViewBuilder private var chroma: some View {
        if let l = m.core.layer {
            let green = Int32(bitPattern: 0xFF00FF00), blue = Int32(bitPattern: 0xFF0000FF)
            Switch(tr("Rangli fonni olib tashlash", "Убрать цветной фон"), l.chroma, tr("Yashil yoki ko‘k fonda olingan video uchun", "Для видео на зелёном или синем фоне")) { v in m.layer { $0.chroma = v } }
            Flow {
                Chip(tr("Yashil", "Зелёный"), l.chromaColor == green) { m.layer { $0.chroma = true; $0.chromaColor = green } }
                Chip(tr("Ko‘k", "Синий"), l.chromaColor == blue) { m.layer { $0.chroma = true; $0.chromaColor = blue } }
                Chip(tr("Avto aniqlash", "Определить"), false) { m.findKey() }
                Circle().fill(Color(l.chromaColor)).frame(width: 40, height: 40).overlay(Circle().stroke(C.line))
            }.padding(.horizontal, 16)
            Slide(tr("Sezgirlik", "Чувствительность"), l.chromaSim, 0.02...0.7) { v in m.layer { $0.chromaSim = v } }
            Slide(tr("Chet yumshoqligi", "Мягкость края"), l.chromaBlend, 0...0.5) { v in m.layer { $0.chromaBlend = v } }
        }
    }

    // MARK: Ovoz va subtitr
    @ViewBuilder private var audio: some View {
        if let a = m.core.audio {
            let mx = max(0.2, min(10, Double(a.durUs) / 2e6))
            Switch(tr("Yoqilgan", "Включено"), !a.muted) { v in m.audio { $0.muted = !v } }
            Slide(tr("Balandlik", "Громкость"), a.volume, 0...2) { v in m.audio { $0.volume = v } }
            Slide(tr("Ohista boshlash", "Плавное начало"), Double(a.fadeInUs) / 1e6, 0...mx, Slide.s) { v in m.audio { $0.fadeInUs = Us(v * 1e6) } }
            Slide(tr("Ohista tugatish", "Плавный конец"), Double(a.fadeOutUs) / 1e6, 0...mx, Slide.s) { v in m.audio { $0.fadeOutUs = Us(v * 1e6) } }
            Switch(tr("Bu nutq", "Это речь"), a.voice, tr("Shu yo‘lak yangraganda musiqa pasayadi", "Музыка становится тише под эту дорожку")) { v in m.audio { $0.voice = v } }
            Switch(tr("Gapirganda musiqa pasaysin", "Приглушать музыку под речь"), m.p.duck) { v in m.mutate { $0.edit(live: true) { $0.duck = v } } }
            Switch(tr("Shovqinni tozalash", "Очистка шума"), a.denoise) { v in m.audio { $0.denoise = v } }
            Compare(m: m)
        }
    }
    @ViewBuilder private var beat: some View {
        if let a = m.core.audio ?? m.p.audios.filter({ !$0.voice }).max(by: { $0.durUs < $1.durUs }) {
            Label2("♪ \(a.name): " + (a.beats.isEmpty ? tr("urishlar hali aniqlanmagan", "удары ещё не найдены") : tr("\(a.beats.count) ta urish", "ударов: \(a.beats.count)")))
            row {
                Ghost(a.beats.isEmpty ? tr("Urishlarni aniqlash", "Найти удары") : tr("Qayta aniqlash", "Найти заново"), wide: true) { m.findBeats(a) }
                Primary(tr("Kliplarni moslash", "Подогнать клипы"), enabled: !a.beats.isEmpty) { m.mutate { $0.done(); let n = Beats.fit($0.project, a); $0.commit(n) }; m.close(true); m.busy.say(tr("Kliplar musiqa urishlariga moslandi", "Клипы подогнаны под удары")) }
            }
        } else { Label2(tr("Avval musiqa qo‘shing", "Сначала добавьте музыку")) }
    }
    @ViewBuilder private var subs: some View {
        let s = m.p.layers.filter(\.sub).sorted { $0.startUs < $1.startUs }
        Flow {
            Ghost(tr("Qo‘lda qo‘shish", "Добавить вручную"), icon: "plus") { m.addText(sub: true) }
            Ghost(tr("Nutqdan avtomatik", "Из речи"), icon: "waveform.badge.mic") { m.open(.subAuto) }
            Ghost(tr("SRT / VTT ochish", "Открыть SRT / VTT"), icon: "folder") { m.openSubs() }
            if !s.isEmpty { Ghost(tr("SRT saqlash", "Сохранить SRT"), icon: "square.and.arrow.down") { m.saveSubs() }; Ghost(tr("Hammasini o‘chirish", "Удалить все"), color: C.bad) { m.mutate { $0.edit { $0.layers.removeAll(where: \.sub) } } } }
        }.padding(.horizontal, 16)
        ForEach(s) { l in
            Button { m.select(.layer(l.id)); m.player.seek(l.startUs + 1000); m.open(.text) } label: { HStack(spacing: 10) { T(fmtTime(l.startUs, tenths: true), 12, C.dim).monospacedDigit().frame(width: 60, alignment: .leading); T(l.text.replacingOccurrences(of: "\n", with: " "), 14, lines: 1); Spacer(minLength: 0); Image(systemName: "pencil").foregroundStyle(C.dim) }.padding(.horizontal, 18).frame(minHeight: 44).contentShape(Rectangle()) }.buttonStyle(Press())
        }
    }
}

private struct Compare: View {
    let m: EditorModel
    @ObservedObject private var ls = Listen.shared
    var body: some View { HStack(spacing: 8) { Ghost(tr("Oldin", "До"), icon: ls.now == "old" ? "stop.fill" : "play.fill", wide: true) { m.listen(false) }; Ghost(tr("Keyin", "После"), icon: ls.now == "new" ? "stop.fill" : "play.fill", wide: true) { m.listen(true) } }.padding(.horizontal, 16).padding(.vertical, 4) }
}

private struct RecordPanel: View {
    let m: EditorModel
    @ObservedObject var rec: Recorder
    var body: some View {
        Label2(tr("Ovoz vaqt belgisidan boshlab yoziladi, video birga ijro bo‘ladi. Aks-sado bo‘lmasligi uchun quloqchin taqing.", "Запись начнётся с метки, видео будет играть. Чтобы не было эха, наденьте наушники."))
        VStack(spacing: 8) {
            Button { m.toggleRecord() } label: { Image(systemName: rec.on ? "stop.fill" : "mic.fill").font(.system(size: 32)).foregroundStyle(rec.on ? Color.white : .black).frame(width: 82, height: 82).background(rec.on ? C.bad : .white, in: Circle()) }.buttonStyle(Press()).accessibilityLabel(rec.on ? tr("To‘xtatish", "Стоп") : tr("Yozish", "Запись"))
            T(rec.on ? fmtTime(rec.elapsed, tenths: true) : tr("Boshlash", "Начать"), 16, bold: true).monospacedDigit()
        }.frame(maxWidth: .infinity).padding(8)
    }
}

private struct FilterThumb: View {
    let u: URL, photo: Bool, at: Us, f: String
    @State private var i: CGImage?
    var body: some View { ZStack { C.card2; if let i { Image(decorative: i, scale: 1).resizable().scaledToFill().frame(width: 70, height: 84).clipped() } }.task(id: "\(u.lastPathComponent)\(at)\(f)") { i = await tinted(u, photo: photo, at: at, filter: f, side: 130) } }
}

private struct StyleThumb: View {
    let s: Style
    @State private var i: CGImage?
    var body: some View {
        ZStack { if let i { Image(decorative: i, scale: 3).resizable().scaledToFit() } else { T(s.name.s) } }.frame(height: 34).padding(.horizontal, 10).frame(minWidth: 80, minHeight: 52).background(Color(argb: 0xFF55595F), in: RoundedRectangle(cornerRadius: 12)).accessibilityLabel(s.name.s)
            .task { i = Art.text(s.apply(Layer(.text, text: s.name.s)), base: 1080, canvasW: 2000, s: 1) }
    }
}

private struct MemeCell: View {
    let q: Meme
    let go: () -> Void
    @State private var i: CGImage?
    var body: some View {
        Button(action: go) {
            VStack(spacing: 4) { ZStack { if let i { Image(decorative: i, scale: 1).resizable().scaledToFit() } }.frame(maxWidth: .infinity).frame(height: 74); T(q.name.s, 11, lines: 1) }.padding(6).background(C.card2, in: RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(Press())
        .task { let l = q.layer(at: 0, russian: Lang.shared.ru); i = MemeArt.render(l, width: 220, at: q.durUs * 55 / 100) }
    }
}
