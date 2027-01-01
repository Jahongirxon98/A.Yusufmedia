import AYCore
import CoreText
import UIKit

/// Shablon yozuvlari, ramkalar va zarrachalar. Android `Bezak.java` bilan bir xil hisob; boshi chap yuqorida.
struct Bezak {
    let c: CGContext, W: Double, H: Double
    var U: Double { min(W, H) }

    private static var faces: [String: UIFontDescriptor] = [:]
    static func font(_ n: String, _ size: Double) -> UIFont {
        if let d = faces[n] { return UIFont(descriptor: d, size: size) }
        let u = Library.url("kesma/fonts/\(n).ttf")
        _ = CTFontManagerRegisterFontsForURL(u as CFURL, .process, nil)
        guard let d = (CTFontManagerCreateFontDescriptorsFromURL(u as CFURL) as? [CTFontDescriptor])?.first else { return .boldSystemFont(ofSize: size) }
        faces[n] = d as UIFontDescriptor
        return UIFont(descriptor: d as UIFontDescriptor, size: size)
    }

    private func rnd(_ n: Double) -> Double { Kesma.rnd(n) }
    private func rnd(_ n: Int) -> Double { Kesma.rnd(Double(n)) }
    private func fr(_ x: Double) -> Double { x - x.rounded(.down) }
    private func cl(_ v: Double, _ a: Double, _ b: Double) -> Double { min(b, max(a, v)) }
    private func fill(_ col: UInt32, _ a: Double? = nil) { c.setFillColor(color(col, a)) }
    private func line(_ col: UInt32, _ w: Double, _ a: Double? = nil) { c.setStrokeColor(color(col, a)); c.setLineWidth(w) }
    private func color(_ col: UInt32, _ a: Double?) -> CGColor {
        let k = UIColor(argb: col)
        return (a.map { k.withAlphaComponent(cl($0, 0, 1)) } ?? k).cgColor
    }
    private func rect(_ x: Double, _ y: Double, _ w: Double, _ h: Double) { c.fill(CGRect(x: x, y: y, width: w, height: h)) }
    private func box(_ x: Double, _ y: Double, _ w: Double, _ h: Double) { c.stroke(CGRect(x: x, y: y, width: w, height: h)) }
    private func round(_ r: CGRect, _ q: Double) { c.addPath(UIBezierPath(roundedRect: r, cornerRadius: q).cgPath); c.fillPath() }
    private func circ(_ x: Double, _ y: Double, _ r: Double, stroke: Bool = false) {
        let k = CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)
        if stroke { c.strokeEllipse(in: k) } else { c.fillEllipse(in: k) }
    }
    private func path(_ p: [(Double, Double)], close: Bool = true, stroke: Bool = false) {
        c.beginPath()
        for (i, q) in p.enumerated() { if i == 0 { c.move(to: CGPoint(x: q.0, y: q.1)) } else { c.addLine(to: CGPoint(x: q.0, y: q.1)) } }
        if close { c.closePath() }
        if stroke { c.strokePath() } else { c.fillPath() }
    }
    private func seg(_ x0: Double, _ y0: Double, _ x1: Double, _ y1: Double) { path([(x0, y0), (x1, y1)], close: false, stroke: true) }
    private func at(_ x: Double, _ y: Double, _ deg: Double = 0, sy: Double = 1, _ f: () -> Void) {
        c.saveGState()
        c.translateBy(x: x, y: y)
        if deg != 0 { c.rotate(by: deg * .pi / 180) }
        if sy != 1 { c.scaleBy(x: 1, y: abs(sy) < 0.001 ? 0.001 : sy) }
        f()
        c.restoreGState()
    }
    enum Al { case left, center, right }
    /// y — qator o‘rtasi (Androiddagi kabi ascent/descent o‘rtasi).
    @discardableResult
    private func word(_ s: String, _ x: Double, _ y: Double, _ f: UIFont, _ col: CGColor?, _ al: Al = .left, stroke: Double = 0, draw: Bool = true) -> Double {
        var a: [NSAttributedString.Key: Any] = [.font: f]
        a[NSAttributedString.Key(kCTForegroundColorFromContextAttributeName as String)] = true
        let l = CTLineCreateWithAttributedString(NSAttributedString(string: s, attributes: a)), w = CTLineGetTypographicBounds(l, nil, nil, nil)
        guard draw, let col else { return w }
        c.saveGState()
        c.textMatrix = .identity
        c.translateBy(x: x - (al == .center ? w / 2 : al == .right ? w : 0), y: y + Double(f.ascender + f.descender) / 2)
        c.scaleBy(x: 1, y: -1)
        if stroke > 0 { c.setTextDrawingMode(.stroke); c.setStrokeColor(col); c.setLineWidth(stroke); c.setLineJoin(.round) } else { c.setTextDrawingMode(.fill); c.setFillColor(col) }
        c.textPosition = .zero
        CTLineDraw(l, c)
        c.restoreGState()
        return w
    }

    // MARK: Yozuv
    static func size(_ l: Layer, W: Double, H: Double, s: Double) -> (lines: [String], px: Double, w: Double, h: Double, look: Kesma.Look?) {
        let k = Kesma.looks[l.kst] ?? Kesma.looks["bold"], str = (k?.up ?? false) || l.caps ? l.text.uppercased() : l.text, ls = str.components(separatedBy: "\n")
        var px = s * 0.065 * min(W, H)
        let f = font(k?.font ?? "bold", px)
        var w = max(1, ls.map { CTLineGetTypographicBounds(CTLineCreateWithAttributedString(NSAttributedString(string: $0, attributes: [.font: f])), nil, nil, nil) }.max() ?? 1)
        if w > W * 0.92 { px *= W * 0.92 / w; w = W * 0.92 }
        return (ls, px, w, Double(ls.count) * px * 1.16, k)
    }
    static func lum(_ v: UInt32) -> Double { (Double(v >> 16 & 255) * 0.3 + Double(v >> 8 & 255) * 0.59 + Double(v & 255) * 0.11) / 255 }

    /// k — shu paytdagi joylashuv, t — yozuv boshidan, left — tugashigacha qolgan soniya, abs — loyiha vaqti.
    func text(_ l: Layer, _ k: Key, t e: Double, left: Double, abs t: Double) {
        let b = Self.size(l, W: W, H: H, s: k.s), px = b.px, col = UInt32(bitPattern: l.color), look = b.look
        let anim = l.textAnim.hasPrefix("k_") ? String(l.textAnim.dropFirst(2)) : l.textAnim == "typewriter" ? "type" : "none"
        var al = k.o, dy = 0.0, dx = 0.0, sc = 1.0, cut = Int.max, words = Int.max
        let i = cl(e / 0.45, 0, 1), oe = 1 - pow(1 - i, 3)
        switch anim {
        case "pop": sc = i < 1 ? 1 + sin(i * .pi) * 0.18 * (1 - i) - (1 - oe) : 1; al *= cl(e / 0.1, 0, 1)
        case "rise": dy = (1 - oe) * px * 0.9; al *= oe
        case "fade": al *= cl(e / 0.8, 0, 1)
        case "slide": dx = -(1 - oe) * W * 0.8
        case "type": cut = Int(max(0, e) * 18)
        case "words": words = Int(max(0, e) / max(0.12, l.beat)) + 1
        case "glitch": let s = (t * 18).rounded(.down); if e < 0.5 || rnd(s) > 0.86 { dx = (rnd(s + 3) - 0.5) * px * 0.5 }
        default: break
        }
        if anim != "none" { al *= cl(left / 0.25, 0, 1) }
        if al <= 0 { return }
        c.saveGState()
        c.translateBy(x: k.x * W + dx, y: k.y * H + dy)
        c.rotate(by: k.r * .pi / 180)
        c.scaleBy(x: max(0.01, sc), y: max(0.01, sc))
        let f = Self.font(look?.font ?? "bold", px), part = cut != Int.max || words != Int.max
        var seen = 0
        for (li, L) in b.lines.enumerated() {
            let y = (Double(li) - Double(b.lines.count - 1) / 2) * px * 1.16
            var s = L
            if cut != Int.max { s = String(L.prefix(max(0, cut - seen))); seen += L.count } else if words != Int.max { let ws = L.components(separatedBy: " "); s = ws.prefix(max(0, words - seen)).joined(separator: " "); seen += ws.count }
            if s.isEmpty { continue }
            let lw = word(L, 0, 0, f, nil, draw: false), a: Al = part ? .left : .center, ox = part ? -lw / 2 : 0
            if let bx = look?.box, !bx.isEmpty {
                let own = bx == "c", p = px * 0.32, bw = cut != Int.max ? word(s, 0, 0, f, nil, draw: false) : lw
                fill(own ? col : 0xFF0A0608, (own ? 1 : 0.82) * al)
                round(CGRect(x: -lw / 2 - p, y: y - px * 0.68, width: bw + 2 * p, height: px * 1.32), own ? px * 0.22 : 0)
                word(s, ox, y + px * 0.03, f, color(own ? (Self.lum(col) > 0.55 ? 0xFF16080C : 0xFFFFFFFF) : col, al), a)
                continue
            }
            if look?.glow == true {
                c.saveGState()
                c.setShadow(offset: .zero, blur: px * 0.4, color: color(col, al))
                word(s, ox, y, f, color(col, al), a, stroke: px * 0.05)
                c.setShadow(offset: .zero, blur: px * 0.18, color: color(col, al))
                word(s, ox, y, f, color(col, al), a, stroke: px * 0.05)
                c.restoreGState()
                word(s, ox, y, f, color(0xFFFFFFFF, al), a)
                continue
            }
            if look?.outline == true {
                word(s, ox + px * 0.03, y + px * 0.03, f, color(0xFF000000, 0.35 * al), a, stroke: px * 0.07)
                word(s, ox, y, f, color(col, al), a, stroke: px * 0.045)
                continue
            }
            if look?.stack == true {
                for q in stride(from: 3, to: 0, by: -1) { let z = Double(q); word(s, ox, y + z * px * 0.62 * cl(e * 3 - z * 0.3, 0, 1), f, color(col, al * (1 - z * 0.22)), a, stroke: px * 0.03) }
                word(s, ox, y, f, color(col, al), a)
                continue
            }
            if anim == "glitch" { let g = px * 0.03; word(s, ox - g, y, f, color(0xFFFF0044, al * 0.8), a); word(s, ox + g, y, f, color(0xFF00F0FF, al * 0.8), a) }
            c.saveGState()
            c.setShadow(offset: CGSize(width: 0, height: px * 0.04), blur: px * (look?.shadow == true ? 0.12 : 0.08), color: color(0xFF000000, 0.45 * al))
            word(s, ox, y, f, color(col, al), a)
            c.restoreGState()
        }
        c.restoreGState()
    }

    // MARK: Bezaklar
    private func heart(_ s: Double) {
        func p(_ x: Double, _ y: Double) -> CGPoint { CGPoint(x: x * s, y: y * s) }
        c.beginPath()
        c.move(to: p(0, 0.3))
        c.addCurve(to: p(-0.5, 0.28), control1: p(0, -0.1), control2: p(-0.55, -0.1))
        c.addCurve(to: p(0, 1), control1: p(-0.46, 0.6), control2: p(-0.1, 0.75))
        c.addCurve(to: p(0.5, 0.28), control1: p(0.1, 0.75), control2: p(0.46, 0.6))
        c.addCurve(to: p(0, 0.3), control1: p(0.55, -0.1), control2: p(0, -0.1))
        c.fillPath()
    }
    private func tile(_ X: Double, _ Y: Double, _ s: Double) {
        for (col, k) in [(UInt32(0xFFFFD98A), 0.42), (0xFF0F8F86, 0.26)] { fill(col); let z = s * k; path([(X, Y - z), (X + z, Y), (X, Y + z), (X - z, Y)]) }
        fill(0xFFFFF3D6)
        circ(X, Y, s * 0.08)
    }

    func over(_ o: String, t: Double, dur: Double, beat: Double) {
        c.saveGState()
        defer { c.restoreGState() }
        switch o {
        case "box":
            var k = cl(t / 0.6 + 0.35, 0, 1)
            k = k * k * (3 - 2 * k) * H * (H > W ? 0.09 : 0.11)
            fill(0xFF000000); rect(0, 0, W, k); rect(0, H - k, W, k)
        case "border": line(0xFFFFFFFF, U * 0.07); box(0, 0, W, H)
        case "bar": fill(0x59FFFFFF); rect(0, 0, W, U * 0.012); fill(0xFFFF4D5E); rect(0, 0, W * t / max(0.01, dur), U * 0.012)
        case "rec":
            let e = U * 0.06, L = U * 0.09, f = Self.font("pixel", U * 0.034), w = color(0xFFFFFFFF, nil)
            line(0xEBFFFFFF, U * 0.006)
            for i in 0..<4 { let A = i & 1 == 1, B = i >> 1 == 1, X = A ? W - e : e, Y = B ? H - e : e, sx = A ? -1.0 : 1, sy = B ? -1.0 : 1; path([(X + sx * L, Y), (X, Y), (X, Y + sy * L)], close: false, stroke: true) }
            if fr(t) < 0.6 { fill(0xFFFF3040); circ(e * 1.9, e * 1.95, U * 0.016) }
            word("REC", e * 2.5, e * 2, f, w)
            word("PLAY", e * 1.6, H - e * 1.9, f, w)
            word(String(format: "00:%02d:%02d", Int(t) / 60, Int(t) % 60), W - e * 1.6, e * 2, f, w, .right)
        case "film":
            let w = W * 0.075, n = Int((H / (w * 1.15)).rounded()), s = H / Double(n), off = Double(Int(t * 12) % 2) * s * 0.06
            fill(0xFF0D0907); rect(0, 0, w, H); rect(W - w, 0, w, H); fill(0xE0FFF4E1)
            for i in -1...n { for j in 0..<2 { round(CGRect(x: j == 0 ? w * 0.27 : W - w * 0.73, y: Double(i) * s + s * 0.25 + off, width: w * 0.46, height: s * 0.5), w * 0.1) } }
        case "naqsh":
            let s = U * 0.075, n = Int((H / s).rounded()), m = Int((W / s).rounded()), e = H / Double(n), r = W / Double(m)
            fill(0xFF7A0F26); rect(0, 0, s, H); rect(W - s, 0, s, H); rect(0, 0, W, s); rect(0, H - s, W, s)
            for i in 0..<n { tile(s / 2, (Double(i) + 0.5) * e, s); tile(W - s / 2, (Double(i) + 0.5) * e, s) }
            if m > 2 { for i in 1..<(m - 1) { tile((Double(i) + 0.5) * r, s / 2, s); tile((Double(i) + 0.5) * r, H - s / 2, s) } }
            line(0xFFFFD98A, s * 0.06); box(s * 1.05, s * 1.05, W - s * 2.1, H - s * 2.1)
        case "hearts":
            for i in 0..<20 {
                let v = 0.09 + rnd(i) * 0.1, e = fr(t * v + rnd(i + 9)), s = U * (0.025 + rnd(i + 3) * 0.05), q = Double(i)
                at((rnd(i + 5) + sin(t * 1.3 + q) * 0.03) * W, H * (1.08 - e * 1.15), sin(t + q) * 17) { fill([0xFFFF5C7C, 0xFFFFD0DA, 0xFFFF2E56][i % 3], sin(e * .pi) * 0.85); heart(s) }
            }
        case "petals":
            for i in 0..<22 {
                let e = fr(t * (0.07 + rnd(i) * 0.06) + rnd(i + 9)), s = U * (0.014 + rnd(i + 3) * 0.02), q = Double(i)
                at((fr(rnd(i + 5) + e * 0.25) + sin(t * 1.1 + q) * 0.04) * W, H * (e * 1.15 - 0.07), (t * (0.5 + rnd(i)) + q) * 180 / .pi, sy: 0.45 + 0.5 * abs(sin(t * 1.7 + q))) { fill([0xFFFFE3EA, 0xFFFFC2D1, 0xFFFFF6F2][i % 3], 0.85); c.fillEllipse(in: CGRect(x: -s * 1.5, y: -s, width: s * 3, height: s * 2)) }
            }
        case "snow":
            for i in 0..<90 { let d = 0.35 + rnd(i + 3) * 0.9, e = fr(t * 0.11 * d + rnd(i + 9)); fill(0xFFFFFFFF, 0.4 + 0.5 * rnd(i + 1)); circ(fr(rnd(i + 5) + sin(t * 0.7 + Double(i)) * 0.025 + e * 0.08) * W, (e * 1.06 - 0.03) * H, U * 0.0055 * d * 1.5) }
        case "confetti":
            for i in 0..<70 {
                let e = fr(t * (0.16 + rnd(i) * 0.14) + rnd(i + 9)), s = U * (0.012 + rnd(i + 3) * 0.014), q = Double(i)
                at((rnd(i + 5) + sin(t * 2 + q) * 0.02) * W, (e * 1.1 - 0.05) * H, (t * (1 + rnd(i) * 3) + q) * 180 / .pi, sy: cos(t * 5 + q * 2)) { fill([0xFFFF4D5E, 0xFFFFD43B, 0xFF28D0BD, 0xFFFFFFFF, 0xFFFF9F43, 0xFF6C8CFF][i % 6]); rect(-s, -s * 0.5, s * 2, s) }
            }
        case "sparkle":
            fill(0xFFFFF8D8)
            for i in 0..<24 {
                let k = t * 0.8 + rnd(i) * 5, n = k.rounded(.down), e = fr(k), s = U * (0.015 + rnd(i + 3) * 0.04) * sin(e * .pi), X = rnd(Double(i * 7) + n) * W, Y = rnd(Double(i * 13) + n + 4) * H
                path((0..<8).map { j in let R = j % 2 == 1 ? s * 0.16 : s, a = Double(j) * .pi / 4; return (X + cos(a) * R, Y + sin(a) * R) })
            }
        case "bokeh":
            let sp = CGColorSpaceCreateDeviceRGB()
            for i in 0..<13 {
                let q = Double(i), r = U * (0.05 + rnd(i + 3) * 0.13), X = (rnd(i + 5) + sin(t * 0.2 + q) * 0.06) * W, Y = (rnd(i + 8) + cos(t * 0.17 + q * 2) * 0.05) * H, e = sin(t * 0.8 + q), a = 0.1 + 0.14 * e * e, col: UInt32 = i % 2 == 1 ? 0xFFFFD696 : 0xFFFFF0E1
                if let g = CGGradient(colorsSpace: sp, colors: [color(col, a * 0.59), color(col, a), color(col, 0)] as CFArray, locations: [0.2, 0.85, 1]) { c.drawRadialGradient(g, startCenter: CGPoint(x: X, y: Y), startRadius: 0, endCenter: CGPoint(x: X, y: Y), endRadius: r, options: .drawsBeforeStartLocation) }
            }
        case "rain":
            c.setLineCap(.round)
            for i in 0..<80 { let e = fr(t * (1.1 + rnd(i) * 0.7) + rnd(i + 9)), L = U * (0.03 + rnd(i + 3) * 0.05), X = (rnd(i + 5) * 1.15 - e * 0.1) * W, Y = (e * 1.15 - 0.08) * H; line(0x80D7E8FF, U * (0.0015 + rnd(i + 3) * 0.002)); seg(X, Y, X - L * 0.16, Y + L) }
        case "stars":
            for i in 0..<70 { fill(0xFFFFFFFF, 0.25 + 0.75 * abs(sin(t * (0.6 + rnd(i)) + Double(i)))); circ(rnd(i + 5) * W, rnd(i + 8) * H * 0.75, U * (0.0015 + rnd(i + 2) * 0.0035)) }
            let k = t * 0.45, n = k.rounded(.down), e = fr(k)
            if e < 0.3 { let X = (0.2 + rnd(n) * 0.6 + e * 1.2) * W, Y = (0.05 + rnd(n + 3) * 0.25 + e * 0.5) * H; line(0xFFFFFFFF, U * 0.004, 1 - e / 0.3); seg(X, Y, X - W * 0.16, Y - H * 0.04) }
        case "bubbles":
            for i in 0..<26 {
                let e = fr(t * (0.07 + rnd(i) * 0.08) + rnd(i + 9)), X = (rnd(i + 5) + sin(t * 1.4 + Double(i)) * 0.02) * W, Y = (1.06 - e * 1.14) * H, s = U * (0.012 + rnd(i + 3) * 0.04)
                fill(0x1FFFFFFF); circ(X, Y, s); line(0xBFFFFFFF, U * 0.003); circ(X, Y, s, stroke: true); fill(0xCCFFFFFF); circ(X - s * 0.35, Y - s * 0.35, s * 0.16)
            }
        case "leaves":
            for i in 0..<24 {
                let e = fr(t * (0.08 + rnd(i) * 0.07) + rnd(i + 9)), s = U * (0.018 + rnd(i + 3) * 0.022), q = Double(i)
                at((fr(rnd(i + 5) + e * 0.35) + sin(t * 1.5 + q) * 0.04) * W, (e * 1.14 - 0.07) * H, (t * (0.7 + rnd(i)) + q) * 180 / .pi, sy: 0.35 + 0.65 * abs(sin(t * 1.9 + q))) {
                    fill([0xFFD9641E, 0xFFF0A02C, 0xFFA83A16, 0xFFC98A1A][i % 4])
                    c.beginPath(); c.move(to: CGPoint(x: -s * 1.5, y: 0)); c.addQuadCurve(to: CGPoint(x: s * 1.5, y: 0), control: CGPoint(x: 0, y: -s * 1.3)); c.addQuadCurve(to: CGPoint(x: -s * 1.5, y: 0), control: CGPoint(x: 0, y: s * 1.3)); c.fillPath()
                }
            }
        case "salyut":
            for j in 0..<4 {
                let q = Double(j), v = t * 0.75 + q * 0.27, n = v.rounded(.down), e = fr(v), X = (0.15 + rnd(n * 4 + q) * 0.7) * W, Y = (0.1 + rnd(n * 4 + q + 31) * 0.35) * H, R = U * 0.3 * (1 - pow(1 - e, 3))
                fill([0xFFFFD43B, 0xFFFF4D5E, 0xFF2FD6C3, 0xFFFFFFFF, 0xFFFF8AD4][Int(n + q) % 5], 1 - e * 1.1)
                for i in 0..<34 { let a = Double(i) / 34 * 6.283, rr = R * (0.55 + 0.45 * rnd(i + j * 9)); circ(X + cos(a) * rr, Y + sin(a) * rr + e * e * U * 0.1, U * 0.0055 * (1 - e * 0.6)) }
            }
        case "eq":
            let n = 24, w = W * 0.8 / Double(n), B = (t / beat).rounded(.down), k = exp(-fr(t / beat) * 3)
            fill(0xE6FFFFFF)
            for i in 0..<n {
                let q = Double(i), a = 0.25 + 0.75 * rnd(q + B * 7), b = 0.35 + 0.65 * k, z = U * (0.012 + 0.13 * a * b * sin((q + 0.5) / Double(n) * .pi)), X = W * 0.1 + q * w + w * 0.18
                round(CGRect(x: X, y: H * 0.93 - z, width: w * 0.64, height: z), min(w * 0.3, z / 2))
            }
        case "burchak":
            let e = U * 0.05, L = U * 0.2
            for i in 0..<4 {
                let A = i & 1 == 1, B = i >> 1 == 1, X = A ? W - e : e, Y = B ? H - e : e, sx = A ? -1.0 : 1, sy = B ? -1.0 : 1
                line(0xFFF2CF7A, U * 0.006)
                for z in [0, U * 0.018] { path([(X + sx * (L - z), Y + sy * z), (X + sx * z, Y + sy * z), (X + sx * z, Y + sy * (L - z))], close: false, stroke: true) }
                at(X + sx * U * 0.045, Y + sy * U * 0.045, 45) { fill(0xFFF2CF7A); rect(-U * 0.011, -U * 0.011, U * 0.022, U * 0.022) }
            }
        case "sana":
            c.setShadow(offset: .zero, blur: U * 0.012, color: color(0xFFFF5A00, nil))
            word("'98 07 21", W - U * 0.06, H - U * 0.08, Self.font("pixel", U * 0.03), color(0xFFFF9A3C, nil), .right)
        case "lenta":
            let y = H * 0.9, k = U * 0.095, f = Self.font("sans", U * 0.042), x = tr("BUGUNGI ENG MUHIM LAHZALAR", "ГЛАВНЫЕ МОМЕНТЫ ДНЯ") + "   •   "
            fill(0xFFC8102E); rect(0, y, W, k)
            c.saveGState(); c.clip(to: CGRect(x: U * 0.2, y: y, width: W - U * 0.2, height: k))
            let w = word(x, 0, 0, f, nil, draw: false)
            var X = U * 0.2 - (t * U * 0.22).truncatingRemainder(dividingBy: max(1, w))
            while X < W { word(x, X, y + k * 0.53, f, color(0xFFFFFFFF, nil)); X += w }
            c.restoreGState()
            fill(0xFFFFFFFF); rect(0, y, U * 0.2, k)
            word("LIVE", U * 0.1, y + k * 0.53, Self.font("sans", U * 0.045), color(0xFFC8102E, nil), .center)
        case "hud":
            let r = U * 0.11, X = W / 2, Y = H * 0.46, f = Self.font("pixel", U * 0.026), g = color(0xFF78FFBE, nil)
            line(0xF278FFBE, U * 0.005); circ(X, Y, r, stroke: true)
            for i in 0..<4 { let a = Double(i) * 1.5708 + t * 0.5; seg(X + cos(a) * r * 0.75, Y + sin(a) * r * 0.75, X + cos(a) * r * 1.3, Y + sin(a) * r * 1.3) }
            fill(0x80000000); rect(U * 0.06, H - U * 0.13, U * 0.42, U * 0.04); fill(0xFF78FFBE); rect(U * 0.065, H - U * 0.125, U * 0.41 * (0.75 + 0.2 * sin(t * 1.7)), U * 0.03)
            word("HP", U * 0.06, H - U * 0.16, f, g); word(String(format: "SCORE %05d", Int(t * 137)), W - U * 0.06, U * 0.09, f, g, .right)
        case "chiziq":
            let n = (t * 12).rounded(.down), R = hypot(W, H) / 2
            fill(0xD9FFFFFF)
            for i in 0..<46 { let q = Double(i), a = (q + rnd(q + n)) / 46 * 6.283, d = 0.006 + 0.016 * rnd(q * 3 + n), z = R * (0.62 + 0.25 * rnd(q * 7 + n)); path([(W / 2 + cos(a) * z, H / 2 + sin(a) * z), (W / 2 + cos(a - d) * R * 1.1, H / 2 + sin(a - d) * R * 1.1), (W / 2 + cos(a + d) * R * 1.1, H / 2 + sin(a + d) * R * 1.1)]) }
        case "tilla":
            for i in 0..<60 { let e = fr(t * (0.05 + rnd(i) * 0.06) + rnd(i + 9)), q = Double(i); fill(i % 3 > 0 ? 0xFFF6CF6B : 0xFFFFF1C0, 0.25 + 0.75 * abs(sin(t * 2.2 + q * 1.7))); circ((rnd(i + 5) + sin(t * 0.8 + q) * 0.03) * W, (1.03 - e * 1.08) * H, U * (0.002 + rnd(i + 3) * 0.0055)) }
        case "lola":
            for i in 0..<11 {
                let q = Double(i), X0 = (q + 0.5) / 11 * W, X = X0 + sin(t * 1.2 + q) * U * 0.006, s = U * (0.05 + rnd(i) * 0.025), Y = H - U * 0.02 - s * (1.5 + rnd(i + 4))
                func p(_ x: Double, _ y: Double) -> CGPoint { CGPoint(x: x, y: y) }
                line(0xFF2F8F3E, U * 0.008); c.beginPath(); c.move(to: p(X0, H)); c.addQuadCurve(to: p(X, Y), control: p(X, H - (H - Y) * 0.4)); c.strokePath()
                fill([0xFFE3202F, 0xFFFF4D5E, 0xFFFFB02E][i % 3]); c.beginPath(); c.move(to: p(X - s * 0.55, Y - s * 0.7)); c.addQuadCurve(to: p(X, Y + s * 0.4), control: p(X - s * 0.75, Y + s * 0.35)); c.addQuadCurve(to: p(X + s * 0.55, Y - s * 0.7), control: p(X + s * 0.75, Y + s * 0.35))
                c.addLine(to: p(X + s * 0.25, Y - s * 0.3)); c.addLine(to: p(X, Y - s * 0.85)); c.addLine(to: p(X - s * 0.25, Y - s * 0.3)); c.closePath(); c.fillPath()
            }
        default: break
        }
    }

    /// Bitta qatlamni butun kadr o‘lchamidagi shaffof rasmga chizadi.
    static func image(_ l: Layer, size: CGSize, t: Us, dur: Us, abs: Us) -> CGImage? {
        Art.canvas(size.width, size.height) { c in
            let b = Bezak(c: c, W: size.width, H: size.height)
            if l.kind == .bezak { b.over(l.text, t: Double(t) / 1e6, dur: Double(dur) / 1e6, beat: max(0.05, l.beat)) } else {
                var k = Keys.at(l.keys, t, l.base)
                let a = Looks.anim(l, t: t, dur: dur)
                k.x += a.dx; k.y += a.dy; k.s *= a.s; k.o *= a.o
                b.text(l, k, t: Double(t) / 1e6, left: Double(dur - t) / 1e6, abs: Double(abs) / 1e6)
            }
        }
    }
}
