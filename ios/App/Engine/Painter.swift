import AYCore
import AVFoundation
import CoreImage
import CoreImage.CIFilterBuiltins
import UIKit

/// Bitta kadrni chizadi: kliplar, o‘tishlar, effektlar, qatlamlar. Ko‘rish, eksport va muqova bir xil natija beradi.
final class Painter {
    let p: Project, segs: [Seg], total: Us
    private static let images: NSCache<NSString, CIImage> = { let c = NSCache<NSString, CIImage>(); c.countLimit = 40; return c }()
    private static let art: NSCache<NSString, CIImage> = { let c = NSCache<NSString, CIImage>(); c.totalCostLimit = 160 << 20; return c }()
    private static let cubes: NSCache<NSString, NSData> = { let c = NSCache<NSString, NSData>(); c.countLimit = 8; return c }()

    /// Rang boshqaruvisiz: formulalar Android bilan bir xil fazoda ishlaydi.
    static let context: CIContext = {
        let o: [CIContextOption: Any] = [.workingColorSpace: NSNull(), .outputColorSpace: NSNull(), .cacheIntermediates: false]
        if let d = MTLCreateSystemDefaultDevice() { return CIContext(mtlDevice: d, options: o) }
        return CIContext(options: o)
    }()
    static let rgb = CGColorSpace(name: CGColorSpace.sRGB)!

    /// Klipni qayta ishlashda (odam foni, yuz, stabilizatsiya) kadrni o‘zi chizuvchi funksiya.
    typealias Custom = (_ t: Us, _ size: CGSize, _ frames: [String: CIImage]) -> CIImage
    private let custom: Custom?, shader: Bool

    init(_ p: Project, custom: Custom? = nil) { self.p = p; segs = p.segs; total = p.totalUs; self.custom = custom; shader = p.gl }

    /// frames — klip yoki qatlam id bo‘yicha video kadrlar (to‘g‘ri burilgan, boshi 0,0 da).
    func render(at t: Us, size: CGSize, frames: [String: CIImage]) -> CIImage {
        let r = CGRect(origin: .zero, size: size)
        if let custom { return custom(t, size, frames).cropped(to: r).composited(over: CIImage(color: .black).cropped(to: r)) }
        let on = segs.filter { t >= $0.startUs && t < $0.endUs }
        var out: CIImage
        if shader, let s = KScene.at(p, segs, total, t, Int(size.width), Int(size.height)), let k = KRender.shared, let i = k.draw(s, size: size, frames: { c in c.isPhoto ? frames[c.id] ?? Self.photo(self.p.id, c.path) : frames[c.id] }) {
            out = i.cropped(to: r)
        } else if on.count >= 2 {
            let a = on[on.count - 2], b = on[on.count - 1]
            let q = min(1, max(0, Double(t - b.startUs) / Double(max(1, a.endUs - b.startUs))))
            out = Self.transition(a.clip.transition, clip(a, t, size, frames), clip(b, t, size, frames), q, r)
        } else if let s = on.first ?? segs.last {
            out = clip(s, min(t, s.endUs - 1), size, frames)
        } else { out = CIImage(color: .black).cropped(to: r) }
        for l in p.layers {
            let a = p.start(l), e = p.end(l)
            if t >= a, t < e, let i = layer(l, t - a, e - a, size, frames) { out = Self.blend(i, over: out, l.blend) }
        }
        return out.cropped(to: r).composited(over: CIImage(color: .black).cropped(to: r))
    }

    // MARK: Klip
    private func clip(_ s: Seg, _ t: Us, _ size: CGSize, _ frames: [String: CIImage]) -> CIImage {
        let c = s.clip, W = size.width, H = size.height, r = CGRect(origin: .zero, size: size), lt = min(max(0, t - s.startUs), c.durUs)
        guard var img = c.isPhoto ? Self.photo(p.id, c.path) : frames[c.id] else { return background(nil, r) }
        switch ((c.rotate % 360) + 360) % 360 {
        case 90: img = Self.zeroed(img.oriented(.right))
        case 180: img = Self.zeroed(img.oriented(.down))
        case 270: img = Self.zeroed(img.oriented(.left))
        default: break
        }
        let e = img.extent
        if c.flipH { img = Self.zeroed(img.transformed(by: CGAffineTransform(scaleX: -1, y: 1))) }
        if c.flipV { img = Self.zeroed(img.transformed(by: CGAffineTransform(scaleX: 1, y: -1))) }
        if c.cropW < 0.999 || c.cropH < 0.999 {
            img = Self.zeroed(img.cropped(to: CGRect(x: e.width * c.cropL, y: e.height * (1 - c.cropB), width: e.width * c.cropW, height: e.height * c.cropH)))
        }
        img = Self.color(img, ColorMath.matrix(c))
        if c.adjust.sharpen > 0.01 {
            let f = CIFilter.sharpenLuminance()
            f.inputImage = img
            f.sharpness = Float(c.adjust.sharpen * 1.4)
            f.radius = 2
            img = (f.outputImage ?? img).cropped(to: img.extent)
        }
        let iw = max(1, img.extent.width), ih = max(1, img.extent.height), a = iw / ih, wide = a > W / H
        let k = Keys.at(c.keys, lt, c.base), cw = (wide != c.fill ? W : H * a) * k.s, scale = cw / iw
        let placed = Self.place(img, scale, scale, 0, CGPoint(x: W / 2 + k.x * W, y: H / 2 - k.y * H))
        var out = placed.extent.insetBy(dx: -1, dy: -1).contains(r.insetBy(dx: 1, dy: 1)) ? placed.clampedToExtent().cropped(to: r) : placed.composited(over: background(img, r)).cropped(to: r)
        out = Self.effect(out, c, r, t: Double(lt) / 1e6)
        let m = Looks.motion(c.motion, p: Double(lt) / Double(max(1, c.durUs)), t: Double(lt) / 1e6)
        if m.z > 1.0001 {
            let x0 = (W - W / m.z) * m.x, y0 = (H - H / m.z) / 2
            out = out.clampedToExtent().transformed(by: CGAffineTransform(translationX: -x0, y: -y0).concatenating(CGAffineTransform(scaleX: m.z, y: m.z))).cropped(to: r)
        }
        if c.effect == "bars" {
            let b = CIImage(color: .black)
            out = b.cropped(to: CGRect(x: 0, y: 0, width: W, height: H * 0.11)).composited(over: b.cropped(to: CGRect(x: 0, y: H * 0.89, width: W, height: H * 0.11 + 1)).composited(over: out)).cropped(to: r)
        }
        return out
    }

    private func background(_ img: CIImage?, _ r: CGRect) -> CIImage {
        guard p.bgBlur, let img, img.extent.width > 0 else { return CIImage(color: CIColor(color: UIColor(p.bgColor).withAlphaComponent(1))).cropped(to: r) }
        // Kichik nusxada xiralashtirish tez va yumshoq
        let sw = r.width / 6, sh = r.height / 6, z = max(sw / img.extent.width, sh / img.extent.height)
        let small = Self.place(img, z, z, 0, CGPoint(x: sw / 2, y: sh / 2)).clampedToExtent()
        let b = CIFilter.gaussianBlur()
        b.inputImage = small
        b.radius = Float(min(sw, sh) / 22)
        let o = (b.outputImage ?? small).cropped(to: CGRect(x: 0, y: 0, width: sw, height: sh)).clampedToExtent().transformed(by: CGAffineTransform(scaleX: 6, y: 6)).cropped(to: r)
        return Self.color(o, [[1, 0, 0, -0.08], [0, 1, 0, -0.08], [0, 0, 1, -0.08]])
    }

    // MARK: Qatlam
    private func layer(_ l: Layer, _ t: Us, _ dur: Us, _ size: CGSize, _ frames: [String: CIImage]) -> CIImage? {
        let base = Double(min(size.width, size.height)), W = Double(size.width), H = Double(size.height)
        let k = Keys.at(l.keys, t, l.base), a = Looks.anim(l, t: t, dur: dur), o = k.o * a.o
        if o <= 0.003 || k.s * a.s <= 0.001 { return nil }
        // Eng katta masshtabda bir marta chiziladi, keyin kichraytiriladi
        let ms = max(l.keys.map(\.s).max() ?? l.scale, 0.01)
        var img: CIImage, z = k.s * a.s / ms
        if l.kind == .bezak || !l.kst.isEmpty {
            guard let c = Bezak.image(l, size: size, t: t, dur: dur, abs: p.start(l) + t) else { return nil }
            return CIImage(cgImage: c, options: [.colorSpace: NSNull()])
        }
        switch l.kind {
        case .bezak: return nil
        case .text, .emoji:
            let n = l.text.count, rv = l.textAnim == "typewriter" && l.kind == .text ? Looks.reveal(l, t: t, dur: dur) : -1
            let kar = l.textAnim == "karaoke" && l.kind == .text ? min(1, Double(t) / Double(dur)) : -1
            if rv == 0, n > 0 { return nil }
            let step = kar < 0 ? -1 : (kar * 120).rounded() / 120
            var key = l
            key.id = ""; key.startUs = 0; key.endUs = 1; key.keys = []; key.cx = 0; key.cy = 0; key.rotation = 0; key.opacity = 1; key.scale = ms; key.animIn = ""; key.animOut = ""
            var h = Hasher()
            h.combine(String(describing: key))
            let id = "\(h.finalize())_\(Int(base))_\(Int(W))_\(rv)_\(step)" as NSString
            if let c = Self.art.object(forKey: id) { img = c } else {
                guard let c = Art.text(l, base: base, canvasW: W, s: ms, reveal: rv, kar: step) else { return nil }
                img = CIImage(cgImage: c, options: [.colorSpace: NSNull()])
                Self.art.setObject(img, forKey: id, cost: c.bytesPerRow * c.height)
            }
        case .meme:
            guard let c = MemeArt.render(l, width: CGFloat(max(8, (base * 0.5 * ms).rounded())), at: t) else { return nil }
            img = CIImage(cgImage: c, options: [.colorSpace: NSNull()])
        case .image, .video:
            guard var src = l.kind == .image ? Self.photo(p.id, l.path) : frames[l.id] else { return nil }
            let e = src.extent
            if l.cropR - l.cropL < 0.999 || l.cropB - l.cropT < 0.999 {
                src = Self.zeroed(src.cropped(to: CGRect(x: e.width * l.cropL, y: e.height * (1 - l.cropB), width: e.width * (l.cropR - l.cropL), height: e.height * (l.cropB - l.cropT))))
            }
            if l.chroma { src = Self.chroma(src, l) }
            let w = max(4, base * 0.5 * k.s * a.s), h = max(4, w * Double(src.extent.height / max(1, src.extent.width)))
            src = src.transformed(by: CGAffineTransform(scaleX: w / src.extent.width, y: h / src.extent.height))
            if l.mask != "none" || l.border > 0 { src = Self.framed(src, l, w, h) }
            img = src
            z = 1
        }
        if o < 0.999 { img = Self.opacity(img, o) }
        return Self.place(img, z, z, k.r, CGPoint(x: (k.x + a.dx) * W, y: H - (k.y + a.dy) * H))
    }

    private static func framed(_ i: CIImage, _ l: Layer, _ w: Double, _ h: Double) -> CIImage {
        // Niqob 512 pikselda tayyorlanib, kerakli o‘lchamga cho‘ziladi
        let q = 512 / max(w, h), mw = max(8, w * q), mh = max(8, h * q)
        func get(_ kind: String, _ f: () -> CGImage?) -> CIImage? {
            let id = "\(kind)_\(l.mask)_\(Int(mw))x\(Int(mh))_\(l.border)_\(l.borderColor)" as NSString
            if let c = art.object(forKey: id) { return c }
            guard let c = f() else { return nil }
            let r = CIImage(cgImage: c, options: [.colorSpace: NSNull()])
            art.setObject(r, forKey: id, cost: c.bytesPerRow * c.height)
            return r
        }
        var o = i
        let fit = { (m: CIImage) in m.transformed(by: CGAffineTransform(scaleX: w / m.extent.width, y: h / m.extent.height)) }
        if l.mask != "none", let m = get("m", { Art.mask(l.mask, mw, mh) }) {
            let f = CIFilter.blendWithAlphaMask()
            f.inputImage = o
            f.maskImage = fit(m)
            f.backgroundImage = CIImage.empty()
            o = (f.outputImage ?? o).cropped(to: i.extent)
        }
        if l.border > 0, let b = get("b", { Art.border(l, mw, mh) }) { o = fit(b).composited(over: o).cropped(to: i.extent) }
        return o
    }

    static func chroma(_ i: CIImage, _ l: Layer) -> CIImage {
        let id = "\(l.chromaColor)_\(l.chromaSim)_\(l.chromaBlend)" as NSString
        let d: NSData
        if let c = cubes.object(forKey: id) { d = c } else {
            let v = ColorMath.chromaCube(color: l.chromaColor, sim: max(0.01, l.chromaSim), blend: l.chromaBlend)
            d = v.withUnsafeBytes { NSData(bytes: $0.baseAddress!, length: $0.count) }
            cubes.setObject(d, forKey: id)
        }
        let f = CIFilter.colorCube()
        f.inputImage = i
        f.cubeDimension = 32
        f.cubeData = d as Data
        return f.outputImage ?? i
    }

    // MARK: Yordamchilar
    static func photo(_ pid: String, _ path: String) -> CIImage? {
        let u = Media.url(pid, path), id = u.path as NSString
        if let c = images.object(forKey: id) { return c }
        guard let g = Media.image(u, side: 2560) else { return nil }
        let i = CIImage(cgImage: g, options: [.colorSpace: NSNull()])
        images.setObject(i, forKey: id)
        return i
    }
    static func zeroed(_ i: CIImage) -> CIImage { i.transformed(by: CGAffineTransform(translationX: -i.extent.minX, y: -i.extent.minY)) }
    /// Markazi c nuqtaga tushadi (y pastdan yuqoriga); burilish soat mili bo‘yicha.
    static func place(_ i: CIImage, _ sx: CGFloat, _ sy: CGFloat, _ deg: Double, _ c: CGPoint) -> CIImage {
        let e = i.extent
        var t = CGAffineTransform(translationX: -e.midX, y: -e.midY).concatenating(CGAffineTransform(scaleX: sx, y: sy))
        if deg != 0 { t = t.concatenating(CGAffineTransform(rotationAngle: -deg * .pi / 180)) }
        return i.transformed(by: t.concatenating(CGAffineTransform(translationX: c.x, y: c.y)))
    }
    static func color(_ i: CIImage, _ m: [[Double]]) -> CIImage {
        if ColorMath.identity(m) { return i }
        let f = CIFilter.colorMatrix()
        f.inputImage = i
        f.rVector = CIVector(x: m[0][0], y: m[0][1], z: m[0][2], w: 0)
        f.gVector = CIVector(x: m[1][0], y: m[1][1], z: m[1][2], w: 0)
        f.bVector = CIVector(x: m[2][0], y: m[2][1], z: m[2][2], w: 0)
        f.aVector = CIVector(x: 0, y: 0, z: 0, w: 1)
        f.biasVector = CIVector(x: m[0][3], y: m[1][3], z: m[2][3], w: 0)
        let c = CIFilter.colorClamp()
        c.inputImage = f.outputImage
        c.minComponents = CIVector(x: 0, y: 0, z: 0, w: 0)
        c.maxComponents = CIVector(x: 1, y: 1, z: 1, w: 1)
        return (c.outputImage ?? i).cropped(to: i.extent)
    }
    static func opacity(_ i: CIImage, _ o: Double) -> CIImage {
        let f = CIFilter.colorMatrix()
        f.inputImage = i
        f.aVector = CIVector(x: 0, y: 0, z: 0, w: o)
        return f.outputImage ?? i
    }
    static func mix(_ a: CIImage, _ b: CIImage, _ q: Double) -> CIImage {
        let f = CIFilter.dissolveTransition()
        f.inputImage = a
        f.targetImage = b
        f.time = Float(min(1, max(0, q)))
        return f.outputImage ?? b
    }
    static func masked(_ top: CIImage, _ under: CIImage, _ m: CIImage) -> CIImage {
        let f = CIFilter.blendWithMask()
        f.inputImage = top
        f.backgroundImage = under
        f.maskImage = m
        return f.outputImage ?? top
    }
    static func blend(_ i: CIImage, over b: CIImage, _ id: String) -> CIImage {
        let f: any CIFilter & CICompositeOperation
        switch id {
        case "screen": f = CIFilter.screenBlendMode()
        case "multiply": f = CIFilter.multiplyBlendMode()
        case "addition": f = CIFilter.additionCompositing()
        case "lighten": f = CIFilter.lightenBlendMode()
        case "darken": f = CIFilter.darkenBlendMode()
        case "overlay": f = CIFilter.overlayBlendMode()
        case "softlight": f = CIFilter.softLightBlendMode()
        case "difference": f = CIFilter.differenceBlendMode()
        default: return i.composited(over: b).cropped(to: b.extent)
        }
        f.inputImage = i
        f.backgroundImage = b
        let o = (f.outputImage ?? b).cropped(to: b.extent)
        // Qo‘shishda alfa ham qo‘shilib 1 dan oshadi va keyingi filtrlar kadrni qoraytiradi
        return id == "addition" ? o.settingAlphaOne(in: b.extent) : o
    }

    /// Kulrang shovqin (0…1); har kadrda boshqacha.
    static func noise(_ r: CGRect, seed: Int, gain: Double, offset: Double, scale: CGFloat = 1) -> CIImage {
        let n = CIFilter.randomGenerator().outputImage ?? CIImage(color: .gray)
        let dx = CGFloat((seed &* 7919) % 4096), dy = CGFloat((seed &* 6271) % 4096)
        var i = n.transformed(by: CGAffineTransform(translationX: -dx, y: -dy))
        if scale != 1 { i = i.transformed(by: CGAffineTransform(scaleX: scale, y: scale)) }
        let f = CIFilter.colorMatrix()
        f.inputImage = i
        // Shovqin alfa kanalidan olinadi: rang kanallari alfaga bo‘linib, 1 dan oshib ketadi
        let v = CIVector(x: 0, y: 0, z: 0, w: gain)
        f.rVector = v
        f.gVector = v
        f.bVector = v
        f.aVector = CIVector(x: 0, y: 0, z: 0, w: 0)
        f.biasVector = CIVector(x: offset, y: offset, z: offset, w: 1)
        let c = CIFilter.colorClamp()
        c.inputImage = f.outputImage
        c.minComponents = CIVector(x: 0, y: 0, z: 0, w: 0)
        c.maxComponents = CIVector(x: 1, y: 1, z: 1, w: 1)
        return (c.outputImage ?? i).cropped(to: r)
    }

    // MARK: Effektlar
    static func effect(_ i: CIImage, _ c: Clip, _ r: CGRect, t: Double) -> CIImage {
        var o = i
        let k = r.width / 1080, fr = Int(t * 30)
        if c.adjust.vignette > 0.01 {
            let f = CIFilter.vignetteEffect()
            f.inputImage = o
            f.center = CGPoint(x: r.midX, y: r.midY)
            f.radius = Float(max(r.width, r.height) * 0.62)
            f.intensity = Float(c.adjust.vignette)
            f.falloff = 0.5
            o = (f.outputImage ?? o).cropped(to: r)
        }
        func blur(_ x: CIImage, _ s: CGFloat) -> CIImage {
            let f = CIFilter.gaussianBlur()
            f.inputImage = x.clampedToExtent()
            f.radius = Float(s)
            return (f.outputImage ?? x).cropped(to: r)
        }
        func grain(_ x: CIImage, _ amount: Double) -> CIImage {
            // 0.5 atrofidagi shovqin: ustma-ust rejimda o‘rtacha yorug‘lik o‘zgarmaydi
            blend(noise(r, seed: fr, gain: amount, offset: 0.5 - amount / 2, scale: max(1, k * 1.5)), over: x, "overlay")
        }
        switch c.effect {
        case "blur": o = blur(o, 12 * k + 1)
        case "grain": o = grain(o, 0.45)
        case "vhs":
            let d = 5 * k + 1
            func ch(_ dx: CGFloat, _ v: [[Double]]) -> CIImage { color(o.clampedToExtent().transformed(by: CGAffineTransform(translationX: dx, y: 0)).cropped(to: r), v) }
            let z = [0.0, 0, 0, 0]
            let a = blend(ch(-d, [[1, 0, 0, 0], z, z]), over: ch(0, [z, [0, 1, 0, 0], z]), "addition")
            o = blend(ch(d, [z, z, [0, 0, 1, 0]]), over: a, "addition")
            let sat: Double = 1.3, luma: [Double] = [0.299, 0.587, 0.114]
            var m: [[Double]] = []
            for i in 0..<3 {
                var row: [Double] = [0, 0, 0, 0]
                for j in 0..<3 { row[j] = (1 - sat) * luma[j] + (i == j ? sat : 0) }
                m.append(row)
            }
            o = grain(color(o, m), 0.28)
        case "negate": o = color(o, [[-1, 0, 0, 1], [0, -1, 0, 1], [0, 0, -1, 1]])
        case "shake":
            let z = 1 / 0.92, x0 = r.width * (0.04 + 0.03 * sin(t * 23)), y0 = r.height * (0.04 + 0.03 * cos(t * 29))
            o = o.transformed(by: CGAffineTransform(translationX: -x0, y: -y0).concatenating(CGAffineTransform(scaleX: z, y: z))).cropped(to: r)
        case "strobe": if t.truncatingRemainder(dividingBy: 0.25) < 0.05 { o = color(o, [[1, 0, 0, 0.35], [0, 1, 0, 0.35], [0, 0, 1, 0.35]]) }
        case "glow": o = mix(o, blend(blur(o, 16 * k), over: o, "screen"), 0.45).cropped(to: r)
        case "mirror":
            let h = o.cropped(to: CGRect(x: 0, y: 0, width: r.width / 2, height: r.height))
            o = h.transformed(by: CGAffineTransform(scaleX: -1, y: 1).concatenating(CGAffineTransform(translationX: r.width, y: 0))).composited(over: h).cropped(to: r)
        default: break
        }
        return o
    }

    // MARK: O‘tishlar
    /// q — 0 da eski klip, 1 da yangi klip to‘liq ko‘rinadi.
    static func transition(_ id: String, _ a: CIImage, _ b: CIImage, _ q: Double, _ r: CGRect) -> CIImage {
        let W = r.width, H = r.height, p = CGFloat(q), solid = { (c: CIColor) in CIImage(color: c).cropped(to: r) }
        func cut(_ x: CGFloat, _ y: CGFloat, _ w: CGFloat, _ h: CGFloat) -> CIImage { b.cropped(to: CGRect(x: x, y: y, width: max(0, w), height: max(0, h))).composited(over: a) }
        func move(_ i: CIImage, _ x: CGFloat, _ y: CGFloat) -> CIImage { i.transformed(by: CGAffineTransform(translationX: x, y: y)) }
        func ramp(_ p0: CGPoint, _ p1: CGPoint) -> CIImage {
            let f = CIFilter.linearGradient()
            f.point0 = p0
            f.point1 = p1
            f.color0 = .white
            f.color1 = .black
            return (f.outputImage ?? CIImage(color: .white)).cropped(to: r)
        }
        func disk(_ rad: CGFloat, _ inside: CIColor, _ outside: CIColor) -> CIImage {
            let f = CIFilter.radialGradient()
            f.center = CGPoint(x: r.midX, y: r.midY)
            f.radius0 = Float(max(0, rad))
            f.radius1 = Float(max(0, rad) + W * 0.02 + 1)
            f.color0 = inside
            f.color1 = outside
            return (f.outputImage ?? solid(inside)).cropped(to: r)
        }
        func grow(_ i: CIImage, _ sx: CGFloat, _ sy: CGFloat) -> CIImage { place(i, sx, sy, 0, CGPoint(x: r.midX, y: r.midY)) }
        let diag = hypot(W, H) / 2
        var o: CIImage
        switch id {
        case "fadewhite", "fadeblack":
            let m = solid(id == "fadewhite" ? .white : .black)
            o = q < 0.5 ? mix(a, m, q * 2) : mix(m, b, q * 2 - 1)
        case "vertopen": o = cut(W * (1 - p) / 2, 0, W * p, H)
        case "circleopen": o = masked(b, a, disk(p * diag * 1.05 - W * 0.02, .white, .black))
        case "circleclose": o = masked(b, a, disk((1 - p) * diag * 1.05 - W * 0.02, .black, .white))
        case "wipeup": o = cut(0, 0, W, H * p)
        case "wipeleft": o = cut(W * (1 - p), 0, W * p, H)
        case "wiperight": o = cut(0, 0, W * p, H)
        case "blinds":
            o = a
            let n = 8, h = H / CGFloat(n)
            for i in 0..<n { o = b.cropped(to: CGRect(x: 0, y: CGFloat(i) * h, width: W, height: h * p)).composited(over: o) }
        case "dissolve": o = masked(b, a, noise(r, seed: 1, gain: 12, offset: 13 * q - 12, scale: max(1, W / 540)))
        case "slideleft": o = move(b, W * (1 - p), 0).composited(over: move(a, -W * p, 0))
        case "slideright": o = move(b, -W * (1 - p), 0).composited(over: move(a, W * p, 0))
        case "slideup": o = move(b, 0, -H * (1 - p)).composited(over: move(a, 0, H * p))
        case "slidedown": o = move(b, 0, H * (1 - p)).composited(over: move(a, 0, -H * p))
        case "smoothleft": let x = W * (1.3 - 1.6 * p); o = masked(b, a, ramp(CGPoint(x: x + W * 0.3, y: 0), CGPoint(x: x, y: 0)))
        case "smoothright": let x = W * (1.6 * p - 0.3); o = masked(b, a, ramp(CGPoint(x: x - W * 0.3, y: 0), CGPoint(x: x, y: 0)))
        case "diagtl":
            let l = W + H, s = l * (1.2 * p - 0.2)
            // Pastki o‘ngdan yuqori chapga
            o = masked(b, a, ramp(CGPoint(x: W - s / 2, y: s / 2), CGPoint(x: W - (s + l * 0.2) / 2, y: (s + l * 0.2) / 2)))
        case "radial":
            let n: CGFloat = 256
            let g = Art.canvas(n, n) { c in
                c.setFillColor(UIColor.white.cgColor)
                c.move(to: CGPoint(x: n / 2, y: n / 2))
                c.addArc(center: CGPoint(x: n / 2, y: n / 2), radius: n, startAngle: -.pi / 2, endAngle: -.pi / 2 + 2 * .pi * p, clockwise: false)
                c.closePath()
                c.fillPath()
            }
            if let g {
                let f = CIFilter.blendWithAlphaMask()
                f.inputImage = b
                f.backgroundImage = a
                f.maskImage = CIImage(cgImage: g, options: [.colorSpace: NSNull()]).transformed(by: CGAffineTransform(scaleX: W / n, y: H / n))
                o = f.outputImage ?? b
            } else { o = mix(a, b, q) }
        case "zoomin":
            let e = CGFloat(Keys.ease(min(1, q / 0.7)))
            o = mix(grow(a, 1 + 1.6 * e, 1 + 1.6 * e).cropped(to: r), b, max(0, (q - 0.4) / 0.6))
        case "pixelize":
            let f = CIFilter.pixellate()
            f.inputImage = mix(a, b, min(1, max(0, (q - 0.3) / 0.4))).clampedToExtent()
            f.center = .zero
            f.scale = Float(max(1, W / 14 * (1 - abs(2 * p - 1))))
            o = f.outputImage ?? b
        case "hblur":
            let f = CIFilter.motionBlur()
            f.inputImage = mix(a, b, q).cropped(to: r).clampedToExtent()
            f.radius = Float(W * 0.12 * (1 - abs(2 * p - 1)))
            f.angle = 0
            o = f.outputImage ?? b
        case "squeezev": o = p > 0.995 ? b : grow(a, 1, 1 - p).composited(over: b)
        case "rectcrop":
            let k = abs(2 * p - 1), s = q < 0.5 ? a : b
            o = s.cropped(to: CGRect(x: W * (1 - k) / 2, y: H * (1 - k) / 2, width: W * k, height: H * k)).composited(over: solid(.black))
        default: o = mix(a, b, q)
        }
        return o.cropped(to: r)
    }
}
