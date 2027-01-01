import AVFoundation
import AYCore
import CoreImage

/// Tahrir paytida almashtiriladigan loyiha: kompozitsiyani qayta qurmasdan rang, matn va joylashuv yangilanadi.
final class LiveBox: @unchecked Sendable {
    private let lock = NSLock()
    private var painter: Painter
    init(_ p: Project) { painter = Painter(p) }
    var value: Painter {
        get { lock.lock(); defer { lock.unlock() }; return painter }
        set { lock.lock(); painter = newValue; lock.unlock() }
    }
}

final class Instruction: NSObject, AVVideoCompositionInstructionProtocol {
    struct Source { let track: CMPersistentTrackID, id: String, orient: CGImagePropertyOrientation }
    let timeRange: CMTimeRange
    let enablePostProcessing = false
    let containsTweening = true
    let requiredSourceTrackIDs: [NSValue]?
    let passthroughTrackID = kCMPersistentTrackID_Invalid
    let sources: [Source], box: LiveBox
    init(_ r: CMTimeRange, blank: CMPersistentTrackID, _ s: [Source], _ b: LiveBox) {
        timeRange = r
        sources = s
        box = b
        requiredSourceTrackIDs = ([blank] + s.map(\.track)).map { NSNumber(value: $0) }
    }
}

final class Compositor: NSObject, AVVideoCompositing {
    let sourcePixelBufferAttributes: [String: Any]? = [kCVPixelBufferPixelFormatTypeKey as String: [kCVPixelFormatType_420YpCbCr8BiPlanarFullRange, kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange, kCVPixelFormatType_32BGRA], kCVPixelBufferMetalCompatibilityKey as String: true]
    let requiredPixelBufferAttributesForRenderContext: [String: Any] = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA, kCVPixelBufferMetalCompatibilityKey as String: true]
    let supportsHDRSourceFrames = false
    let supportsWideColorSourceFrames = false
    private let queue = DispatchQueue(label: "uz.ramzfilm.kadr", qos: .userInteractive)
    private var last: [String: CIImage] = [:]
    private let lock = NSLock()
    private var epoch = 0

    func renderContextChanged(_ c: AVVideoCompositionRenderContext) {}
    func cancelAllPendingVideoCompositionRequests() { lock.lock(); epoch += 1; lock.unlock() }

    func startRequest(_ q: AVAsynchronousVideoCompositionRequest) {
        lock.lock()
        let e = epoch
        lock.unlock()
        queue.async { [self] in
            lock.lock()
            let stale = e != epoch
            lock.unlock()
            if stale { q.finishCancelledRequest(); return }
            autoreleasepool {
                guard let ins = q.videoCompositionInstruction as? Instruction, let out = q.renderContext.newPixelBuffer() else {
                    q.finish(with: AppError(tr("Kadr tayyorlanmadi", "Кадр не подготовлен")))
                    return
                }
                var fr: [String: CIImage] = [:]
                for s in ins.sources {
                    if let b = q.sourceFrame(byTrackID: s.track) {
                        let i = CIImage(cvPixelBuffer: b, options: [.colorSpace: NSNull()])
                        fr[s.id] = s.orient == .up ? i : Painter.zeroed(i.oriented(s.orient))
                    } else if let i = last[s.id] { fr[s.id] = i }
                }
                // Klip oxirida kadr yetmay qolsa, qora emas, oxirgi kadr ko‘rinadi
                last = fr
                let i = ins.box.value.render(at: q.compositionTime.us, size: q.renderContext.size, frames: fr)
                Painter.context.render(i, to: out, bounds: CGRect(origin: .zero, size: q.renderContext.size), colorSpace: nil)
                CVBufferSetAttachment(out, kCVImageBufferColorPrimariesKey, kCVImageBufferColorPrimaries_ITU_R_709_2, .shouldPropagate)
                CVBufferSetAttachment(out, kCVImageBufferTransferFunctionKey, kCVImageBufferTransferFunction_ITU_R_709_2, .shouldPropagate)
                CVBufferSetAttachment(out, kCVImageBufferYCbCrMatrixKey, kCVImageBufferYCbCrMatrix_ITU_R_709_2, .shouldPropagate)
                q.finish(withComposedVideoFrame: out)
            }
        }
    }
}

/// Loyihadan ijro va eksport uchun kompozitsiya quradi.
struct Built {
    let asset: AVMutableComposition, video: AVMutableVideoComposition, mix: AVMutableAudioMix, box: LiveBox
    /// Yo‘qolgan yoki ochilmagan fayllar.
    let missing: [String]
}

enum Composer {
    /// Kompozitsiyani qayta qurish kerakmi: fayl, vaqt yoki ovoz o‘zgarsa kalit o‘zgaradi. Rang, matn va joylashuv kirmaydi.
    static func key(_ p: Project) -> String {
        var s = "\(p.id)|\(p.aspect)|\(p.duck)|\(p.totalUs)"
        for g in p.segs {
            let c = g.clip
            s += "|\(c.id),\(c.path),\(c.inUs),\(c.outUs),\(c.speed),\(g.overlapUs),\(c.audioFx),\(c.denoise),\(c.volume),\(c.muted),\(c.ramp)"
        }
        for l in p.layers where l.kind == .video { s += "|\(l.id),\(l.path),\(p.start(l)),\(p.end(l)),\(l.inUs),\(l.speed),\(l.volume)" }
        for a in p.audios { s += "|\(a.path),\(a.startUs),\(a.inUs),\(a.outUs),\(a.audioFx),\(a.denoise),\(a.volume),\(a.muted),\(a.voice),\(a.fadeInUs),\(a.fadeOutUs)" }
        return s
    }

    static func orientation(_ m: CGAffineTransform) -> CGImagePropertyOrientation {
        func r(_ v: CGFloat) -> Int { Int(v.rounded()) }
        switch (r(m.a), r(m.b), r(m.c), r(m.d)) {
        case (0, 1, -1, 0): return .right
        case (0, -1, 1, 0): return .left
        case (-1, 0, 0, -1): return .down
        case (-1, 0, 0, 1): return .upMirrored
        case (1, 0, 0, -1): return .downMirrored
        case (0, 1, 1, 0): return .leftMirrored
        case (0, -1, -1, 0): return .rightMirrored
        default: return .up
        }
    }

    private struct Sound { let track: AVMutableCompositionTrack, gains: [Gain], start: Us, end: Us, voice: Bool }

    static func build(_ p: Project, short: Int, fps: Int) async throws -> Built {
        let comp = AVMutableComposition(), total = p.totalUs, box = LiveBox(p)
        var missing: [String] = []
        let precise = [AVURLAssetPreferPreciseDurationAndTimingKey: true]

        // Bo‘sh video yo‘lak vaqtni to‘ldirib turadi: rasm va matnli joylarda ham kadr so‘raladi
        let bu = AVURLAsset(url: Library.url("ios_bosh.mp4"), options: precise)
        guard let bt = try await bu.loadTracks(withMediaType: .video).first, let blank = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid) else { throw AppError(tr("Ilova fayli yetishmayapti. Qayta o‘rnating.", "Не хватает файла приложения. Переустановите.")) }
        let bd = try await bu.load(.duration).us
        var at: Us = 0
        while at < total {
            let n = min(bd, total - at)
            try blank.insertTimeRange(CMTimeRange(start: .zero, duration: CMTime(us: n)), of: bt, at: CMTime(us: at))
            at += n
        }

        struct Piece { let id: String, start: Us, end: Us, track: CMPersistentTrackID, orient: CGImagePropertyOrientation }
        var pieces: [Piece] = [], lanes: [AVMutableCompositionTrack] = []
        func lane(_ i: Int) -> AVMutableCompositionTrack {
            while lanes.count <= i { lanes.append(comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid)!) }
            return lanes[i]
        }
        func addVideo(_ u: URL, _ id: String, from: Us, need: Us, start: Us, end: Us, lane k: Int, ramp: String = "none") async throws -> Bool {
            let a = AVURLAsset(url: u, options: precise)
            guard let t = try? await a.loadTracks(withMediaType: .video).first, let (m, tr) = try? await t.load(.preferredTransform, .timeRange) else { return false }
            let s = tr.start.us + min(from, max(0, tr.duration.us - 1)), len = min(need, tr.end.us - s)
            guard len > 0 else { return false }
            let c = lane(k)
            if ramp != "none" {
                // Egri chiziq mayda bo‘laklarga bo‘linadi, har biri o‘z tezligida
                let n = 16, total = Double(end - start)
                var at = start
                for i in 0..<n {
                    let a = Us(Double(len) * KScene.ramp(ramp, Double(i) / Double(n))), b = Us(Double(len) * KScene.ramp(ramp, Double(i + 1) / Double(n))), next = start + Us(total * Double(i + 1) / Double(n))
                    if b - a > 500, next > at {
                        try c.insertTimeRange(CMTimeRange(start: CMTime(us: s + a), duration: CMTime(us: b - a)), of: t, at: CMTime(us: at))
                        c.scaleTimeRange(CMTimeRange(start: CMTime(us: at), duration: CMTime(us: b - a)), toDuration: CMTime(us: next - at))
                    }
                    at = next
                }
                pieces.append(Piece(id: id, start: start, end: end, track: c.trackID, orient: orientation(m)))
                return true
            }
            try c.insertTimeRange(CMTimeRange(start: CMTime(us: s), duration: CMTime(us: len)), of: t, at: CMTime(us: start))
            // Manba sal qisqa bo‘lsa ham tezlik o‘zgarmaydi, oxirgi kadr ushlab turiladi
            let out = Us((Double(len) * Double(end - start) / Double(need)).rounded())
            if out != len { c.scaleTimeRange(CMTimeRange(start: CMTime(us: start), duration: CMTime(us: len)), toDuration: CMTime(us: out)) }
            pieces.append(Piece(id: id, start: start, end: end, track: c.trackID, orient: orientation(m)))
            return true
        }

        var sounds: [Sound] = [], aLanes: [(track: AVMutableCompositionTrack, end: Us)] = []
        func addSound(_ u: URL, from: Us, need: Us, start: Us, end: Us, gains: [Gain], voice: Bool) async throws {
            let a = AVURLAsset(url: u, options: precise)
            guard end > start, let t = try? await a.loadTracks(withMediaType: .audio).first, let r = try? await t.load(.timeRange) else { return }
            let s = r.start.us + from, len = min(need, r.end.us - s)
            guard len > 1000 else { return }
            let k: Int
            if let i = aLanes.firstIndex(where: { $0.end <= start }) { k = i } else {
                aLanes.append((comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid)!, 0))
                k = aLanes.count - 1
            }
            let c = aLanes[k].track
            try c.insertTimeRange(CMTimeRange(start: CMTime(us: s), duration: CMTime(us: len)), of: t, at: CMTime(us: start))
            let out = Us((Double(len) * Double(end - start) / Double(need)).rounded())
            if abs(out - len) > 1 { c.scaleTimeRange(CMTimeRange(start: CMTime(us: start), duration: CMTime(us: len)), toDuration: CMTime(us: out)) }
            aLanes[k].end = max(end, start + out)
            sounds.append(Sound(track: c, gains: gains, start: start, end: end, voice: voice))
        }

        let segs = p.segs
        for s in segs {
            let c = s.clip, u = Media.url(p.id, c.path)
            guard FileManager.default.fileExists(atPath: u.path) else { missing.append(c.path); continue }
            if c.isPhoto { continue }
            // Klip oxiriga bir kadr zaxira: yaxlitlashda bo‘sh kadr chiqmaydi
            let spare = min(Us(40_000 * c.speed), max(0, c.srcDurUs - c.outUs)), tail = Us(Double(spare) / c.speed)
            if !(try await addVideo(u, c.id, from: c.inUs, need: c.outUs - c.inUs + spare, start: s.startUs, end: s.endUs + tail, lane: s.index % 2, ramp: c.ramp)) { missing.append(c.path); continue }
            if c.hasAudio, !c.muted, c.volume > 0 {
                let f = try await PCM.processed(u, fx: c.audioFx, denoise: c.denoise, gain: c.volume)
                // Bitta videoning uzluksiz davomi bo‘lsa, ulanish joyida ovoz pasaymaydi
                func joined(_ a: Clip, _ b: Clip) -> Bool { a.path == b.path && a.outUs == b.inUs && a.volume == b.volume && b.hasAudio && !b.muted && a.audioFx == b.audioFx && a.denoise == b.denoise }
                let prev = s.index > 0 ? segs[s.index - 1] : nil, next = s.index + 1 < segs.count ? segs[s.index + 1] : nil
                let into: Us = prev.map { $0.overlapUs > 0 ? $0.overlapUs : joined($0.clip, c) ? 1 : 8000 } ?? 8000
                let out: Us = s.overlapUs > 0 ? s.overlapUs : (next.map { joined(c, $0.clip) } ?? false) ? 1 : 8000
                let g = Gain.fade(start: s.startUs, end: s.endUs, into: into, out: out, volume: min(1, c.volume))
                try await addSound(f, from: c.inUs, need: c.outUs - c.inUs, start: s.startUs, end: s.endUs, gains: g, voice: true)
            }
        }
        let vl = p.layers.filter { $0.kind == .video && min(total, p.end($0)) > p.start($0) }
        let lk = Lanes.assign(vl.map { (p.start($0), min(total, p.end($0)) + 60_000) })
        for (i, l) in vl.enumerated().sorted(by: { p.start($0.element) < p.start($1.element) }) {
            let u = Media.url(p.id, l.path), s = p.start(l), e = min(total, p.end(l))
            guard FileManager.default.fileExists(atPath: u.path) else { missing.append(l.path); continue }
            let need = Us(Double(e - s) * l.speed)
            if !(try await addVideo(u, l.id, from: l.inUs, need: need, start: s, end: e, lane: 2 + lk[i])) { missing.append(l.path); continue }
            if l.hasAudio, l.volume > 0 {
                let f = try await PCM.processed(u, fx: "none", denoise: false, gain: l.volume)
                try await addSound(f, from: l.inUs, need: need, start: s, end: e, gains: Gain.fade(start: s, end: e, into: 8000, out: 8000, volume: min(1, l.volume)), voice: true)
            }
        }
        for l in p.layers where l.kind == .image && !Media.exists(p.id, l.path) { missing.append(l.path) }
        for a in p.audios where a.startUs < total {
            let u = Media.url(p.id, a.path)
            guard FileManager.default.fileExists(atPath: u.path) else { missing.append(a.path); continue }
            if a.muted || a.volume <= 0 { continue }
            let f = try await PCM.processed(u, fx: a.audioFx, denoise: a.denoise, gain: a.volume), e = min(total, a.endUs)
            let g = Gain.fade(start: a.startUs, end: e, into: max(8000, a.fadeInUs), out: max(20_000, a.fadeOutUs), volume: min(1, a.volume))
            try await addSound(f, from: a.inUs, need: e - a.startUs, start: a.startUs, end: e, gains: g, voice: a.voice)
        }

        // Kadr ko‘rsatmalari: har bir boshlanish va tugashda yangi oraliq
        var cuts: Set<Us> = [0, total]
        for q in pieces { cuts.insert(min(total, q.start)); cuts.insert(min(total, q.end)) }
        let cs = cuts.sorted()
        var ins: [Instruction] = []
        for (a, b) in zip(cs, cs.dropFirst()) where b > a {
            let s = pieces.filter { $0.start < b && $0.end > a }.map { Instruction.Source(track: $0.track, id: $0.id, orient: $0.orient) }
            ins.append(Instruction(CMTimeRange(start: CMTime(us: a), end: CMTime(us: b)), blank: blank.trackID, s, box))
        }
        let v = AVMutableVideoComposition()
        v.customVideoCompositorClass = Compositor.self
        v.instructions = ins
        v.frameDuration = CMTime(value: 1, timescale: CMTimeScale(fps))
        let z = p.size(short)
        v.renderSize = CGSize(width: z.w, height: z.h)
        v.colorPrimaries = AVVideoColorPrimaries_ITU_R_709_2
        v.colorTransferFunction = AVVideoTransferFunction_ITU_R_709_2
        v.colorYCbCrMatrix = AVVideoYCbCrMatrix_ITU_R_709_2

        let duck = p.duck ? await speech(p) : []
        return Built(asset: comp, video: v, mix: mix(sounds, duck), box: box, missing: missing)
    }

    private static func mix(_ s: [Sound], _ duck: [Gain]) -> AVMutableAudioMix {
        let m = AVMutableAudioMix()
        var by: [CMPersistentTrackID: AVMutableAudioMixInputParameters] = [:]
        for x in s.sorted(by: { $0.start < $1.start }) {
            let q = by[x.track.trackID] ?? { let n = AVMutableAudioMixInputParameters(track: x.track); n.audioTimePitchAlgorithm = .spectral; by[x.track.trackID] = n; return n }()
            let g = x.voice ? x.gains : Gain.mul(x.gains, duck, x.start, x.end)
            for (a, b) in zip(g, g.dropFirst()) where b.t > a.t {
                q.setVolumeRamp(fromStartVolume: Float(a.v), toEndVolume: Float(b.v), timeRange: CMTimeRange(start: CMTime(us: a.t), end: CMTime(us: b.t)))
            }
        }
        m.inputParameters = Array(by.values)
        return m
    }

    /// Nutq bor joylar bo‘yicha musiqa pasayish chizig‘i.
    private static func speech(_ p: Project) async -> [Gain] {
        guard p.audios.contains(where: { !$0.voice && !$0.muted }) else { return [] }
        var lv = [Float](repeating: 0, count: Int(p.totalUs / Duck.step) + 1)
        func add(_ u: URL, from: Us, speed: Double, vol: Double, start: Us, end: Us) async {
            let w = await Thumbs.shared.peaks(u)
            guard !w.isEmpty else { return }
            var t = start
            while t < end {
                let j = Int((Double(from) + Double(t - start) * speed) / Double(Duck.step)), i = Int(t / Duck.step)
                if j < w.count, i < lv.count { lv[i] = max(lv[i], w[j] * Float(vol)) }
                t += Duck.step
            }
        }
        for s in p.segs where s.clip.hasAudio && !s.clip.isPhoto && !s.clip.muted && s.clip.volume > 0 {
            await add(Media.url(p.id, s.clip.path), from: s.clip.inUs, speed: s.clip.speed, vol: s.clip.volume, start: s.startUs, end: s.endUs)
        }
        for a in p.audios where a.voice && !a.muted { await add(Media.url(p.id, a.path), from: a.inUs, speed: 1, vol: a.volume, start: a.startUs, end: min(p.totalUs, a.endUs)) }
        return Duck.curve(lv)
    }

    /// Bitta kadr rasmi (muqova, namuna).
    static func still(_ p: Project, at t: Us, short: Int) async throws -> CGImage? {
        let b = try await build(p, short: short, fps: 30)
        let g = AVAssetImageGenerator(asset: b.asset)
        g.videoComposition = b.video
        g.requestedTimeToleranceBefore = .zero
        g.requestedTimeToleranceAfter = .zero
        return try await g.image(at: CMTime(us: min(max(0, t), max(0, p.totalUs - 40_000)))).image
    }
}
