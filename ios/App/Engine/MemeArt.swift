import AYCore
import UIKit

/// Takrorlanuvchi tasodif: bir xil kadr har safar bir xil chiqadi.
private struct Rand {
    var s: UInt64
    init(_ seed: Int) { s = UInt64(bitPattern: Int64(seed)) &* 0x9E37_79B9_7F4A_7C15 &+ 0x1234_5678_9ABC_DEF1 }
    mutating func next() -> CGFloat {
        s = s &+ 0x9E37_79B9_7F4A_7C15
        var z = s
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return CGFloat((z ^ (z >> 31)) >> 40) / CGFloat(1 << 24)
    }
}

/// Ilovaning o‘z mem effektlari: hammasi shu kodda chiziladi, begona film yoki blogger lavhasi yo‘q.
enum MemeArt {
    private static func out(_ p: CGFloat) -> CGFloat { 1 - pow(1 - p, 3) }
    private static func seg(_ t: CGFloat, _ a: CGFloat, _ b: CGFloat) -> CGFloat { min(1, max(0, (t - a) / (b - a))) }

    static func render(_ l: Layer, width w: CGFloat, at us: Us) -> CGImage? {
        let q = Meme.split(l), m = Meme.find(q.id), h = max(8, (w * CGFloat(m.hw)).rounded())
        return Art.canvas(w, h) { draw($0, m.id, q.caption, w, h, CGFloat(us) / 1e6, CGFloat(l.durUs) / 1e6) }
    }

    private static func draw(_ c: CGContext, _ id: String, _ cap: String, _ W: CGFloat, _ H: CGFloat, _ t: CGFloat, _ d: CGFloat) {
        func fill(_ v: UInt32, _ a: CGFloat = 1) { c.setFillColor(UIColor(argb: v).withAlphaComponent(CGFloat(v >> 24) / 255 * a).cgColor) }
        func stroke(_ v: UInt32, _ lw: CGFloat) { c.setStrokeColor(UIColor(argb: v).cgColor); c.setLineWidth(lw); c.setLineCap(.round); c.setLineJoin(.round) }
        func round(_ r: CGRect, _ k: CGFloat) -> CGPath { UIBezierPath(roundedRect: r, cornerRadius: min(k, min(r.width, r.height) / 2)).cgPath }
        func box(_ x0: CGFloat, _ y0: CGFloat, _ x1: CGFloat, _ y1: CGFloat) -> CGRect { CGRect(x: x0, y: y0, width: x1 - x0, height: y1 - y0) }
        func spin(_ deg: CGFloat, _ x: CGFloat, _ y: CGFloat) { c.translateBy(x: x, y: y); c.rotate(by: deg * .pi / 180); c.translateBy(x: -x, y: -y) }
        func zoom(_ k: CGFloat, _ x: CGFloat, _ y: CGFloat) { c.translateBy(x: x, y: y); c.scaleBy(x: k, y: k); c.translateBy(x: -x, y: -y) }
        func line(_ a: CGPoint, _ b: CGPoint) { c.move(to: a); c.addLine(to: b); c.strokePath() }
        func dot(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) { c.fillEllipse(in: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)) }
        func fit(_ s: String, _ sz: CGFloat, _ f: Int, _ mw: CGFloat) -> CGFloat {
            let x = (s as NSString).size(withAttributes: [.font: Art.font(f, bold: false, italic: false, size: sz)]).width
            return x > mw ? sz * mw / x : sz
        }
        /// Matn (x, y) nuqta atrofida; al: 0 chap, 1 markaz, 2 o‘ng.
        func txt(_ s: String, _ x: CGFloat, _ y: CGFloat, _ sz: CGFloat, _ col: UInt32, font f: Int = 1, outline: UInt32? = nil, alpha: CGFloat = 1, al: CGFloat = 1) {
            let ft = Art.font(f, bold: false, italic: false, size: max(1, sz)), ns = s as NSString
            let base: [NSAttributedString.Key: Any] = [.font: ft, .foregroundColor: UIColor(argb: col).withAlphaComponent(CGFloat(col >> 24) / 255 * alpha)]
            let z = ns.size(withAttributes: base), p = CGPoint(x: x - z.width * al / 2, y: y - z.height / 2)
            UIGraphicsPushContext(c)
            if let outline {
                c.saveGState()
                c.setLineJoin(.round)
                var o = base
                o[.strokeColor] = UIColor(argb: outline)
                o[.strokeWidth] = 32
                o[.foregroundColor] = UIColor(argb: outline)
                ns.draw(at: p, withAttributes: o)
                c.restoreGState()
            }
            ns.draw(at: p, withAttributes: base)
            UIGraphicsPopContext()
        }
        let pop: (CGFloat) -> CGFloat = { CGFloat(Looks.popCurve(Double($0))) }

        switch id {
        case "boom":
            let k = out(seg(t, 0, 0.25)), R = W * 0.48 * k * (1 + 0.04 * sin(t * 40))
            for (i, col) in ([0xFFFF3B00, 0xFFFF9500, 0xFFFFE14A] as [UInt32]).enumerated() {
                let r = R * (1 - CGFloat(i) * 0.22)
                for j in 0..<28 {
                    let a = CGFloat(j) * .pi / 14 + CGFloat(i) * 0.1, q = r * (j % 2 == 0 ? 1 : 0.68), p = CGPoint(x: W / 2 + cos(a) * q, y: H / 2 + sin(a) * q)
                    if j == 0 { c.move(to: p) } else { c.addLine(to: p) }
                }
                c.closePath()
                fill(col)
                c.fillPath()
            }
            let sz = fit(cap, W * 0.19, 1, W * 0.7) * max(0.05, k)
            spin(-8, W / 2, H / 2)
            txt(cap, W / 2, H / 2, sz, 0xFFFFFFFF, outline: 0xFF000000)
        case "later":
            fill(0xF0101820)
            c.addPath(round(box(0, H * 0.12, W, H * 0.88), W * 0.03))
            c.fillPath()
            fill(0xFF2BB3A3, 0.35)
            for i in 0..<9 {
                let k = CGFloat(i)
                dot(W * (k * 0.137 + t * 0.05).truncatingRemainder(dividingBy: 1), H * (0.2 + 0.6 * (k * 0.37).truncatingRemainder(dividingBy: 1)), W * (0.012 + 0.01 * CGFloat(i % 3)))
            }
            spin(-3 + sin(t * 2) * 1.2, W / 2, H / 2)
            txt(cap, W / 2, H / 2, fit(cap, W * 0.12, 10, W * 0.86), 0xFFFFE45C, font: 10, outline: 0xFF6A2BC9)
        case "wrong", "right":
            let ok = id == "right", col: UInt32 = ok ? 0xFF1FBF5B : 0xFFE5231B
            c.translateBy(x: ok ? 0 : sin(t * 60) * W * 0.012 * (1 - seg(t, 0.16, 0.6)), y: 0)
            zoom(1 + 1.2 * (1 - out(seg(t, 0, 0.16))), W / 2, H / 2)
            spin(-9, W / 2, H / 2)
            let r = round(box(W * 0.08, H * 0.2, W * 0.92, H * 0.8), W * 0.03)
            fill(0xEEFFFFFF)
            c.addPath(r)
            c.fillPath()
            stroke(col, W * 0.022)
            c.addPath(r)
            c.strokePath()
            txt(cap, W / 2, H / 2, fit(cap, W * 0.17, 9, W * 0.74), col, font: 9)
        case "laugh", "money", "love", "quest":
            var g = Rand(7)
            for _ in 0..<26 {
                let x = g.next(), sp = 0.55 + g.next() * 0.7, o = g.next() * d * 0.55, sz = 0.07 + g.next() * 0.1, ph = g.next() * 6, a = t - o
                if a < 0 { continue }
                let y = id == "love" ? 1.1 - a * sp : -0.1 + a * sp
                if y > 1.15 || y < -0.15 { continue }
                c.saveGState()
                c.translateBy(x: W * (x + 0.03 * sin(a * 4 + ph)), y: H * y)
                c.rotate(by: sin(a * 5 + ph) * 0.38)
                txt(cap.isEmpty ? "😂" : cap, 0, 0, W * sz, 0xFFFFFFFF, font: 0)
                c.restoreGState()
            }
        case "confetti":
            var g = Rand(3)
            let cs: [UInt32] = [0xFFFF3B30, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFBF5AF2, 0xFFFFFFFF]
            for i in 0..<90 {
                let side: CGFloat = i % 2 == 0 ? -1 : 1, vx = -side * (0.15 + g.next() * 0.75), vy = -(1 + g.next() * 0.9), ph = g.next() * 6, a = max(0, t - g.next() * 0.15)
                let x = (side < 0 ? 0 : 1) + vx * (1 - exp(-2 * a)) * 0.9, y = 0.85 + vy * (1 - exp(-2.2 * a)) * 0.5 + 0.22 * a * a
                fill(cs[i % cs.count])
                c.saveGState()
                c.translateBy(x: W * x, y: H * y)
                c.rotate(by: (a * 300 + ph * 60) * .pi / 180)
                c.scaleBy(x: 1, y: max(0.02, abs(cos(a * 9 + ph))))
                c.fill(CGRect(x: -W * 0.014, y: -W * 0.008, width: W * 0.028, height: W * 0.016))
                c.restoreGState()
            }
        case "focus":
            var g = Rand(Int(t * 14))
            let R = hypot(W, H) / 2
            fill(0xEE000000)
            for i in 0..<70 {
                let a = CGFloat(i) * 2 * .pi / 70 + g.next() * 0.06, r0 = R * (0.56 + g.next() * 0.18), da = 0.012 + g.next() * 0.022
                c.move(to: CGPoint(x: W / 2 + cos(a) * r0, y: H / 2 + sin(a) * r0))
                c.addLine(to: CGPoint(x: W / 2 + cos(a - da) * R * 1.1, y: H / 2 + sin(a - da) * R * 1.1))
                c.addLine(to: CGPoint(x: W / 2 + cos(a + da) * R * 1.1, y: H / 2 + sin(a + da) * R * 1.1))
                c.closePath()
                c.fillPath()
            }
        case "ring":
            stroke(0xFFFF2020, W * 0.03)
            let s0 = -CGFloat.pi / 3
            c.addArc(center: CGPoint(x: W * 0.38, y: H * 0.38), radius: W * 0.28, startAngle: s0, endAngle: s0 + min(2 * .pi, 370 * .pi / 180 * out(seg(t, 0, 0.4))) + 0.001, clockwise: false)
            c.strokePath()
            let k = out(seg(t, 0.4, 0.65))
            if k > 0 {
                let x0 = W * 0.92, y0 = H * 0.92, x1 = x0 + (W * 0.6 - x0) * k, y1 = y0 + (H * 0.62 - y0) * k, bob = sin(t * 9) * W * 0.012
                c.translateBy(x: bob, y: bob)
                line(CGPoint(x: x0, y: y0), CGPoint(x: x1, y: y1))
                line(CGPoint(x: x1, y: y1), CGPoint(x: x1 + W * 0.1 * k, y: y1 + W * 0.005))
                line(CGPoint(x: x1, y: y1), CGPoint(x: x1 + W * 0.005, y: y1 + W * 0.1 * k))
                txt(cap, W * 0.5, H * 0.92, fit(cap, W * 0.11, 1, W * 0.6), 0xFFFFFFFF, outline: 0xFFFF2020)
            }
        case "load":
            fill(0xE6161719)
            c.addPath(round(box(0, 0, W, H), W * 0.05))
            c.fillPath()
            txt(cap, W / 2, H * 0.3, fit(cap, W * 0.075, 0, W * 0.84), 0xFFFFFFFF, font: 0)
            let g = min(0.99, pow(seg(t, 0, d * 0.75), 0.6))
            fill(0xFF3A3C42)
            c.addPath(round(box(W * 0.1, H * 0.52, W * 0.9, H * 0.64), H))
            c.fillPath()
            fill(0xFFFFFFFF)
            c.addPath(round(box(W * 0.1, H * 0.52, W * (0.1 + 0.8 * max(0.02, g)), H * 0.64), H))
            c.fillPath()
            txt("\(Int(g * 100))%", W / 2, H * 0.82, W * 0.06, 0xFFFFFFFF, font: 0)
        case "chat":
            zoom(max(0.01, pop(seg(t, 0, 0.3))), W * 0.1, H)
            fill(0xFFF1F2F4)
            c.addPath(round(box(W * 0.06, H * 0.05, W * 0.96, H * 0.82), H * 0.3))
            c.fillPath()
            c.move(to: CGPoint(x: W * 0.12, y: H * 0.65))
            c.addLine(to: CGPoint(x: W * 0.03, y: H * 0.98))
            c.addLine(to: CGPoint(x: W * 0.3, y: H * 0.78))
            c.closePath()
            c.fillPath()
            if t < 0.7 {
                fill(0xFF8A8D93)
                for i in 0..<3 { dot(W * (0.4 + CGFloat(i) * 0.1), H * (0.43 - 0.06 * max(0, sin(t * 12 - CGFloat(i)))), W * 0.025) }
            } else { txt(cap, W * 0.51, H * 0.43, fit(cap, H * 0.34, 0, W * 0.76), 0xFF111111, font: 0) }
        case "count":
            let i = min(2, Int(t / (d / 3))), q = min(1, (t - CGFloat(i) * d / 3) / (d / 3))
            fill(0xB3000000)
            dot(W / 2, H / 2, W * 0.44)
            stroke(0xFFFFFFFF, W * 0.035)
            c.addArc(center: CGPoint(x: W / 2, y: H / 2), radius: W * 0.42, startAngle: -.pi / 2, endAngle: -.pi / 2 + 2 * .pi * max(0.001, 1 - q), clockwise: false)
            c.strokePath()
            txt("\(3 - i)", W / 2, H / 2, W * (0.5 + 0.18 * (1 - out(min(1, q * 3)))), 0xFFFFFFFF, font: 9)
        case "pulse":
            let head = seg(t, 0, d * 0.85), p = CGMutablePath()
            var x: CGFloat = 0
            while x <= head {
                let u = (x * 3).truncatingRemainder(dividingBy: 1)
                let y: CGFloat = u >= 0.4 && u < 0.45 ? -0.15 : u >= 0.45 && u < 0.5 ? 0.85 : u >= 0.5 && u < 0.56 ? -0.55 : u >= 0.56 && u < 0.6 ? 0.1 : 0
                let q = CGPoint(x: W * x, y: H / 2 - y * H * 0.5)
                if x == 0 { p.move(to: q) } else { p.addLine(to: q) }
                x += 0.004
            }
            stroke(0x5534FF6A, W * 0.03)
            c.addPath(p)
            c.strokePath()
            stroke(0xFF34FF6A, W * 0.011)
            c.addPath(p)
            c.strokePath()
        case "cont":
            c.translateBy(x: -W * (1 - out(seg(t, 0.1, 0.5))), y: 0)
            fill(0xF2FFFFFF)
            c.addLines(between: [CGPoint(x: 0, y: H * 0.12), CGPoint(x: W * 0.84, y: H * 0.12), CGPoint(x: W, y: H / 2), CGPoint(x: W * 0.84, y: H * 0.88), CGPoint(x: 0, y: H * 0.88)])
            c.closePath()
            c.fillPath()
            txt(cap, W * 0.43, H / 2, fit(cap, H * 0.42, 1, W * 0.74), 0xFF111111)
        case "sub":
            let on = t > d * 0.5, k = pop(seg(t, 0, 0.35)) * (1 - 0.1 * seg(t, d * 0.44, d * 0.5) * (1 - seg(t, d * 0.5, d * 0.56)))
            zoom(max(0.01, k), W / 2, H / 2)
            fill(on ? 0xFF3A3C42 : 0xFFE5231B)
            c.addPath(round(box(W * 0.02, H * 0.08, W * 0.98, H * 0.92), H * 0.4))
            c.fillPath()
            let s = on ? "✓ \(cap)" : "🔔 \(cap)"
            txt(s, W / 2, H / 2, fit(s, H * 0.36, 1, W * 0.84), 0xFFFFFFFF)
        case "rec":
            stroke(0xFFFFFFFF, W * 0.008)
            let e = W * 0.12, a = W * 0.05
            for i in 0..<4 {
                let left = i % 2 == 0, up = i < 2
                let x: CGFloat = left ? a : W - a, y: CGFloat = up ? a : H - a
                line(CGPoint(x: x, y: y), CGPoint(x: left ? x + e : x - e, y: y))
                line(CGPoint(x: x, y: y), CGPoint(x: x, y: up ? y + e : y - e))
            }
            if Int(t * 2) % 2 == 0 { fill(0xFFFF2020); dot(W * 0.12, W * 0.125, W * 0.02) }
            txt("REC", W * 0.155, W * 0.125, W * 0.05, 0xFFFFFFFF, font: 4, al: 0)
            txt(String(format: "00:%02d:%02d", Int(t), Int(t * 30) % 30), W * 0.92, W * 0.125, W * 0.05, 0xFFFFFFFF, font: 4, al: 2)
        case "glitch":
            var g = Rand(Int(t * 16))
            let sz = fit(cap, W * 0.16, 4, W * 0.86), dx = (g.next() - 0.5) * W * 0.05
            txt(cap, W / 2 - W * 0.012 + dx, H / 2, sz, 0xCC00F0FF, font: 4)
            txt(cap, W / 2 + W * 0.012 - dx, H / 2, sz, 0xCCFF0050, font: 4)
            txt(cap, W / 2, H / 2, sz, 0xFFFFFFFF, font: 4)
            for i in 0..<4 {
                let y = g.next() * H, x0 = g.next() * W * 0.6, x1 = W * (0.4 + g.next() * 0.6)
                fill(i % 2 == 0 ? 0x9900F0FF : 0x99FF0050)
                c.fill(CGRect(x: min(x0, x1), y: y, width: abs(x1 - x0), height: H * 0.035))
            }
        default:
            txt(cap.isEmpty ? "💀" : cap, W / 2, H / 2, W * 0.62 * (1 + 2.2 * (1 - out(seg(t, 0, 0.22)))), 0xFFFFFFFF, font: 0, alpha: seg(t, 0, 0.12))
        }
    }
}
