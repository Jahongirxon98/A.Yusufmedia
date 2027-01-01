import AYCore
import SwiftUI
import UniformTypeIdentifiers

enum Panel: Hashable {
    case speed, volume, fit, filter, adjust, effect, motion, transition(String), bg, ratio, photo, voiceFx, curve, slow, stable, face, person, silence
    case text, style, anim, place, frame, blend, chroma, audio, audioFx, layerSpeed, cover, beat, subs, subAuto, quick, collage, sticker(Bool), meme, record, template, captions, bezak(Bool)
}
enum EditorSheet: Int, Identifiable { case music, sfx; var id: Int { rawValue } }

@MainActor
final class EditorModel: ObservableObject {
    @Published private(set) var core: EditorCore
    @Published var panel: Panel?
    @Published var sheet: EditorSheet?
    @Published var crop: CropJob?
    @Published var micOff = false
    @Published var srt: URL?
    @Published var comparing = false
    let player = Player(), busy = Busy(), pick = Picker(), rec = Recorder()
    private var saving: Task<Void, Never>?

    struct CropJob: Identifiable { let id = UUID(); let image: CGImage, l: Double, t: Double, r: Double, b: Double; let done: (Double, Double, Double, Double) -> Void }

    init(_ p: Project) {
        core = EditorCore(p)
        player.set(p)
    }
    var p: Project { core.project }
    var pid: String { core.project.id }
    var t: Us { player.t }
    var local: Us { core.local(player.t) }
    func url(_ path: String) -> URL { Media.url(pid, path) }

    // MARK: O‘zgartirish
    func mutate(_ f: (inout EditorCore) -> Void) {
        let v = core.version
        f(&core)
        if core.version != v { player.set(core.project); save() }
    }
    /// Qoralama: tahrirdan 0.7 soniya keyin yoziladi.
    private func save() {
        saving?.cancel()
        saving = Task {
            try? await Task.sleep(nanoseconds: 700_000_000)
            if Task.isCancelled { return }
            write()
        }
    }
    func write() { do { try Media.save(core.project) } catch { busy.say(tr("Qoralamani saqlab bo‘lmadi: xotirani tekshiring", "Черновик не сохранён: проверьте память")) } }
    func pauseAndSave() {
        player.pause()
        mutate { $0.done() }
        saving?.cancel()
        write()
        let q = p
        Task { await Media.writeCover(q) }
    }
    func clip(_ f: (inout Clip) -> Void) { mutate { $0.editClip(live: true, nil, f) } }
    func layer(_ f: (inout Layer) -> Void) { mutate { $0.editLayer(live: true, nil, f) } }
    func audio(_ f: (inout AudioTrack) -> Void) { mutate { $0.editAudio(live: true, nil, f) } }
    func place(_ f: (inout Key) -> Void) { let x = t; mutate { $0.place(live: true, at: x, f) } }
    func allClips(_ f: (inout Clip) -> Void) { mutate { c in c.done(); c.edit { p in for i in p.clips.indices { f(&p.clips[i]) } } }; busy.say(tr("Hamma klipga qo‘yildi", "Применено ко всем клипам")) }
    func select(_ s: Sel) { core.sel = s }

    func open(_ x: Panel) { mutate { $0.done() }; Listen.shared.stop(); comparing = false; panel = x }
    func close(_ ok: Bool) {
        mutate { if ok && !comparing { $0.done() } else { $0.revert() } }
        panel = nil
        comparing = false
        Listen.shared.stop()
    }
    func needClip(_ f: () -> Void) { if p.clips.isEmpty { busy.say(tr("Avval video yoki rasm qo‘shing", "Сначала добавьте видео или фото")) } else { f() } }
    func split() { let x = t; var ok = false; mutate { ok = $0.split(at: x) }; if !ok { busy.say(tr("Vaqt belgisini bo‘lak ichiga qo‘ying", "Поставьте метку внутрь фрагмента")) } }
    func toggleKey() { let x = t; var on = false; mutate { on = $0.toggleKey(at: x) }; if on { busy.say(tr("Kalit qo‘yildi. Boshqa vaqtga o‘tib, kadrni barmoq bilan suring", "Ключ поставлен. Перейдите к другому моменту и сдвиньте кадр")) } }

    // MARK: Fayl qo‘shish
    func importClips(_ l: [Picker.Pick], _ done: @escaping @MainActor ([Clip]) -> Void) {
        let id = pid
        busy.run(tr("Fayllar qo‘shilmoqda", "Добавляем файлы")) { [self] on in
            final class Bag { var c: [Clip] = [] }
            let g = Bag()
            let bad = try await importMany(l, id, on) { g.c.append($0) }
            await MainActor.run { if !g.c.isEmpty { done(g.c) }; if !bad.isEmpty { busy.error = bad.joined(separator: "\n") } }
        }
    }
    func addMedia() { player.pause(); pick.photos(50) { [self] l in importClips(l) { c in let x = self.t; self.mutate { $0.add(clips: c, at: x) } } } }
    func addMediaFiles() { player.pause(); pick.docs([.movie, .image], many: true) { [self] l in importClips(l) { c in let x = self.t; self.mutate { $0.add(clips: c, at: x) } } } }

    func addLayer(_ f: @escaping (inout Layer) -> Void) {
        player.pause()
        pick.photos(1) { [self] l in
            let id = pid
            busy.run(tr("Fayl qo‘shilmoqda", "Добавляем файл")) { [self] _ in
                let q = try await Media.importLayer(try await l[0].url(), id)
                await MainActor.run { put(q, f) }
            }
        }
    }
    private func put(_ q: Layer, _ f: (inout Layer) -> Void) {
        var l = q
        let (a, b) = core.span(at: t)
        l.startUs = a
        l.endUs = l.kind == .video ? min(max(p.totalUs, a + second), a + l.srcDurUs) : b
        f(&l)
        mutate { $0.add(layer: l) }
    }
    func addMemeVideo() {
        player.pause()
        pick.photos(1) { [self] l in
            let id = pid
            busy.run(tr("Mem qo‘shilmoqda", "Добавляем мем")) { [self] _ in
                let q = try await Media.importLayer(try await l[0].url(), id)
                var key: Int32?
                if q.kind == .video, let i = await Thumbs.shared.frame(Media.url(id, q.path), photo: false, at: q.srcDurUs / 3, side: 120) { key = Self.autoKey(i) }
                let k = key
                await MainActor.run { put(q) { $0.scale = 1.4; if let k { $0.chroma = true; $0.chromaColor = k } }; panel = nil }
            }
        }
    }
    static func autoKey(_ i: CGImage) -> Int32? {
        let w = min(120, i.width), h = max(1, i.height * w / max(1, i.width))
        var b = [UInt8](repeating: 0, count: w * h * 4)
        b.withUnsafeMutableBytes { p in
            CGContext(data: p.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)?.draw(i, in: CGRect(x: 0, y: 0, width: w, height: h))
        }
        var px: [(r: Int, g: Int, b: Int)] = []
        for x in stride(from: 0, to: w, by: 3) { for y in [1, h / 6, h / 3] { let k = (y * w + x) * 4; px.append((Int(b[k]), Int(b[k + 1]), Int(b[k + 2]))) } }
        return ColorMath.autoKey(px)
    }
    func findKey() {
        guard let l = core.layer else { return }
        let u = url(l.path), at = l.inUs + Us(Double(local) * l.speed)
        Task {
            if let i = await Thumbs.shared.frame(u, photo: l.kind == .image, at: at, side: 120), let c = Self.autoKey(i) { layer { $0.chroma = true; $0.chromaColor = c }; busy.say(tr("Fon rangi aniqlandi", "Цвет фона определён")) } else { busy.say(tr("Bir xil yashil yoki ko‘k fon topilmadi", "Ровный зелёный или синий фон не найден")) }
        }
    }

    /// Rolikni shablon bo‘yicha qayta yig‘adi; qo‘lda qo‘shilgan yozuv va ovozlar qoladi.
    func applyTemplate(_ k: Kesma.Pick) {
        mutate { $0.done() }
        let cur = p
        player.pause()
        busy.run(tr("Shablon qo‘yilmoqda", "Применяем шаблон")) { [self] on in
            let md = await Library.shared.media(cur.id, Kesma.sources(cur), on)
            guard let q = Library.shared.build(k, media: md, name: cur.name, ratio: cur.ratio, keep: cur) else { return }
            await MainActor.run { select(.none); mutate { $0.edit { $0 = q } }; player.seek(0); player.play() }
        }
    }
    func live(_ f: (inout Project) -> Void) { mutate { $0.edit(live: true, f) } }
    func addBezak(_ id: String, edit: Bool) {
        let x = t
        mutate { c in
            if edit { c.editLayer { $0.text = id } } else { let (a, b) = c.span(at: x); var l = Layer(.bezak, text: id, start: a, end: max(b, min(c.project.totalUs, a + 5 * second))); l.beat = 0.5; c.add(layer: l) }
        }
        panel = nil
    }
    func addText(sub: Bool = false) {
        needClip {
            let (a, b) = core.span(at: t)
            var l: Layer
            if sub { l = Subs.layer(Cue(a, b, tr("Subtitr", "Субтитр")), like: p.layers.last { $0.sub }) } else { l = Layer(.text, text: tr("Matn", "Текст"), start: a, end: b); l.scale = 1.4 }
            mutate { $0.add(layer: l) }
            open(.text)
        }
    }
    func addSticker(_ e: String) {
        let (a, b) = core.span(at: t)
        var l = Layer(.emoji, text: e, start: a, end: b)
        l.animIn = "pop"
        mutate { $0.add(layer: l) }
        panel = nil
        player.seek(t + 400_000)
    }
    func addMeme(_ m: Meme) {
        let at = core.span(at: t).0, l = m.layer(at: at, russian: Lang.shared.ru), a = Library.shared.audio(sfx: m.sfx, at: at)
        mutate { c in c.edit { $0.layers.append(l); if let a { $0.audios.append(a) } }; c.sel = .layer(l.id) }
        panel = nil
        player.seek(at)
        player.play()
    }
    func addMusic(_ a: AudioTrack) { var b = a; if p.totalUs > 0 { b.outUs = min(b.srcDurUs, p.totalUs) }; mutate { $0.add(audio: b) } }
    func phoneMusic() {
        player.pause()
        pick.docs([.audio, .movie]) { [self] l in
            let id = pid
            busy.run(tr("Audio qo‘shilmoqda", "Добавляем аудио")) { [self] _ in let a = try await Media.importAudio(try await l[0].url(), id); await MainActor.run { addMusic(a) } }
        }
    }
    func relink(_ old: String) {
        let id = pid
        if p.audios.contains(where: { $0.path == old }) {
            pick.docs([.audio, .movie]) { [self] l in busy.run(tr("Bog‘lanmoqda", "Привязываем")) { [self] _ in let a = try await Media.importAudio(try await l[0].url(), id); await MainActor.run { mutate { $0.relink(old, audio: a) } } } }
            return
        }
        pick.photos(1) { [self] l in
            let c = p.clips.contains { $0.path == old }, y = p.layers.contains { $0.path == old }
            busy.run(tr("Bog‘lanmoqda", "Привязываем")) { [self] _ in
                let u = try await l[0].url(), k = c ? try await Media.importVisual(u, id) : nil, q = y ? try await Media.importLayer(u, id) : nil
                await MainActor.run { mutate { $0.relink(old, clip: k, layer: q) } }
            }
        }
    }
    func replace() {
        let id = pid
        player.pause()
        if let k = core.clip {
            pick.photos(1) { [self] l in
                busy.run(tr("Almashtirilmoqda", "Заменяем")) { [self] _ in
                    let c = try await Media.importVisual(try await l[0].url(), id)
                    try await MainActor.run {
                        guard let i = p.clips.firstIndex(where: { $0.id == k.id }) else { return }
                        do { let r = try Auto.replace(p, i, c); mutate { $0.commit(r) } } catch CoreError.tooShort(let n) { throw AppError(tr("Bu video bo‘lakdan qisqa: \(fmtTime(n, tenths: true)) kerak", "Видео короче фрагмента: нужно \(fmtTime(n, tenths: true))")) }
                    }
                }
            }
        } else if let o = core.layer {
            pick.photos(1) { [self] l in
                busy.run(tr("Almashtirilmoqda", "Заменяем")) { [self] _ in
                    let n = try await Media.importLayer(try await l[0].url(), id)
                    await MainActor.run {
                        mutate { $0.editLayer(o.id) { x in
                            x.kind = n.kind; x.path = n.path; x.text = n.text; x.vw = n.vw; x.vh = n.vh; x.srcDurUs = n.srcDurUs; x.hasAudio = n.hasAudio; x.inUs = 0
                            if n.kind == .video { x.endUs = min(x.endUs, x.startUs + Us(Double(n.srcDurUs) / x.speed)) }
                            x.cropL = 0; x.cropT = 0; x.cropR = 1; x.cropB = 1
                        } }
                    }
                }
            }
        }
    }

    // MARK: Og‘ir amallar
    func bake(_ title: String, _ f: @escaping (_ pid: String, _ k: Clip, _ on: @escaping OnP) async throws -> Clip) {
        guard let k = core.clip else { return }
        player.pause()
        mutate { $0.done() }
        panel = nil
        let id = pid
        busy.run(title) { [self] on in
            let r = try await f(id, k, on)
            await MainActor.run {
                var n = r
                n.transition = k.transition
                n.transUs = k.transUs
                n.keys = r.durUs == k.durUs ? k.keys : []
                mutate { $0.editClip(k.id) { $0 = n }; $0.sel = .clip(n.id) }
                busy.say(tr("Tayyor. Yoqmasa, orqaga qaytaring", "Готово. Не понравилось — отмените"))
            }
        }
    }
    func freeze() {
        guard let k = core.clip, let s = p.segs.first(where: { $0.clip.id == k.id }) else { return }
        let lt = local, at = k.inUs + Us(Double(lt) * k.speed), id = pid
        player.pause()
        busy.run(tr("Kadr to‘xtatilmoqda", "Делаем стоп-кадр")) { [self] _ in
            let f = try await Proc.freeze(id, k, at: at)
            await MainActor.run {
                mutate { c in
                    // Bo‘lish va kadr qo‘shish bitta amal bo‘lib qaytariladi
                    var tmp = c
                    let ok = tmp.split(at: s.startUs + lt)
                    var q = tmp.project
                    let j = ok ? q.clips.firstIndex { $0.id == tmp.sel.id } ?? s.index + 1 : lt < k.durUs / 2 ? s.index : s.index + 1
                    q.clips.insert(f, at: j)
                    c.commit(q)
                    c.sel = .clip(f.id)
                }
            }
        }
    }
    func detach() {
        guard let k = core.clip, let s = p.segs.first(where: { $0.clip.id == k.id }) else { return }
        let id = pid
        busy.run(tr("Ovoz ajratilmoqda", "Отделяем звук")) { [self] _ in
            var a = try await Proc.detach(id, k)
            a.startUs = s.startUs
            let b = a
            await MainActor.run { mutate { c in c.edit { p in if let i = p.clips.firstIndex(where: { $0.id == k.id }) { p.clips[i].muted = true }; p.audios.append(b) }; c.sel = .audio(b.id) } }
        }
    }
    func cutSilence(_ db: Double, _ sec: Double) {
        guard let k = core.clip else { return }
        close(true)
        let id = pid
        busy.run(tr("Jim joylar qidirilmoqda", "Ищем паузы")) { [self] _ in
            let r = try await Proc.cutSilence(id, k, db: db, minUs: Us(sec * 1e6))
            await MainActor.run {
                if r.count == 1, r[0] == k { busy.say(tr("Jim joy topilmadi", "Пауз не найдено")); return }
                mutate { $0.edit { p in if let i = p.clips.firstIndex(where: { $0.id == k.id }) { p.clips.replaceSubrange(i...i, with: r) } } }
                let cut = fmtTime(k.durUs - r.reduce(0) { $0 + $1.durUs }, tenths: true)
                busy.say(tr("\(cut) jimlik kesildi", "Вырезано пауз: \(cut)"))
            }
        }
    }
    func collage(_ l: CollageLayout) {
        pick.photos(l.cells.count) { [self] x in
            importClips(x) { c in
                let z = self.p.size(1080), id = self.pid
                Task { @MainActor in
                    // Avvalgi jarayon yopilgach boshlanadi
                    try? await Task.sleep(nanoseconds: 100_000_000)
                    self.busy.run(tr("Kollaj yig‘ilmoqda", "Собираем коллаж")) { [self] on in
                        let r = try await Proc.collage(id, l, c, aspect: (z.w, z.h), on)
                        await MainActor.run { let x = t; mutate { $0.add(clips: [r], at: x) }; panel = nil }
                    }
                }
            }
        }
    }
    func startCrop() {
        player.pause()
        let k = core.clip, l = core.layer
        guard let path = k?.path ?? l?.path else { return }
        let photo = k?.isPhoto ?? (l?.kind == .image), at = k.map { $0.inUs + Us(Double(local) * $0.speed) } ?? l!.inUs + Us(Double(local) * l!.speed), u = url(path)
        Task {
            guard let i = await Thumbs.shared.frame(u, photo: photo, at: at, side: 1080, exact: true) else { busy.say(tr("Kadr ochilmadi", "Кадр не открылся")); return }
            crop = CropJob(image: i, l: k?.cropL ?? l!.cropL, t: k?.cropT ?? l!.cropT, r: k?.cropR ?? l!.cropR, b: k?.cropB ?? l!.cropB) { [self] x0, y0, x1, y1 in
                mutate { c in
                    if k != nil { c.editClip { $0.cropL = x0; $0.cropT = y0; $0.cropR = x1; $0.cropB = y1 } } else { c.editLayer { $0.cropL = x0; $0.cropT = y0; $0.cropR = x1; $0.cropB = y1 } }
                }
            }
        }
    }

    // MARK: Ovoz
    func listen(_ clean: Bool) {
        let id = clean ? "new" : "old", ls = Listen.shared
        if ls.now == id { ls.stop(); return }
        player.pause()
        let a = core.audio, k = core.clip
        guard let path = a?.path ?? k?.path else { return }
        let fx = a?.audioFx ?? k!.audioFx, u = url(path), len = 6 * second
        let from: Us = a.map { $0.inUs + min(max(0, t - $0.startUs), max(0, $0.durUs - len)) } ?? k!.inUs + min(max(0, Us(Double(local) * k!.speed)), max(0, k!.outUs - k!.inUs - len))
        let end = a?.outUs ?? k!.outUs
        busy.run(tr("Tinglash uchun tayyorlanmoqda", "Готовим прослушивание")) { _ in
            let cut = Media.temp("m4a")
            try await Proc.extractAudio(u, from: from, to: min(end, from + len), speed: 1, out: cut)
            let r = try await PCM.processed(cut, fx: fx, denoise: clean, gain: 1)
            await MainActor.run { ls.toggle(id, r) }
        }
    }
    func record() { needClip { Task { if await Recorder.allowed() { open(.record) } else { micOff = true } } } }
    func toggleRecord() {
        if rec.on {
            player.pause()
            Task { if let a = await rec.stop() { mutate { $0.add(audio: a) }; panel = nil } else { busy.say(tr("Yozuv juda qisqa", "Запись слишком короткая")) } }
        } else { do { try rec.start(pid, at: t); player.play() } catch { busy.error = error.localizedDescription } }
    }
    func findBeats(_ a: AudioTrack) {
        let u = url(a.path)
        busy.run(tr("Ritm aniqlanmoqda", "Определяем ритм")) { [self] _ in
            let b = Beats.detect(try await PCM.read(u, rate: 11025))
            await MainActor.run { if b.isEmpty { busy.say(tr("Aniq ritm topilmadi", "Чёткий ритм не найден")) } else { mutate { $0.editAudio(a.id) { $0.beats = b } } } }
        }
    }

    // MARK: Subtitr
    func openSubs() {
        let types = ["srt", "vtt"].compactMap { UTType(filenameExtension: $0) } + [.plainText, .data]
        pick.docs(types) { [self] l in
            busy.run(tr("Subtitr o‘qilmoqda", "Читаем субтитры")) { [self] _ in
                let u = try await l[0].url(), sc = u.startAccessingSecurityScopedResource()
                defer { if sc { u.stopAccessingSecurityScopedResource() } }
                let c = Subs.parse(try Data(contentsOf: u))
                if c.isEmpty { throw AppError(tr("Bu faylda subtitr topilmadi. SRT yoki VTT tanlang.", "В файле нет субтитров. Выберите SRT или VTT.")) }
                await MainActor.run { let like = p.layers.last { $0.sub }; mutate { $0.edit { $0.layers += c.map { Subs.layer($0, like: like) } } }; busy.say(tr("\(c.count) ta subtitr qo‘shildi", "Добавлено субтитров: \(c.count)")) }
            }
        }
    }
    func saveSubs() {
        let u = Media.temp("srt")
        do { try Data(Subs.srt(Subs.cues(p)).utf8).write(to: u); srt = u } catch { busy.error = tr("Bu joyga yozib bo‘lmadi", "Не удалось записать") }
    }
    func autoSubs(_ g: SpeechSubs.Language) {
        close(true)
        player.pause()
        let q = p
        busy.run(tr("Tayyorlanmoqda", "Подготовка")) { [self] on in
            let l = try await SpeechSubs.transcribe(q, g, on)
            await MainActor.run { mutate { $0.edit { $0.layers += l } }; busy.say(tr("\(l.count) ta subtitr qo‘shildi. Matnni bosib tuzatishingiz mumkin", "Добавлено субтитров: \(l.count). Текст можно исправить")) }
        }
    }
}
