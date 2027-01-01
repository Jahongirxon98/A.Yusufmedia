import AYCore
import SwiftUI

struct Tool: Identifiable {
    let icon: String, name: String
    var on = false, enabled = true, red = false
    let go: () -> Void
    var id: String { icon + name }
    init(_ i: String, _ n: String, on: Bool = false, enabled: Bool = true, red: Bool = false, go: @escaping () -> Void) { icon = i; name = n; self.on = on; self.enabled = enabled; self.red = red; self.go = go }
}

struct EditorScreen: View {
    @StateObject private var m: EditorModel
    @EnvironmentObject private var nav: Nav
    @Environment(\.scenePhase) private var phase
    @State private var ren = false
    @State private var name = ""
    init(_ p: Project) { _m = StateObject(wrappedValue: EditorModel(p)) }

    var body: some View {
        let p = m.p
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                IconBtn("chevron.left", tr("Orqaga", "Назад")) { leave() }
                Button { name = p.name; ren = true } label: { T(p.name, 15, bold: true, lines: 1).frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).contentShape(Rectangle()) }
                IconBtn("arrow.uturn.backward", tr("Bekor qilish", "Отменить"), enabled: m.core.canUndo) { m.mutate { $0.undo() } }
                IconBtn("arrow.uturn.forward", tr("Qaytarish", "Вернуть"), enabled: m.core.canRedo) { m.mutate { $0.redo() } }
                Button { m.pauseAndSave(); nav.go(.export(m.p, fromAuto: nil)) } label: { T(tr("Eksport", "Экспорт"), 15, p.clips.isEmpty ? C.off : .black, bold: true, lines: 1).padding(.horizontal, 16).frame(height: 42).background(p.clips.isEmpty ? C.card2 : .white, in: RoundedRectangle(cornerRadius: 12)) }
                    .buttonStyle(Press()).disabled(p.clips.isEmpty).padding(.leading, 4)
            }
            .padding(.leading, 4).padding(.trailing, 12).frame(height: 54)

            Group {
                if p.clips.isEmpty {
                    VStack(spacing: 6) { T(tr("Loyiha bo‘sh", "Проект пуст"), 17, bold: true); T(tr("Video yoki rasm qo‘shib boshlang", "Начните с видео или фото"), 13, C.dim); Primary(tr("Media qo‘shish", "Добавить медиа"), icon: "plus") { m.addMedia() }.frame(width: 220).padding(.top, 8) }
                } else { Stage(m: m, pl: m.player) }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity).padding(.horizontal, 6)

            Transport(m: m, pl: m.player)
            // Klaviatura ochilganda joy videoga qoladi
            if m.panel != .text { Timeline(m: m, pl: m.player).frame(height: m.panel == nil ? 206 : 100) }
            if let x = m.panel { PanelHost(m: m, x: x).background(C.panel.ignoresSafeArea(edges: .bottom)) } else { tools.background(C.panel.ignoresSafeArea(edges: .bottom)) }
        }
        .background(C.bg.ignoresSafeArea())
        .overlay { if let c = m.crop { CropView(job: c) { m.crop = nil } } }
        .busy(m.busy).picker(m.pick)
        .sheet(item: $m.sheet) { s in
            MusicSheet(start: s == .sfx ? 3 : 0, phone: { m.sheet = nil; m.phoneMusic() }, sfx: { x in m.sheet = nil; if let a = Library.shared.audio(sfx: x.id, at: m.t) { m.mutate { $0.add(audio: a) } } }) { t in m.sheet = nil; m.addMusic(Library.shared.audio(t)) }
        }
        .sheet(isPresented: Binding(get: { m.srt != nil }, set: { if !$0 { m.srt = nil } })) { if let u = m.srt { SaveFile(u: u) } }
        .alert(tr("Loyiha nomi", "Название проекта"), isPresented: $ren) {
            TextField("", text: $name)
            Button(tr("Saqlash", "Сохранить")) { let n = name.trimmingCharacters(in: .whitespaces); if !n.isEmpty { m.mutate { $0.edit { $0.name = n } } } }
            Button(tr("Bekor qilish", "Отмена"), role: .cancel) {}
        }
        .alert(tr("Mikrofon yopiq", "Микрофон закрыт"), isPresented: $m.micOff) {
            Button(tr("Sozlamani ochish", "Открыть настройки")) { if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) } }
            Button(tr("Audio fayl tanlash", "Выбрать аудиофайл")) { m.phoneMusic() }
            Button(tr("Yopish", "Закрыть"), role: .cancel) {}
        } message: { Text(tr("Ovozingizni vaqt belgisi turgan joyga yozish uchun mikrofon ruxsati kerak. Ruxsat bermasangiz, tayyor audio faylni qo‘shishingiz mumkin.", "Чтобы записать голос в точку метки, нужен доступ к микрофону. Без него можно добавить готовый аудиофайл.")) }
        .onChange(of: phase) { if phase != .active { if m.rec.on { m.toggleRecord() }; m.pauseAndSave() } }
        .onChange(of: m.player.playing) { UIApplication.shared.isIdleTimerDisabled = m.player.playing }
        .onDisappear { m.player.close(); Listen.shared.stop(); UIApplication.shared.isIdleTimerDisabled = false }
    }

    private func leave() {
        m.pauseAndSave()
        let q = m.p
        Task { await Media.writeCover(q); Media.prune(q) }
        nav.go(.home)
    }

    private var tools: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 0) {
                ForEach(list) { t in
                    Button(action: t.go) {
                        VStack(spacing: 5) {
                            Image(systemName: t.icon).font(.system(size: 20, weight: .medium)).frame(height: 24)
                            Text(t.name).font(.system(size: 11, weight: .medium)).lineLimit(2).multilineTextAlignment(.center).minimumScaleFactor(0.8).frame(height: 28, alignment: .top)
                        }
                        .foregroundStyle(!t.enabled ? C.off : t.red ? C.bad : C.text).frame(width: 72, height: 66)
                        .overlay(alignment: .topTrailing) { if t.on { Circle().fill(.white).frame(width: 7, height: 7).offset(x: -16, y: 2) } }.contentShape(Rectangle())
                    }
                    .buttonStyle(Press()).disabled(!t.enabled)
                }
            }
            .padding(.horizontal, 6)
        }
        .padding(.vertical, 4).id(m.core.sel.id.isEmpty ? "umumiy" : String(describing: m.core.sel).prefix(4).description)
    }

    private var list: [Tool] {
        let p = m.p
        if let k = m.core.clip, let i = m.core.clipIndex { return clipTools(p, k, i) }
        if let l = m.core.layer { return layerTools(p, l) }
        if let a = m.core.audio { return audioTools(a) }
        return [
            Tool("square.grid.2x2", tr("Shablon", "Шаблон"), on: Kesma.Pick.of(p.recipe) != nil) { m.needClip { m.open(.template) } }, Tool("plus.rectangle.on.rectangle", tr("Media", "Медиа")) { m.addMedia() }, Tool("textformat", tr("Matn", "Текст")) { m.addText() }, Tool("music.note", tr("Musiqa", "Музыка")) { m.player.pause(); m.sheet = .music }, Tool("mic", tr("Ovoz yozish", "Запись")) { m.record() },
            Tool("pip", "PiP") { m.needClip { m.addLayer { $0.cx = 0.7; $0.cy = 0.28; $0.scale = 0.8 } } }, Tool("face.smiling", tr("Stiker", "Стикер")) { m.needClip { m.open(.sticker(false)) } }, Tool("theatermasks", tr("Memlar", "Мемы")) { m.needClip { m.open(.meme) } }, Tool("snowflake.circle", tr("Bezak", "Декор")) { m.needClip { m.open(.bezak(false)) } }, Tool("speaker.wave.3", tr("Tovushlar", "Звуки")) { m.needClip { m.player.pause(); m.sheet = .sfx } },
            Tool("captions.bubble", tr("Subtitr", "Субтитры")) { m.needClip { m.open(.subs) } }, Tool("sparkles", tr("Uslublar", "Стили")) { m.needClip { m.open(.quick) } }, Tool("aspectratio", tr("Format", "Формат")) { m.open(.ratio) }, Tool("square.filled.on.square", tr("Fon", "Фон")) { m.open(.bg) },
            Tool("metronome", tr("Ritm", "Ритм")) { m.needClip { m.open(.beat) } }, Tool("rectangle.split.2x2", tr("Kollaj", "Коллаж")) { m.open(.collage) }, Tool("seal", tr("Logotip", "Логотип")) { m.needClip { m.addLayer { $0.pin = $0.kind == .image; $0.cx = 0.84; $0.cy = 0.08; $0.scale = 0.35; $0.opacity = 0.85 } } }, Tool("photo", tr("Muqova", "Обложка")) { m.needClip { m.open(.cover) } },
            Tool("folder", tr("Fayldan", "Из файлов")) { m.addMediaFiles() },
        ]
    }
    private func clipTools(_ p: Project, _ k: Clip, _ i: Int) -> [Tool] {
        let v = !k.isPhoto, s = v && k.hasAudio
        var r = [Tool("scissors", tr("Bo‘lish", "Разделить")) { m.split() }]
        r.append(v ? Tool("speedometer", tr("Tezlik", "Скорость"), on: k.speed != 1) { m.open(.speed) } : Tool("timer", tr("Davomiylik", "Длительность")) { m.open(.photo) })
        if v { r.append(Tool(k.muted ? "speaker.slash" : "speaker.wave.2", tr("Ovoz", "Звук")) { m.open(.volume) }) }
        r += [
            Tool("arrow.up.left.and.down.right.magnifyingglass", tr("Joylash", "Кадр")) { m.open(.fit) }, Tool("crop", tr("Kesish", "Обрезка"), on: k.cropW < 1 || k.cropH < 1) { m.startCrop() },
            Tool("diamond", Keys.near(k.keys, m.local) != nil ? tr("Kalitni o‘chir", "Убрать ключ") : tr("Kalit kadr", "Ключ"), on: !k.keys.isEmpty) { m.toggleKey() },
            Tool("camera.filters", tr("Rang", "Цвет"), on: k.filter != "none") { m.open(.filter) }, Tool("slider.horizontal.3", tr("Sozlash", "Настройка"), on: k.adjust != Adjust()) { m.open(.adjust) }, Tool("wand.and.rays", tr("Effekt", "Эффект"), on: k.effect != "none") { m.open(.effect) }, Tool("move.3d", tr("Harakat", "Движение"), on: k.motion != "none") { m.open(.motion) },
            Tool("rectangle.2.swap", tr("O‘tish", "Переход"), on: k.transition != "none") { m.open(.transition(k.id)) }, Tool("arrow.left.arrow.right", tr("Almashtirish", "Заменить")) { m.replace() }, Tool("plus.square.on.square", tr("Nusxa", "Копия")) { m.mutate { $0.duplicate() } }, Tool("snowflake", tr("Muzlatish", "Стоп-кадр")) { m.freeze() },
        ]
        if v {
            r += [Tool("backward", tr("Teskari", "Реверс")) { m.bake(tr("Teskari qilinmoqda", "Разворачиваем")) { try await Proc.reverse($0, $1, $2) } }, Tool("chart.xyaxis.line", tr("Tezlashish", "Ускорение")) { m.open(.curve) }, Tool("tortoise", tr("Silliq sekin", "Плавный слоу")) { m.open(.slow) },
                  Tool("gyroscope", tr("Titroqni olish", "Стабилизация"), on: !k.origPath.isEmpty) { m.open(.stable) }, Tool("person.crop.rectangle", tr("Odam foni", "Фон человека")) { m.open(.person) }, Tool("eye.slash", tr("Yuzni yashirish", "Скрыть лицо")) { m.open(.face) }]
        }
        if s { r += [Tool("waveform", tr("Ovoz effekti", "Эффект голоса"), on: k.audioFx != "none") { m.open(.voiceFx) }, Tool("waveform.path.badge.minus", tr("Jimlikni kesish", "Убрать паузы")) { m.open(.silence) }, Tool("waveform.badge.plus", tr("Ovozni ajratish", "Отделить звук")) { m.detach() }] }
        r += [Tool("arrow.left", tr("Chapga", "Влево"), enabled: i > 0) { m.mutate { $0.move(i, i - 1) } }, Tool("arrow.right", tr("O‘ngga", "Вправо"), enabled: i < p.clips.count - 1) { m.mutate { $0.move(i, i + 1) } }, Tool("trash", tr("O‘chirish", "Удалить"), red: true) { m.mutate { $0.delete() } }]
        return r
    }
    private func layerTools(_ p: Project, _ l: Layer) -> [Tool] {
        let tx = l.kind == .text, vd = l.kind == .video
        var r: [Tool] = []
        if l.kind == .bezak {
            return [Tool("snowflake.circle", tr("Boshqa bezak", "Другой декор")) { m.open(.bezak(true)) },
                    Tool("arrow.right.to.line", tr("Boshi shu yer", "Начать здесь"), enabled: !l.pin) { m.mutate { $0.trimLayer(l.id, left: true, by: m.t - l.startUs); $0.done() } },
                    Tool("arrow.left.to.line", tr("Oxiri shu yer", "Закончить здесь"), enabled: !l.pin) { m.mutate { $0.trimLayer(l.id, left: false, by: m.t - l.endUs); $0.done() } },
                    Tool("pin", tr("Butun video", "Всё видео"), on: l.pin) { m.mutate { $0.editLayer { $0.pin.toggle() } } },
                    Tool("trash", tr("O‘chirish", "Удалить"), red: true) { m.mutate { $0.delete() } }]
        }
        if tx || l.kind == .meme { r.append(Tool("pencil", tr("Yozuv", "Надпись")) { m.open(.text) }) }
        if l.kind == .emoji { r.append(Tool("face.smiling", tr("Boshqa stiker", "Другой стикер")) { m.open(.sticker(true)) }) }
        if tx { r.append(Tool("paintbrush", tr("Uslub", "Стиль")) { m.open(.style) }) }
        r += [Tool("move.3d", tr("Joylashuv", "Положение")) { m.open(.place) }, Tool("sparkles.rectangle.stack", tr("Animatsiya", "Анимация"), on: l.animIn != "none" || l.animOut != "none" || l.textAnim != "none") { m.open(.anim) }]
        if l.media { r += [Tool("crop", tr("Kesish", "Обрезка")) { m.startCrop() }, Tool("seal", tr("Ramka va shakl", "Рамка и форма"), on: l.mask != "none" || l.border > 0) { m.open(.frame) }, Tool("drop.halffull", tr("Fonni olish", "Хромакей"), on: l.chroma) { m.open(.chroma) }] }
        if vd, l.hasAudio { r.append(Tool("speaker.wave.2", tr("Ovoz", "Звук")) { m.open(.audio) }) }
        if vd { r.append(Tool("speedometer", tr("Tezlik", "Скорость"), on: l.speed != 1) { m.open(.layerSpeed) }) }
        if l.media { r.append(Tool("square.on.square.intersection.dashed", tr("Aralashtirish", "Смешивание"), on: l.blend != "normal") { m.open(.blend) }) }
        r.append(Tool("diamond", Keys.near(l.keys, m.local) != nil ? tr("Kalitni o‘chir", "Убрать ключ") : tr("Kalit kadr", "Ключ"), on: !l.keys.isEmpty) { m.toggleKey() })
        if !l.pin { r.append(Tool("scissors", tr("Bo‘lish", "Разделить")) { m.split() }) }
        r += [Tool("square.2.layers.3d.top.filled", tr("Oldinga", "Вперёд"), enabled: p.layers.last?.id != l.id) { m.mutate { $0.order(up: true) } }, Tool("square.2.layers.3d.bottom.filled", tr("Orqaga", "Назад"), enabled: p.layers.first?.id != l.id) { m.mutate { $0.order(up: false) } }]
        if !l.pin {
            r += [Tool("arrow.right.to.line", tr("Boshi shu yer", "Начать здесь")) { m.mutate { $0.trimLayer(l.id, left: true, by: m.t - l.startUs); $0.done() } }, Tool("arrow.left.to.line", tr("Oxiri shu yer", "Закончить здесь")) { m.mutate { $0.trimLayer(l.id, left: false, by: m.t - l.endUs); $0.done() } }]
        }
        if !vd { r.append(Tool("pin", tr("Butun video", "Всё видео"), on: l.pin) { m.mutate { $0.editLayer { $0.pin.toggle() } } }) }
        r.append(Tool("plus.square.on.square", tr("Nusxa", "Копия")) { m.mutate { $0.duplicate() } })
        if l.media { r.append(Tool("arrow.left.arrow.right", tr("Almashtirish", "Заменить")) { m.replace() }) }
        r.append(Tool("trash", tr("O‘chirish", "Удалить"), red: true) { m.mutate { $0.delete() } })
        return r
    }
    private func audioTools(_ a: AudioTrack) -> [Tool] {
        [Tool("speaker.wave.2", tr("Ovoz", "Звук")) { m.open(.audio) }, Tool("scissors", tr("Bo‘lish", "Разделить")) { m.split() }, Tool("waveform", tr("Effekt", "Эффект"), on: a.audioFx != "none") { m.open(.audioFx) }, Tool("metronome", tr("Ritm", "Ритм"), on: !a.beats.isEmpty) { m.open(.beat) },
         Tool("arrow.right.to.line", tr("Shu yerdan", "Отсюда")) { let x = m.t; m.mutate { $0.editAudio { $0.startUs = x } } }, Tool("plus.square.on.square", tr("Nusxa", "Копия")) { m.mutate { $0.duplicate() } }, Tool("trash", tr("O‘chirish", "Удалить"), red: true) { m.mutate { $0.delete() } }]
    }
}

struct Transport: View {
    @ObservedObject var m: EditorModel
    @ObservedObject var pl: Player
    var body: some View {
        HStack(spacing: 0) {
            T("\(fmtTime(pl.t, tenths: true)) / \(fmtTime(m.p.totalUs, tenths: true))", 13, C.dim, lines: 1).monospacedDigit().frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 10)
            Button { pl.toggle() } label: { Image(systemName: pl.playing ? "pause.fill" : "play.fill").font(.system(size: 24)).frame(width: 54, height: 48).contentShape(Rectangle()) }.accessibilityLabel(pl.playing ? tr("Pauza", "Пауза") : tr("Ijro", "Играть"))
            HStack(spacing: 0) {
                Spacer()
                if m.core.sel != .none { IconBtn("plus.square.on.square", tr("Nusxa", "Копия")) { m.mutate { $0.duplicate() } }; IconBtn("trash", tr("O‘chirish", "Удалить")) { m.mutate { $0.delete() } } }
            }
            .frame(maxWidth: .infinity)
        }
        .frame(height: 48).padding(.horizontal, 6)
    }
}

/// Ko‘rish oynasi: barmoq bilan surish, kattalashtirish, burish.
struct Stage: View {
    @ObservedObject var m: EditorModel
    @ObservedObject var pl: Player
    @State private var drag = CGSize.zero
    @State private var zoom = 1.0
    @State private var turn = 0.0

    var body: some View {
        GeometryReader { g in
            let a = m.p.aspect, w = min(g.size.width, g.size.height * a), h = w / a
            ZStack {
                PlayerView(player: pl.av).frame(width: w, height: h).background(Color.black)
                if let s = box(w, h) {
                    Rectangle().stroke(Color.white, lineWidth: 1.5).frame(width: s.size.width, height: s.size.height).rotationEffect(.degrees(s.deg)).position(x: s.at.x, y: s.at.y).frame(width: w, height: h).allowsHitTesting(false)
                }
                if let x = pl.missing.first { lost(x) } else if let e = pl.error { T(e, 13, C.bad).multilineTextAlignment(.center).padding(16).background(.black.opacity(0.8), in: RoundedRectangle(cornerRadius: 12)).padding(20) }
            }
            .frame(width: w, height: h).clipped().contentShape(Rectangle())
            .gesture(SpatialTapGesture().onEnded { tap($0.location, w, h) })
            .simultaneousGesture(DragGesture(minimumDistance: 6).onChanged { v in move(CGSize(width: v.translation.width - drag.width, height: v.translation.height - drag.height), w, h); drag = v.translation }.onEnded { _ in drag = .zero; end() })
            .simultaneousGesture(MagnifyGesture().onChanged { v in scale(v.magnification / zoom); zoom = v.magnification }.onEnded { _ in zoom = 1; end() })
            .simultaneousGesture(RotateGesture().onChanged { v in rotate(v.rotation.degrees - turn); turn = v.rotation.degrees }.onEnded { _ in turn = 0; end() })
            .frame(width: g.size.width, height: g.size.height)
        }
    }
    private func lost(_ path: String) -> some View {
        let n = m.p.clips.first { $0.path == path }?.name ?? m.p.audios.first { $0.path == path }?.name ?? m.p.layers.first { $0.path == path }?.text ?? path
        return VStack(spacing: 8) { Image(systemName: "questionmark.folder").font(.system(size: 28)); T(tr("Fayl topilmadi: \(n)", "Файл не найден: \(n)"), 14, bold: true).multilineTextAlignment(.center); Ghost(tr("Qayta bog‘lash", "Привязать заново")) { m.relink(path) } }.padding(18).background(.black.opacity(0.85), in: RoundedRectangle(cornerRadius: 16)).padding(20)
    }

    private func rect(_ l: Layer, _ w: CGFloat, _ h: CGFloat) -> (at: CGPoint, size: CGSize, deg: Double) {
        let k = Keys.at(l.keys, pl.t - m.p.start(l), l.base), s = Art.size(l, base: min(w, h), canvasW: w, s: k.s)
        return (CGPoint(x: k.x * w, y: k.y * h), s, k.r)
    }
    private func box(_ w: CGFloat, _ h: CGFloat) -> (at: CGPoint, size: CGSize, deg: Double)? {
        guard let l = m.core.layer, pl.t >= m.p.start(l), pl.t < m.p.end(l) else { return nil }
        return rect(l, w, h)
    }
    private func tap(_ q: CGPoint, _ w: CGFloat, _ h: CGFloat) {
        for l in m.p.layers.reversed() where pl.t >= m.p.start(l) && pl.t < m.p.end(l) {
            let r = rect(l, w, h), a: Double = -r.deg * .pi / 180, dx = Double(q.x - r.at.x), dy = Double(q.y - r.at.y)
            let ca: Double = cos(a), sa: Double = sin(a), x = dx * ca - dy * sa, y = dx * sa + dy * ca
            if abs(x) <= max(22, r.size.width / 2), abs(y) <= max(22, r.size.height / 2) { if m.core.sel != .layer(l.id) { m.mutate { $0.done() }; m.panel = nil; m.select(.layer(l.id)) }; return }
        }
        if m.panel != nil { return }
        if m.core.sel != .none { m.select(.none) } else { pl.toggle() }
    }
    private func move(_ d: CGSize, _ w: CGFloat, _ h: CGFloat) {
        let dx = d.width / w, dy = d.height / h
        if m.core.layer != nil {
            m.place { k in
                var x = k.x + dx, y = k.y + dy
                // Markazga yaqin kelsa yopishadi
                if abs(x - 0.5) < 0.006 { x = 0.5 }
                if abs(y - 0.5) < 0.004 { y = 0.5 }
                k.x = min(1.3, max(-0.3, x))
                k.y = min(1.3, max(-0.3, y))
            }
        } else if m.core.clip != nil { m.place { $0.x = min(1.5, max(-1.5, $0.x + dx)); $0.y = min(1.5, max(-1.5, $0.y + dy)) } }
    }
    private func scale(_ z: Double) { if m.core.layer != nil { m.place { $0.s = min(8, max(0.05, $0.s * z)) } } else if m.core.clip != nil { m.place { $0.s = min(8, max(0.2, $0.s * z)) } } }
    private func rotate(_ d: Double) { if m.core.layer != nil { m.place { $0.r += d } } }
    private func end() { if m.panel == nil { m.mutate { $0.done() } } }
}
