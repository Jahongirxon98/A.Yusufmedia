import SwiftUI

/// Kesish oynasi: tugmalar va nisbat qatori doim xavfsiz maydon ichida turadi.
struct CropView: View {
    let job: EditorModel.CropJob
    let close: () -> Void
    @State private var l: Double
    @State private var t: Double
    @State private var r: Double
    @State private var b: Double
    @State private var ratio: Double?
    @State private var from: (l: Double, t: Double, r: Double, b: Double)?
    private let ratios: [(String, Double)] = [("9:16", 9.0 / 16), ("16:9", 16.0 / 9), ("1:1", 1), ("4:5", 0.8), ("3:4", 0.75), ("4:3", 4.0 / 3)]

    init(job: EditorModel.CropJob, close: @escaping () -> Void) {
        self.job = job
        self.close = close
        _l = State(initialValue: job.l)
        _t = State(initialValue: job.t)
        _r = State(initialValue: job.r)
        _b = State(initialValue: job.b)
    }
    private var aspect: Double { Double(job.image.width) / Double(max(1, job.image.height)) }

    var body: some View {
        VStack(spacing: 10) {
            HStack { IconBtn("xmark", tr("Yopish", "Закрыть"), go: close); T(tr("Kesish", "Обрезка"), 17, bold: true); Spacer(); Button { job.done(l, t, r, b); close() } label: { T(tr("Tayyor", "Готово"), 15, .black, bold: true).padding(.horizontal, 18).frame(height: 44).background(.white, in: RoundedRectangle(cornerRadius: 12)) } }.padding(.leading, 6).padding(.trailing, 14)
            GeometryReader { g in
                let w = min(g.size.width - 32, (g.size.height - 20) * aspect), h = w / aspect
                ZStack(alignment: .topLeading) {
                    Image(decorative: job.image, scale: 1).resizable().frame(width: w, height: h)
                    Path { p in p.addRect(CGRect(x: 0, y: 0, width: w, height: h)); p.addRect(CGRect(x: l * w, y: t * h, width: (r - l) * w, height: (b - t) * h)) }.fill(Color.black.opacity(0.62), style: FillStyle(eoFill: true)).allowsHitTesting(false)
                    Color.white.opacity(0.001).frame(width: (r - l) * w, height: (b - t) * h).overlay(Rectangle().stroke(.white, lineWidth: 2)).overlay(thirds).offset(x: l * w, y: t * h)
                        .gesture(DragGesture(minimumDistance: 1).onChanged { v in
                            let f = start(), dx = min(1 - f.r, max(-f.l, v.translation.width / w)), dy = min(1 - f.b, max(-f.t, v.translation.height / h))
                            l = f.l + dx; r = f.r + dx; t = f.t + dy; b = f.b + dy
                        }.onEnded { _ in from = nil })
                    ForEach(0..<4, id: \.self) { i in
                        Circle().fill(.white).frame(width: 24, height: 24).frame(width: 56, height: 56).contentShape(Rectangle())
                            .position(x: (i % 2 == 0 ? l : r) * w, y: (i < 2 ? t : b) * h)
                            .gesture(DragGesture(minimumDistance: 1).onChanged { v in corner(i, v.translation.width / w, v.translation.height / h) }.onEnded { _ in from = nil })
                    }
                }
                .frame(width: w, height: h).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    Chip(tr("Erkin", "Свободно"), ratio == nil) { ratio = nil }
                    ForEach(ratios, id: \.0) { x in Chip(x.0, ratio == x.1) { ratio = x.1; fit(x.1) } }
                    Chip(tr("Tiklash", "Сбросить"), false) { ratio = nil; l = 0; t = 0; r = 1; b = 1 }
                }
                .padding(.horizontal, 16)
            }
            .padding(.bottom, 12)
        }
        .padding(.top, 6)
        .background(Color.black.ignoresSafeArea())
    }
    private var thirds: some View {
        GeometryReader { g in Path { p in for i in 1...2 { let x = g.size.width * CGFloat(i) / 3, y = g.size.height * CGFloat(i) / 3; p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x, y: g.size.height)); p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: g.size.width, y: y)) } }.stroke(.white.opacity(0.35), lineWidth: 0.7) }.allowsHitTesting(false)
    }
    private func start() -> (l: Double, t: Double, r: Double, b: Double) { if let from { return from }; let f = (l: l, t: t, r: r, b: b); from = f; return f }
    /// Tanlangan nisbat markazdan eng katta bo‘lib joylashadi.
    private func fit(_ q: Double) {
        let k = q / aspect, w = min(1, k), h = min(1, 1 / k)
        l = (1 - w) / 2; r = (1 + w) / 2; t = (1 - h) / 2; b = (1 + h) / 2
    }
    private func corner(_ i: Int, _ dx: Double, _ dy: Double) {
        let f = start(), mn = 0.08, left = i % 2 == 0, up = i < 2
        var w = left ? f.r - min(f.r - mn, max(0, f.l + dx)) : max(f.l + mn, min(1, f.r + dx)) - f.l
        var h = up ? f.b - min(f.b - mn, max(0, f.t + dy)) : max(f.t + mn, min(1, f.b + dy)) - f.t
        if let ratio {
            let k = ratio / aspect // kenglik ulushi / balandlik ulushi
            let mw = left ? f.r : 1 - f.l, mh = up ? f.b : 1 - f.t
            w = min(max(w, h * k), mw, mh * k)
            h = w / k
        }
        if left { l = f.r - w; r = f.r } else { l = f.l; r = f.l + w }
        if up { t = f.b - h; b = f.b } else { t = f.t; b = f.t + h }
    }
}
