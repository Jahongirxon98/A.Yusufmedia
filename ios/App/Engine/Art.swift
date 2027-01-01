import AYCore
import CoreText
import UIKit

extension UIColor {
    convenience init(argb v: UInt32) {
        self.init(red: CGFloat(v >> 16 & 255) / 255, green: CGFloat(v >> 8 & 255) / 255, blue: CGFloat(v & 255) / 255, alpha: CGFloat(v >> 24 & 255) / 255)
    }
    convenience init(_ v: Int32) { self.init(argb: UInt32(bitPattern: v)) }
}

/// Matn, stiker va rasm qatlamlarini chizadi. Ko‘rish oynasi ham, eksport ham shu koddan foydalanadi.
enum Art {
    static let colors: [Int32] = [0xFFFFFFFF, 0xFF000000, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF30B0FF, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF2D92, 0xFF8E5A33, 0xFFA2A2A7, 0xFFFFE4A0, 0xFFC8F7D4].map { Int32(bitPattern: $0) }
    static let emojis = "😀 😂 🤣 😍 🥰 😎 🤩 😭 😡 🤯 🥳 😴 🤔 😱 😇 🤗 👍 👏 🙏 💪 👌 ✌️ 🤝 👋 ❤️ 🧡 💛 💚 💙 💜 🖤 💔 🔥 ⭐️ ✨ 💯 🎉 🎊 🎁 🎈 🌹 🌸 🌙 ☀️ ⚡️ ❄️ 🌈 💧 🇺🇿 🏆 🥇 ⚽️ 🎵 🎶 🎬 📸 🎤 🎧 🚗 ✈️ 🏠 🕌 📍 ⏰ 👉 👈 👆 👇 ⬆️ ➡️ ⬇️ ⬅️ ✅ ❌ ⚠️ ❓ ❗️ 💬 💭 🔔 🍉 🍎 🍕 🍔 ☕️ 🍰 🍿 🐱 🐶 🦁 🐻 🦋 🌍 💰 💎 👑 💀 🗿 🤡 👀 🫡 🤦 🤷 🚀 🥶 🥵 🤫 🙄 😏 😬 💅 🐸 🦖".components(separatedBy: " ")

    static func font(_ i: Int, bold: Bool, italic: Bool, size: CGFloat) -> UIFont {
        let list = Library.shared.fonts
        guard i > 0, i < list.count, let d = list[i] else {
            let f = UIFont.systemFont(ofSize: size, weight: bold ? .bold : .regular)
            guard italic, let id = f.fontDescriptor.withSymbolicTraits(f.fontDescriptor.symbolicTraits.union(.traitItalic)) else { return f }
            return UIFont(descriptor: id, size: size)
        }
        var a: [UIFontDescriptor.AttributeName: Any] = [:]
        // Alohida kursiv fayli yo‘q shriftlar qiyalashtiriladi
        if italic { a[.matrix] = CGAffineTransform(a: 1, b: 0, c: 0.2, d: 1, tx: 0, ty: 0) }
        return UIFont(descriptor: a.isEmpty ? d : d.addingAttributes(a), size: size)
    }

    static func canvas(_ w: CGFloat, _ h: CGFloat, _ draw: (CGContext) -> Void) -> CGImage? {
        let f = UIGraphicsImageRendererFormat()
        f.scale = 1
        f.opaque = false
        f.preferredRange = .standard
        return UIGraphicsImageRenderer(size: CGSize(width: max(1, w.rounded()), height: max(1, h.rounded())), format: f).image { draw($0.cgContext) }.cgImage
    }

    // MARK: Matn
    struct Block { let lines: [CTLine]; let origins: [CGPoint]; let widths: [CGFloat]; let ascent: CGFloat; let lineH: CGFloat; let size: CGSize; let pad: CGPoint; let font: UIFont }

    static func fontSize(_ l: Layer, base: Double, s: Double) -> CGFloat { CGFloat(max(4, base * (l.kind == .emoji ? 0.16 : 0.065) * s)) }

    /// Qatorlarga bo‘lish va joylash. base — kadrning qisqa tomoni, canvasW — eni.
    static func block(_ l: Layer, base: Double, canvasW: Double, s: Double) -> Block {
        let em = l.kind == .emoji, sz = fontSize(l, base: base, s: s)
        let str = em ? (l.text.isEmpty ? "⭐️" : l.text) : (l.caps ? l.text.uppercased() : l.text)
        let f = em ? UIFont.systemFont(ofSize: sz) : font(l.font, bold: l.bold, italic: l.italic, size: sz)
        let bg = l.bgOn && !em
        let maxW = em ? canvasW * 4 : canvasW * 0.92 * max(1, s)
        let at = NSAttributedString(string: str.isEmpty ? " " : str, attributes: [.font: f, NSAttributedString.Key(kCTForegroundColorFromContextAttributeName as String): true])
        let ts = CTTypesetterCreateWithAttributedString(at), n = at.length
        var lines: [CTLine] = [], widths: [CGFloat] = [], i = 0
        let ns = at.string as NSString
        while i < n {
            var c = CTTypesetterSuggestLineBreak(ts, i, maxW)
            if c <= 0 { c = 1 }
            let r = NSRange(location: i, length: c), nl = ns.rangeOfCharacter(from: .newlines, options: [], range: r)
            if nl.location != NSNotFound { c = nl.location + nl.length - i }
            let line = CTTypesetterCreateLine(ts, CFRange(location: i, length: c))
            lines.append(line)
            widths.append(max(0, CGFloat(CTLineGetTypographicBounds(line, nil, nil, nil)) - CGFloat(CTLineGetTrailingWhitespaceWidth(line))))
            i += c
        }
        if lines.isEmpty { lines = [CTLineCreateWithAttributedString(at)]; widths = [1] }
        let w = max(1, widths.max() ?? 1), asc = f.ascender, lh = f.lineHeight * 1.04
        let pad = CGPoint(x: sz * (bg ? 0.45 : 0.32), y: sz * (bg ? 0.22 : 0.2))
        let org = widths.enumerated().map { k, lw in CGPoint(x: pad.x + (l.align == 0 ? 0 : l.align == 2 ? w - lw : (w - lw) / 2), y: pad.y + asc + CGFloat(k) * lh) }
        return Block(lines: lines, origins: org, widths: widths, ascent: asc, lineH: lh, size: CGSize(width: ceil(w + pad.x * 2), height: ceil(CGFloat(lines.count) * lh + pad.y * 2)), pad: pad, font: f)
    }

    /// reveal — ko‘ringan harflar soni (-1 = hammasi), kar — karaoke ulushi (-1 = yo‘q).
    static func text(_ l: Layer, base: Double, canvasW: Double, s: Double, reveal: Int = -1, kar: Double = -1) -> CGImage? {
        let b = block(l, base: base, canvasW: canvasW, s: s), sz = b.font.pointSize, em = l.kind == .emoji
        // Harf soni UTF-16 birligiga o‘giriladi: emoji o‘rtasidan bo‘linmaydi
        let shown: Int = {
            let t = l.caps ? l.text.uppercased() : l.text
            guard reveal >= 0, reveal < t.count else { return Int.max }
            return String(t.prefix(reveal)).utf16.count
        }()
        return canvas(b.size.width, b.size.height) { c in
            if l.bgOn && !em {
                c.setFillColor(UIColor(l.bgColor).cgColor)
                c.addPath(UIBezierPath(roundedRect: CGRect(origin: .zero, size: b.size), cornerRadius: sz * 0.28).cgPath)
                c.fillPath()
            }
            func lines(_ body: (Int, CTLine, CGPoint) -> Void) {
                for (i, ln) in b.lines.enumerated() {
                    let r = CTLineGetStringRange(ln)
                    if r.location >= shown { break }
                    c.saveGState()
                    if r.location + r.length > shown {
                        let x = CTLineGetOffsetForStringIndex(ln, shown, nil)
                        c.clip(to: CGRect(x: b.origins[i].x - sz, y: b.origins[i].y - b.lineH * 1.5, width: x + sz, height: b.lineH * 3))
                    }
                    body(i, ln, b.origins[i])
                    c.restoreGState()
                }
            }
            func glyphs(_ ln: CTLine, _ p: CGPoint) {
                c.textMatrix = CGAffineTransform(scaleX: 1, y: -1)
                c.textPosition = p
                CTLineDraw(ln, c)
            }
            let sh = UIColor(argb: l.outline ? 0xAA00_0000 : 0xCC00_0000).cgColor
            if l.outline && !em {
                lines { _, ln, p in
                    if l.shadow { c.setShadow(offset: CGSize(width: sz * 0.05, height: sz * 0.06), blur: sz * 0.12, color: sh) }
                    c.setTextDrawingMode(.stroke)
                    c.setLineJoin(.round)
                    c.setLineWidth(sz * 0.13)
                    c.setStrokeColor(UIColor(l.outlineColor).cgColor)
                    c.setFillColor(UIColor(l.outlineColor).cgColor)
                    glyphs(ln, p)
                }
            }
            lines { _, ln, p in
                if l.shadow && !l.outline && !em { c.setShadow(offset: CGSize(width: sz * 0.05, height: sz * 0.06), blur: sz * 0.12, color: sh) }
                c.setTextDrawingMode(.fill)
                c.setFillColor(em ? UIColor.white.cgColor : UIColor(l.color).cgColor)
                glyphs(ln, p)
            }
            if kar > 0, !em {
                var left = b.widths.reduce(0, +) * CGFloat(kar)
                for (i, ln) in b.lines.enumerated() where left > 0 {
                    let d = min(left, b.widths[i]), p = b.origins[i]
                    c.saveGState()
                    c.clip(to: CGRect(x: p.x - sz * 0.1, y: p.y - b.ascent - sz * 0.1, width: d + sz * 0.1, height: b.lineH + sz * 0.2))
                    c.setTextDrawingMode(.fill)
                    c.setFillColor(UIColor(l.karaokeColor).cgColor)
                    glyphs(ln, p)
                    c.restoreGState()
                    left -= d
                }
            }
        }
    }

    // MARK: Shakl va o‘lcham
    static func shape(_ id: String, _ w: CGFloat, _ h: CGFloat) -> UIBezierPath? {
        let p = UIBezierPath()
        switch id {
        case "circle": return UIBezierPath(ovalIn: CGRect(x: 0, y: 0, width: w, height: h))
        case "rounded": return UIBezierPath(roundedRect: CGRect(x: 0, y: 0, width: w, height: h), cornerRadius: min(w, h) * 0.18)
        case "star":
            for i in 0..<10 {
                let k: CGFloat = i % 2 == 0 ? 0.5 : 0.21, a = CGFloat(i) * .pi / 5 + .pi / 2
                let q = CGPoint(x: w / 2 + cos(a) * k * w, y: h / 2 - sin(a) * k * h)
                if i == 0 { p.move(to: q) } else { p.addLine(to: q) }
            }
            p.close()
        case "heart":
            p.move(to: CGPoint(x: w / 2, y: h * 0.95))
            p.addCurve(to: CGPoint(x: w / 2, y: h * 0.25), controlPoint1: CGPoint(x: -w * 0.25, y: h * 0.45), controlPoint2: CGPoint(x: w * 0.12, y: -h * 0.12))
            p.addCurve(to: CGPoint(x: w / 2, y: h * 0.95), controlPoint1: CGPoint(x: w * 0.88, y: -h * 0.12), controlPoint2: CGPoint(x: w * 1.25, y: h * 0.45))
            p.close()
        case "diamond":
            p.move(to: CGPoint(x: w / 2, y: 0))
            p.addLine(to: CGPoint(x: w, y: h / 2))
            p.addLine(to: CGPoint(x: w / 2, y: h))
            p.addLine(to: CGPoint(x: 0, y: h / 2))
            p.close()
        default: return nil
        }
        return p
    }
    static func mask(_ id: String, _ w: CGFloat, _ h: CGFloat) -> CGImage? {
        canvas(w, h) { c in
            guard let p = shape(id, w, h) else { return }
            c.setFillColor(UIColor.white.cgColor)
            c.addPath(p.cgPath)
            c.fillPath()
        }
    }
    static func border(_ l: Layer, _ w: CGFloat, _ h: CGFloat) -> CGImage? {
        canvas(w, h) { c in
            let p = (shape(l.mask, w, h) ?? UIBezierPath(rect: CGRect(x: 0, y: 0, width: w, height: h))).cgPath
            c.addPath(p)
            c.clip()
            c.addPath(p)
            c.setStrokeColor(UIColor(l.borderColor).cgColor)
            c.setLineWidth(CGFloat(l.border) * min(w, h) * 2)
            c.strokePath()
        }
    }

    /// Qatlamning kadrdagi o‘lchami (piksel), burilishsiz.
    static func size(_ l: Layer, base: Double, canvasW: Double, s: Double) -> CGSize {
        if !l.kst.isEmpty { let b = Bezak.size(l, W: canvasW, H: canvasW > base ? base : canvasW * 16 / 9, s: s); return CGSize(width: b.w + base * 0.04, height: b.h + base * 0.02) }
        switch l.kind {
        case .bezak: return CGSize(width: canvasW, height: base)
        case .text, .emoji: return block(l, base: base, canvasW: canvasW, s: s).size
        case .image, .video: let w = max(4, base * 0.5 * s); return CGSize(width: w, height: max(4, w * l.ratioHW))
        case .meme: let w = max(8, base * 0.5 * s); return CGSize(width: w, height: w * Meme.find(Meme.split(l).id).hw)
        }
    }
}
