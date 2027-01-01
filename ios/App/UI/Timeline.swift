import AYCore
import SwiftUI

/// Vaqt chizig‘i: belgi o‘rtada turadi, kontent suriladi. Bir barmoq — surish, ikki barmoq — masshtab, bosib turish — ko‘chirish.
struct Timeline: View {
    @ObservedObject var m: EditorModel
    @ObservedObject var pl: Player
    @State private var pps: CGFloat = 60
    @State private var pinch: CGFloat = 1
    @State private var grab: Us?
    @State private var glide: Task<Void, Never>?
    @State private var lift: String?
    @State private var liftX: CGFloat = 0
    @State private var last: CGFloat = 0
    private let clipH: CGFloat = 54, laneH: CGFloat = 30

    private func x(_ t: Us) -> CGFloat { CGFloat(Double(t) / 1e6) * pps }
    private func us(_ w: CGFloat) -> Us { Us(Double(w / pps) * 1e6) }

    var body: some View {
        GeometryReader { g in
            let p = m.p, segs = p.segs, W = g.size.width, mid = W / 2, off = mid - x(pl.t)
            let top = p.layers.filter { $0.kind == .text || $0.kind == .emoji || $0.kind == .meme || $0.kind == .bezak }, med = p.layers.filter(\.media)
            ZStack(alignment: .topLeading) {
                C.bg
                VStack(alignment: .leading, spacing: 3) {
                    Ruler(off: off, pps: pps, total: p.totalUs).frame(height: 18)
                    ScrollView(.vertical, showsIndicators: false) {
                        VStack(alignment: .leading, spacing: 4) {
                            if m.panel == nil { lanes(top, p, off, W); lanes(med, p, off, W) }
                            clips(p, segs, off, W)
                            if m.panel == nil {
                                sounds(p, off, W)
                                if p.audios.isEmpty, !p.clips.isEmpty {
                                    Button { m.sheet = .music } label: { T(tr("♪ Musiqa qo‘shish", "♪ Добавить музыку"), 12, C.dim).padding(.horizontal, 12).frame(height: laneH + 6).background(C.card, in: RoundedRectangle(cornerRadius: 7)) }.offset(x: max(8, off))
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                Rectangle().fill(Color.white).frame(width: 2).position(x: mid, y: g.size.height / 2).allowsHitTesting(false)
            }
            .contentShape(Rectangle())
            .onTapGesture { if m.panel == nil { m.mutate { $0.done() }; m.select(.none) } }
            .simultaneousGesture(scrub)
            .simultaneousGesture(MagnifyGesture().onChanged { v in pps = min(400, max(6, pps * v.magnification / pinch)); pinch = v.magnification }.onEnded { _ in pinch = 1 })
        }
        .clipped()
        .accessibilityElement(children: .contain).accessibilityLabel(tr("Vaqt chizig‘i", "Шкала времени"))
    }

    private var scrub: some Gesture {
        DragGesture(minimumDistance: 5)
            .onChanged { v in
                if lift != nil { return }
                if grab == nil {
                    if abs(v.translation.width) < abs(v.translation.height) { return }
                    glide?.cancel()
                    pl.pause()
                    grab = pl.t
                }
                pl.seek(grab! - us(v.translation.width))
            }
            .onEnded { v in
                guard grab != nil else { return }
                grab = nil
                var sp = v.velocity.width
                if abs(sp) < 150 { return }
                // Tez surib qo‘yilsa ohista to‘xtaydi
                glide = Task { @MainActor in
                    while abs(sp) > 40, !Task.isCancelled, !pl.playing {
                        try? await Task.sleep(nanoseconds: 16_000_000)
                        if Task.isCancelled || pl.playing { return }
                        let n = pl.t - us(sp * 0.016)
                        pl.seek(n)
                        if n <= 0 || n >= m.p.totalUs { return }
                        sp *= 0.93
                    }
                }
            }
    }

    // MARK: Asosiy kliplar
    private func clips(_ p: Project, _ segs: [Seg], _ off: CGFloat, _ W: CGFloat) -> some View {
        ZStack(alignment: .topLeading) {
            Color.clear.frame(height: clipH)
            ForEach(segs, id: \.clip.id) { s in
                let a = off + x(s.startUs + (s.index > 0 ? segs[s.index - 1].overlapUs / 2 : 0)), b = off + x(s.endUs - s.overlapUs / 2)
                if b > -80, a < W + 80 { clipCell(p, s, a, b, W) }
            }
            ForEach(segs.dropLast(), id: \.clip.id) { s in
                let c = off + x(s.endUs - s.overlapUs / 2)
                if c > -30, c < W + 30 {
                    Button { m.select(.clip(s.clip.id)); pl.pause(); pl.seek(s.endUs - max(s.overlapUs, 200_000) - 300_000); m.open(.transition(s.clip.id)) } label: {
                        Image(systemName: s.overlapUs > 0 ? "rectangle.2.swap" : "plus").font(.system(size: 11, weight: .bold)).foregroundStyle(.black).frame(width: 24, height: 24).background(.white, in: RoundedRectangle(cornerRadius: 7)).overlay(RoundedRectangle(cornerRadius: 7).stroke(.black, lineWidth: 1.5)).frame(width: 40, height: clipH).contentShape(Rectangle())
                    }
                    .offset(x: c - 20).accessibilityLabel(tr("O‘tish", "Переход"))
                }
            }
            if let e = segs.last {
                Button { m.addMedia() } label: { Image(systemName: "plus").font(.system(size: 18, weight: .bold)).foregroundStyle(.black).frame(width: 40, height: 40).background(.white, in: RoundedRectangle(cornerRadius: 11)) }.offset(x: off + x(e.endUs) + 14, y: (clipH - 40) / 2).accessibilityLabel(tr("Media qo‘shish", "Добавить медиа"))
            }
        }
        .frame(height: clipH)
    }
    private func clipCell(_ p: Project, _ s: Seg, _ a: CGFloat, _ b: CGFloat, _ W: CGFloat) -> some View {
        let c = s.clip, w = max(6, b - a - 2), on = m.core.sel == .clip(c.id), up = lift == c.id
        return Film(url: m.url(c.path), c: c, w: w, h: clipH, vis: (-a)...(max(-a + 1, W - a)))
            .frame(width: w, height: clipH).clipShape(RoundedRectangle(cornerRadius: 8))
            .overlay(alignment: .topLeading) {
                HStack(spacing: 4) {
                    if c.speed != 1 { T(Slide.x(c.speed), 9, bold: true) }
                    if c.muted, !c.isPhoto { Image(systemName: "speaker.slash.fill").font(.system(size: 8)) }
                    if !c.keys.isEmpty { Image(systemName: "diamond.fill").font(.system(size: 8)) }
                    if on { T(fmtTime(c.durUs, tenths: true), 9, bold: true) }
                }
                .padding(.horizontal, 5).padding(.vertical, 2).background(.black.opacity(0.55), in: RoundedRectangle(cornerRadius: 5)).padding(3).opacity(w > 40 && (on || c.speed != 1 || c.muted || !c.keys.isEmpty) ? 1 : 0)
            }
            .overlay { if on { RoundedRectangle(cornerRadius: 8).stroke(.white, lineWidth: 2) } }
            .overlay(alignment: .leading) { if on { handle { d in m.mutate { $0.trimClip(c.id, left: true, by: us(d)) } }.offset(x: -14) } }
            .overlay(alignment: .trailing) { if on { handle { d in m.mutate { $0.trimClip(c.id, left: false, by: us(d)) } }.offset(x: 14) } }
            .scaleEffect(up ? 1.08 : 1).opacity(up ? 0.85 : 1).offset(x: a + (up ? liftX : 0)).zIndex(up ? 5 : on ? 2 : 0)
            .onTapGesture { m.mutate { $0.done() }; if m.panel != nil { m.close(true) }; m.select(on ? .none : .clip(c.id)) }
            .gesture(hold(c.id) { _ in } end: {
                // Qo‘yilgan joydagi klip o‘rniga tushadi
                let mid = s.startUs + s.clip.durUs / 2 + us(liftX), segs = m.p.segs
                var to = segs.filter { $0.clip.id != c.id && $0.startUs + $0.clip.durUs / 2 < mid }.count
                to = min(segs.count - 1, max(0, to))
                m.mutate { $0.move(s.index, to) }
            })
            .accessibilityElement(children: .ignore).accessibilityLabel(tr("Klip \(s.index + 1)", "Клип \(s.index + 1)")).accessibilityAddTraits(.isButton)
    }

    // MARK: Yo‘laklar
    private func lanes(_ l: [Layer], _ p: Project, _ off: CGFloat, _ W: CGFloat) -> some View {
        let k = Lanes.assign(l.map { (p.start($0), p.end($0)) }), n = (k.max() ?? -1) + 1
        return ZStack(alignment: .topLeading) {
            Color.clear.frame(height: max(0, CGFloat(n) * (laneH + 3)))
            ForEach(Array(l.enumerated()), id: \.element.id) { i, y in
                let a = off + x(p.start(y)), w = max(10, x(p.end(y) - p.start(y)))
                if a + w > -40, a < W + 40 {
                    bar(.layer(y.id), a, w, W, color: y.kind == .meme || y.kind == .bezak ? C.laneMeme : y.media ? C.laneMedia : C.laneText, icon: y.kind == .bezak ? "sparkles" : y.kind == .meme ? "theatermasks.fill" : y.kind == .video ? "video.fill" : y.kind == .image ? "photo.fill" : y.sub ? "captions.bubble.fill" : "textformat",
                        text: y.kind == .bezak ? Kesma.ov.first { $0.id == y.text }?.title.s ?? y.text : y.kind == .meme ? Meme.find(Meme.split(y).id).name.s : y.text.replacingOccurrences(of: "\n", with: " "), keys: y.keys.map { x($0.t) }, fixed: y.pin,
                        trim: { left, d in m.mutate { $0.trimLayer(y.id, left: left, by: us(d)) } }, shift: { d in m.mutate { $0.shiftLayer(y.id, by: us(d)) } })
                        .offset(y: CGFloat(k[i]) * (laneH + 3))
                }
            }
        }
    }
    private func sounds(_ p: Project, _ off: CGFloat, _ W: CGFloat) -> some View {
        let k = Lanes.assign(p.audios.map { ($0.startUs, $0.endUs) }), n = (k.max() ?? -1) + 1
        return ZStack(alignment: .topLeading) {
            Color.clear.frame(height: max(0, CGFloat(n) * (laneH + 3)))
            ForEach(Array(p.audios.enumerated()), id: \.element.id) { i, y in
                let a = off + x(y.startUs), w = max(10, x(y.durUs))
                if a + w > -40, a < W + 40 {
                    bar(.audio(y.id), a, w, W, color: y.voice ? C.laneVoice : C.laneMusic, icon: y.voice ? "mic.fill" : "music.note", text: y.name, keys: [], fixed: false,
                        wave: Wave(url: m.url(y.path), from: y.inUs, pps: pps, beats: y.beats, vis: (-a)...(max(-a + 1, W - a))),
                        trim: { left, d in m.mutate { $0.trimAudio(y.id, left: left, by: us(d)) } }, shift: { d in m.mutate { $0.shiftAudio(y.id, by: us(d)) } })
                        .opacity(y.muted ? 0.45 : 1).offset(y: CGFloat(k[i]) * (laneH + 3))
                }
            }
        }
    }
    private func bar(_ s: Sel, _ a: CGFloat, _ w: CGFloat, _ W: CGFloat, color: Color, icon: String, text: String, keys: [CGFloat], fixed: Bool, wave: Wave? = nil, trim: @escaping (Bool, CGFloat) -> Void, shift: @escaping (CGFloat) -> Void) -> some View {
        let on = m.core.sel == s, up = lift == s.id
        return ZStack(alignment: .leading) {
            RoundedRectangle(cornerRadius: 7).fill(color)
            if let wave { wave }
            // Yozuv ko‘rinib turishi uchun chap chetga yopishadi
            HStack(spacing: 4) { Image(systemName: icon).font(.system(size: 9)); T(text, 11, lines: 1) }.padding(.leading, 7 + max(0, min(w - 40, -a))).padding(.trailing, 4)
            ForEach(Array(keys.enumerated()), id: \.offset) { _, q in Image(systemName: "diamond.fill").font(.system(size: 8)).offset(x: q - 4, y: laneH / 2 - 6) }
        }
        .frame(width: w, height: laneH, alignment: .leading).clipShape(RoundedRectangle(cornerRadius: 7))
        .overlay { if on { RoundedRectangle(cornerRadius: 7).stroke(.white, lineWidth: 2) } }
        .overlay(alignment: .leading) { if on, !fixed { handle { trim(true, $0) }.offset(x: -14) } }
        .overlay(alignment: .trailing) { if on, !fixed { handle { trim(false, $0) }.offset(x: 14) } }
        .scaleEffect(y: up ? 1.12 : 1).offset(x: a).zIndex(on ? 3 : 0)
        .onTapGesture { m.mutate { $0.done() }; m.select(on ? .none : s) }
        .gesture(hold(s.id) { d in if !fixed { shift(d) } } end: { m.mutate { $0.done() } })
        .accessibilityElement(children: .ignore).accessibilityLabel(text).accessibilityAddTraits(.isButton)
    }

    /// Bosib turib ko‘chirish; surilgan masofa bo‘lak-bo‘lak beriladi.
    private func hold(_ id: String, _ step: @escaping (CGFloat) -> Void, end: @escaping () -> Void) -> some Gesture {
        LongPressGesture(minimumDuration: 0.32).sequenced(before: DragGesture(minimumDistance: 0, coordinateSpace: .global))
            .onChanged { v in
                guard case .second(true, let d) = v else { return }
                if lift != id { lift = id; liftX = 0; last = 0; pl.pause(); UIImpactFeedbackGenerator(style: .medium).impactOccurred() }
                if let d { step(d.translation.width - last); last = d.translation.width; liftX = d.translation.width }
            }
            .onEnded { _ in if lift == id { end() }; lift = nil; liftX = 0; last = 0 }
    }
    private func handle(_ f: @escaping (CGFloat) -> Void) -> some View {
        RoundedRectangle(cornerRadius: 4).fill(.white).frame(width: 14).overlay(Capsule().fill(.black).frame(width: 2.5, height: 14)).padding(.horizontal, 7).contentShape(Rectangle())
            .highPriorityGesture(DragGesture(minimumDistance: 1, coordinateSpace: .global).onChanged { v in if lift != "chet" { lift = "chet"; last = 0; pl.pause() }; f(v.translation.width - last); last = v.translation.width }.onEnded { _ in lift = nil; last = 0; m.mutate { $0.done() } })
    }
}

private struct Ruler: View {
    let off: CGFloat, pps: CGFloat, total: Us
    var body: some View {
        Canvas { c, z in
            let steps: [Double] = [0.5, 1, 2, 5, 10, 15, 30, 60, 120, 300], st = steps.first { CGFloat($0) * pps >= 56 } ?? 600
            var s = max(0, (Double(-off / pps) / st).rounded(.down) * st)
            while CGFloat(s) * pps + off < z.width {
                let x = CGFloat(s) * pps + off
                if s > Double(total) / 1e6 + st { break }
                c.draw(Text(st < 1 ? fmtTime(Us(s * 1e6), tenths: true) : fmtTime(Us(s * 1e6))).font(.system(size: 10)).foregroundStyle(C.off), at: CGPoint(x: x + 3, y: 8), anchor: .leading)
                c.fill(Path(CGRect(x: x, y: 10, width: 1, height: 8)), with: .color(C.line))
                s += st
            }
        }
        .allowsHitTesting(false).accessibilityHidden(true)
    }
}

/// Klip ichidagi kichik kadrlar: faqat ko‘rinadigan qismi yuklanadi.
private struct Film: View {
    let url: URL, c: Clip, w: CGFloat, h: CGFloat, vis: ClosedRange<CGFloat>
    var body: some View {
        let tw: CGFloat = 42, n = max(1, Int((w / tw).rounded(.up))), a = max(0, Int(vis.lowerBound / tw) - 1), b = min(n - 1, Int(vis.upperBound / tw) + 1)
        ZStack(alignment: .topLeading) {
            C.card2
            if a <= b { ForEach(a...b, id: \.self) { i in Thumb(url: url, photo: c.isPhoto, at: c.inUs + Us(Double(c.outUs - c.inUs) * min(1, Double((CGFloat(i) + 0.5) * tw / w))), side: 110).frame(width: tw, height: h).offset(x: CGFloat(i) * tw) } }
        }
    }
}

struct Wave: View {
    let url: URL, from: Us, pps: CGFloat, beats: [Us], vis: ClosedRange<CGFloat>
    @State private var d: [Float] = []
    var body: some View {
        Canvas { c, z in
            let x0 = max(0, vis.lowerBound), x1 = min(z.width, vis.upperBound)
            if !d.isEmpty, x1 > x0 {
                var p = Path(), x = x0
                while x < x1 {
                    let i = Int((Double(from) / 1e6 + Double(x / pps)) * 20)
                    if d.indices.contains(i) { let q = max(1, CGFloat(d[i]) * z.height * 0.8); p.addRect(CGRect(x: x, y: (z.height - q) / 2, width: 1.5, height: q)) }
                    x += 3
                }
                c.fill(p, with: .color(.white.opacity(0.3)))
            }
            for b in beats { let x = CGFloat(Double(b - from) / 1e6) * pps; if x >= x0, x <= x1 { c.fill(Path(ellipseIn: CGRect(x: x - 1.5, y: z.height - 5, width: 3, height: 3)), with: .color(.white)) } }
        }
        .task(id: url) { d = await Thumbs.shared.wave(url) }
        .allowsHitTesting(false)
    }
}
