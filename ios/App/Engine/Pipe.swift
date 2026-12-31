import AVFoundation
import AYCore
import CoreImage

/// Kadr va ovozni aniq sonda MP4 faylga yozadi. Eksport ham, klipni qayta ishlash ham shundan foydalanadi.
enum Pipe {
    static let rate = 44100

    static func bitrate(_ w: Int, _ h: Int, _ fps: Int, _ quality: Int) -> Int {
        let q = [0.55, 1, 1.7][min(2, max(0, quality))], f = 30 * pow(Double(fps) / 30, 0.7)
        return Int(Double(w * h) * f * 0.19 * q)
    }

    /// video — navbatdagi kadr (tugasa nil, oxirgisi takrorlanadi); audio — stereo namunalar (tugasa nil, jimlik bilan to‘ldiriladi).
    static func write(to out: URL, width: Int, height: Int, fps: Int, frames: Int, bitrate: Int, artwork: Data? = nil,
                      video: @escaping () throws -> CVPixelBuffer?, audio: @escaping () throws -> [Float]?, progress: @escaping (Double) -> Void) async throws {
        try? FileManager.default.removeItem(at: out)
        let w = try AVAssetWriter(outputURL: out, fileType: .mp4)
        w.shouldOptimizeForNetworkUse = true
        if let artwork {
            let m = AVMutableMetadataItem()
            m.identifier = .commonIdentifierArtwork
            m.dataType = kCMMetadataBaseDataType_JPEG as String
            m.value = artwork as NSData
            w.metadata = [m]
        }
        let color = [AVVideoColorPrimariesKey: AVVideoColorPrimaries_ITU_R_709_2, AVVideoTransferFunctionKey: AVVideoTransferFunction_ITU_R_709_2, AVVideoYCbCrMatrixKey: AVVideoYCbCrMatrix_ITU_R_709_2]
        let vs: [String: Any] = [AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: width, AVVideoHeightKey: height, AVVideoColorPropertiesKey: color,
                                 AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: bitrate, AVVideoExpectedSourceFrameRateKey: fps, AVVideoMaxKeyFrameIntervalKey: fps * 2, AVVideoProfileLevelKey: AVVideoProfileLevelH264HighAutoLevel] as [String: Any]]
        let vi = AVAssetWriterInput(mediaType: .video, outputSettings: vs)
        vi.expectsMediaDataInRealTime = false
        vi.mediaTimeScale = CMTimeScale(fps * 1000)
        let ad = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: vi, sourcePixelBufferAttributes: nil)
        let ai = AVAssetWriterInput(mediaType: .audio, outputSettings: [AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: rate, AVNumberOfChannelsKey: 2, AVEncoderBitRateKey: 192_000])
        ai.expectsMediaDataInRealTime = false
        w.add(vi)
        w.add(ai)
        guard w.startWriting() else { throw w.error ?? AppError(tr("Video yozuvchi ochilmadi", "Не удалось начать запись")) }
        w.startSession(atSourceTime: .zero)

        func ready(_ i: AVAssetWriterInput) async throws {
            while !i.isReadyForMoreMediaData {
                try Task.checkCancellation()
                if w.status != .writing { throw w.error ?? AppError(tr("Video yozilmadi", "Видео не записалось")) }
                try await Task.sleep(nanoseconds: 2_000_000)
            }
            try Task.checkCancellation()
        }
        do {
            try await withThrowingTaskGroup(of: Void.self) { g in
                g.addTask {
                    var last: CVPixelBuffer?, done = false
                    for n in 0..<frames {
                        try await ready(vi)
                        try autoreleasepool {
                            if !done { if let b = try video() { last = b } else { done = true } }
                            guard let last else { throw AppError(tr("Kadr o‘qilmadi", "Кадр не прочитан")) }
                            if !ad.append(last, withPresentationTime: CMTime(value: CMTimeValue(n), timescale: CMTimeScale(fps))) { throw w.error ?? AppError(tr("Kadr yozilmadi", "Кадр не записан")) }
                        }
                        if n % 3 == 0 { progress(Double(n) / Double(frames)) }
                    }
                    vi.markAsFinished()
                }
                g.addTask {
                    let total = Int((Double(frames) / Double(fps) * Double(rate)).rounded())
                    var pos = 0, buf: [Float] = [], lim = Limiter(), ended = false
                    while pos < total {
                        while buf.count < 8192, !ended {
                            if let x = try audio() { buf += lim.process(x) } else { buf += lim.process([], last: true); ended = true }
                        }
                        let n = min(4096, total - pos)
                        var part = Array(buf.prefix(n * 2))
                        buf.removeFirst(part.count)
                        if part.count < n * 2 { part += [Float](repeating: 0, count: n * 2 - part.count) }
                        try await ready(ai)
                        guard let s = sample(part, at: pos) else { throw AppError(tr("Ovoz yozilmadi", "Звук не записан")) }
                        if !ai.append(s) { throw w.error ?? AppError(tr("Ovoz yozilmadi", "Звук не записан")) }
                        pos += n
                    }
                    ai.markAsFinished()
                }
                try await g.waitForAll()
            }
        } catch {
            w.cancelWriting()
            try? FileManager.default.removeItem(at: out)
            throw error
        }
        w.endSession(atSourceTime: CMTime(value: CMTimeValue(frames), timescale: CMTimeScale(fps)))
        await w.finishWriting()
        if w.status != .completed { throw w.error ?? AppError(tr("Video yakunlanmadi", "Видео не завершено")) }
        progress(1)
    }

    /// Stereo Float → 16-bitli namuna buferi.
    static func sample(_ x: [Float], at pos: Int) -> CMSampleBuffer? {
        let n = x.count / 2, bytes = n * 4
        var d = AudioStreamBasicDescription(mSampleRate: Double(rate), mFormatID: kAudioFormatLinearPCM, mFormatFlags: kAudioFormatFlagIsSignedInteger | kAudioFormatFlagIsPacked, mBytesPerPacket: 4, mFramesPerPacket: 1, mBytesPerFrame: 4, mChannelsPerFrame: 2, mBitsPerChannel: 16, mReserved: 0)
        var f: CMAudioFormatDescription?
        guard CMAudioFormatDescriptionCreate(allocator: nil, asbd: &d, layoutSize: 0, layout: nil, magicCookieSize: 0, magicCookie: nil, extensions: nil, formatDescriptionOut: &f) == noErr, let f else { return nil }
        let pcm = x.map { Int16(max(-1, min(1, $0)) * 32767) }
        var b: CMBlockBuffer?
        guard CMBlockBufferCreateWithMemoryBlock(allocator: nil, memoryBlock: nil, blockLength: bytes, blockAllocator: nil, customBlockSource: nil, offsetToData: 0, dataLength: bytes, flags: kCMBlockBufferAssureMemoryNowFlag, blockBufferOut: &b) == noErr, let b else { return nil }
        let ok = pcm.withUnsafeBytes { CMBlockBufferReplaceDataBytes(with: $0.baseAddress!, blockBuffer: b, offsetIntoDestination: 0, dataLength: bytes) }
        guard ok == noErr else { return nil }
        var s: CMSampleBuffer?
        guard CMAudioSampleBufferCreateReadyWithPacketDescriptions(allocator: nil, dataBuffer: b, formatDescription: f, sampleCount: n, presentationTimeStamp: CMTime(value: CMTimeValue(pos), timescale: CMTimeScale(rate)), packetDescriptions: nil, sampleBufferOut: &s) == noErr else { return nil }
        return s
    }
}

/// Kompozitsiyadan kadr va ovoz o‘quvchi.
final class Source {
    private let vr: AVAssetReader?, vo: AVAssetReaderVideoCompositionOutput?
    private let ar: AVAssetReader?, ao: AVAssetReaderAudioMixOutput?

    init(_ b: Built, from: Us = 0, to: Us, video: Bool = true, audio: Bool = true) async throws {
        let range = CMTimeRange(start: CMTime(us: from), end: CMTime(us: to))
        if video {
            let r = try AVAssetReader(asset: b.asset)
            let o = AVAssetReaderVideoCompositionOutput(videoTracks: try await b.asset.loadTracks(withMediaType: .video), videoSettings: [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA])
            o.videoComposition = b.video
            o.alwaysCopiesSampleData = false
            r.timeRange = range
            r.add(o)
            vr = r
            vo = o
        } else { vr = nil; vo = nil }
        let tracks = audio ? try await b.asset.loadTracks(withMediaType: .audio) : []
        if !tracks.isEmpty {
            let r = try AVAssetReader(asset: b.asset)
            let s: [String: Any] = [AVFormatIDKey: kAudioFormatLinearPCM, AVSampleRateKey: Pipe.rate, AVNumberOfChannelsKey: 2, AVLinearPCMBitDepthKey: 32, AVLinearPCMIsFloatKey: true, AVLinearPCMIsBigEndianKey: false, AVLinearPCMIsNonInterleaved: false]
            let o = AVAssetReaderAudioMixOutput(audioTracks: tracks, audioSettings: s)
            o.audioMix = b.mix
            o.audioTimePitchAlgorithm = .spectral
            o.alwaysCopiesSampleData = false
            r.timeRange = range
            r.add(o)
            ar = r
            ao = o
        } else { ar = nil; ao = nil }
        if let vr, !vr.startReading() { throw vr.error ?? AppError(tr("Video o‘qilmadi", "Видео не читается")) }
        if let ar, !ar.startReading() { throw ar.error ?? AppError(tr("Ovoz o‘qilmadi", "Звук не читается")) }
    }

    func frame() throws -> CVPixelBuffer? {
        guard let vr, let vo else { return nil }
        while let s = vo.copyNextSampleBuffer() { if let b = CMSampleBufferGetImageBuffer(s) { return b } }
        if vr.status == .failed { throw vr.error ?? AppError(tr("Video o‘qilmadi", "Видео не читается")) }
        return nil
    }
    func sound() throws -> [Float]? {
        guard let ar, let ao else { return nil }
        while let s = ao.copyNextSampleBuffer() {
            guard let d = CMSampleBufferGetDataBuffer(s) else { continue }
            let n = CMBlockBufferGetDataLength(d)
            guard n > 0 else { continue }
            var x = [Float](repeating: 0, count: n / 4)
            x.withUnsafeMutableBytes { p in _ = CMBlockBufferCopyDataBytes(d, atOffset: 0, dataLength: n, destination: p.baseAddress!) }
            return x
        }
        if ar.status == .failed { throw ar.error ?? AppError(tr("Ovoz o‘qilmadi", "Звук не читается")) }
        return nil
    }
    func cancel() { vr?.cancelReading(); ar?.cancelReading() }
}
