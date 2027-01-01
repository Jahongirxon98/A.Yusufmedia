import AYCore
import CoreImage
import Metal
import UIKit

/// Shablonli kadrni Metal shaderlari bilan chizadi: kliplar, o‘tishlar, effektlar, rang va ramkalar. Hisob Android bilan bir xil ([KScene]).
final class KRender {
    static let shared = KRender()
    private let dev: MTLDevice, queue: MTLCommandQueue, pipes: [String: MTLRenderPipelineState], fields: [String: [(name: String, type: String)]]
    private var pool: [String: MTLTexture] = [:]
    private let lock = NSLock()

    private init?() {
        guard let d = MTLCreateSystemDefaultDevice(), let q = d.makeCommandQueue(),
              let src = try? String(contentsOf: Library.url("kesma/kesma.metal.txt"), encoding: .utf8), let map = try? String(contentsOf: Library.url("kesma/maydon.txt"), encoding: .utf8) else { return nil }
        dev = d
        queue = q
        var f: [String: [(name: String, type: String)]] = [:], p: [String: MTLRenderPipelineState] = [:]
        for line in map.split(separator: "\n") {
            let w = line.split(separator: " ").map(String.init)
            f[w[0]] = w.dropFirst().map { x in let y = x.split(separator: ":").map(String.init); return (y[0], y[1]) }
        }
        do {
            let lib = try d.makeLibrary(source: src, options: nil)
            for n in ["A", "T", "L"] {
                let r = MTLRenderPipelineDescriptor()
                r.vertexFunction = lib.makeFunction(name: "kv")
                r.fragmentFunction = lib.makeFunction(name: "f" + n)
                r.colorAttachments[0].pixelFormat = .bgra8Unorm
                p[n] = try d.makeRenderPipelineState(descriptor: r)
            }
        } catch {
            print("Metal:", error)
            return nil
        }
        fields = f
        pipes = p
    }

    private func texture(_ key: String, _ w: Int, _ h: Int, mip: Bool) -> MTLTexture? {
        let id = "\(key)_\(w)x\(h)_\(mip)"
        if let t = pool[id] { return t }
        if pool.count > 24 { pool.removeAll() }
        let d = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: .bgra8Unorm, width: w, height: h, mipmapped: mip)
        d.usage = [.shaderRead, .shaderWrite, .renderTarget]
        d.storageMode = .private
        let t = dev.makeTexture(descriptor: d)
        pool[id] = t
        return t
    }

    /// Qiymatlarni Metal struct joylashuvi bo‘yicha yozadi.
    private func bytes(_ n: String, _ get: (String) -> [Double]) -> [UInt8] {
        var b: [UInt8] = []
        func pad(_ a: Int) { while b.count % a != 0 { b.append(0) } }
        func put(_ x: Double) { withUnsafeBytes(of: Float(x)) { b += Array($0) } }
        for (name, type) in fields[n]! {
            let v = get(name)
            func at(_ i: Int) -> Double { i < v.count ? v[i] : 0 }
            switch type {
            case "int": pad(4); withUnsafeBytes(of: Int32(at(0))) { b += Array($0) }
            case "float2": pad(8); put(at(0)); put(at(1))
            case "float3": pad(16); for i in 0..<3 { put(at(i)) }; put(0)
            case "float4": pad(16); for i in 0..<4 { put(at(i)) }
            case "float3x3": pad(16); for c in 0..<3 { for r in 0..<3 { put(at(r * 3 + c)) }; put(0) }
            default: pad(4); put(at(0))
            }
        }
        pad(16)
        return b
    }

    /// frames — klip id bo‘yicha rasmlar (boshi 0,0 da, kesilmagan va burilmagan). Natija: size o‘lchamli kadr.
    func draw(_ s: KScene, size: CGSize, frames: (Clip) -> CIImage?) -> CIImage? {
        lock.lock()
        defer { lock.unlock() }
        let W = Int(size.width), H = Int(size.height)
        guard W > 0, H > 0, let cb = queue.makeCommandBuffer(), let scene = texture("sahna", W, H, mip: false), let out = makeOut(W, H) else { return nil }
        let cap = CGFloat(min(W, H)) * 1.25
        func load(_ i: KScene.Item, _ k: String) -> MTLTexture? {
            guard let img = frames(i.seg.clip), img.extent.width > 1, img.extent.height > 1 else { return nil }
            let e = img.extent, z = min(1, cap * CGFloat(max(1, i.x[0])) / min(e.width, e.height)), w = max(2, Int(e.width * z)), h = max(2, Int(e.height * z)), mip = !i.seg.clip.fill
            guard let t = texture("klip" + k, w, h, mip: mip) else { return nil }
            // Core Image pastdan yuqoriga chizadi: teksturaning birinchi qatori rasmning tepasi bo‘lishi uchun ag‘dariladi
            let f = img.transformed(by: CGAffineTransform(translationX: -e.minX, y: -e.minY).concatenating(CGAffineTransform(scaleX: CGFloat(w) / e.width, y: CGFloat(h) / e.height)))
            let d = CIRenderDestination(mtlTexture: t, commandBuffer: cb)
            d.isFlipped = true
            d.colorSpace = nil
            _ = try? Painter.context.startTask(toRender: f.clampedToExtent(), from: CGRect(x: 0, y: 0, width: w, height: h), to: d, at: .zero)
            if mip, let bl = cb.makeBlitCommandEncoder() { bl.generateMipmaps(for: t); bl.endEncoding() }
            return t
        }
        guard let ta = load(s.a, "a") else { return nil }
        let b = s.b ?? s.a, tb = s.b == nil ? ta : load(b, "b") ?? ta, res = [Double(W), Double(H)]
        func pass(_ n: String, _ to: MTLTexture, _ tex: [MTLTexture], _ get: (String) -> [Double]) {
            let r = MTLRenderPassDescriptor()
            r.colorAttachments[0].texture = to
            r.colorAttachments[0].loadAction = .dontCare
            r.colorAttachments[0].storeAction = .store
            guard let e = cb.makeRenderCommandEncoder(descriptor: r) else { return }
            e.setRenderPipelineState(pipes[n]!)
            let u = bytes(n, get)
            u.withUnsafeBytes { e.setFragmentBytes($0.baseAddress!, length: $0.count, index: 0) }
            for (i, t) in tex.enumerated() { e.setFragmentTexture(t, index: i) }
            e.drawPrimitives(type: .triangle, vertexStart: 0, vertexCount: 3)
            e.endEncoding()
        }
        pass(s.tr > 0 ? "T" : "A", scene, [ta, tb]) { n in
            switch n {
            case "res": return res
            case "sA": return s.a.s
            case "sB": return b.s
            case "xA": return s.a.x
            case "xB": return b.x
            case "fA": return s.a.f
            case "fB": return b.f
            case "mA": return s.a.m
            case "mB": return b.m
            case "oA": return s.a.o
            case "oB": return b.o
            case "bgc": return s.bgc
            case "tr": return [Double(s.tr)]
            case "pr": return [s.pr]
            default: return [0]
            }
        }
        pass("L", out, [scene]) { n in
            switch n {
            case "res": return res
            case "lay": return [Double(s.lay)]
            case "winMode": return [Double(s.win)]
            case "win": return s.r
            case "winBg": return s.bg
            case "winTilt": return [s.tilt]
            case "time": return [s.time]
            case "toneS": return s.toneS
            case "toneH": return s.toneH
            case "cm": return s.cm
            default: return [s.v(n)]
            }
        }
        cb.commit()
        cb.waitUntilCompleted()
        guard cb.status == .completed, let i = CIImage(mtlTexture: out, options: [.colorSpace: NSNull()]) else { return nil }
        return i.transformed(by: CGAffineTransform(scaleX: 1, y: -1).concatenating(CGAffineTransform(translationX: 0, y: size.height)))
    }

    /// Natija teksturasi navbat bilan ishlatiladi: oldingi kadr hali ekranda bo‘lishi mumkin.
    private var turn = 0
    private func makeOut(_ w: Int, _ h: Int) -> MTLTexture? { turn = (turn + 1) % 4; return texture("natija\(turn)", w, h, mip: false) }
}
