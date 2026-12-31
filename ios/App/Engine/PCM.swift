import AVFoundation
import AYCore

enum PCM {
    /// Faylning ovozini mono Float ko‘rinishida o‘qiydi.
    static func read(_ u: URL, rate: Double, from: Us = 0, to: Us? = nil) async throws -> [Float] {
        let a = AVURLAsset(url: u, options: [AVURLAssetPreferPreciseDurationAndTimingKey: true])
        guard let t = try await a.loadTracks(withMediaType: .audio).first else { return [] }
        let r = try AVAssetReader(asset: a)
        if let to { r.timeRange = CMTimeRange(start: CMTime(us: from), end: CMTime(us: to)) }
        let s: [String: Any] = [AVFormatIDKey: kAudioFormatLinearPCM, AVSampleRateKey: rate, AVNumberOfChannelsKey: 1, AVLinearPCMBitDepthKey: 32, AVLinearPCMIsFloatKey: true, AVLinearPCMIsBigEndianKey: false, AVLinearPCMIsNonInterleaved: false]
        let o = AVAssetReaderTrackOutput(track: t, outputSettings: s)
        r.add(o)
        r.startReading()
        var out: [Float] = []
        while let b = o.copyNextSampleBuffer() {
            try Task.checkCancellation()
            guard let d = CMSampleBufferGetDataBuffer(b) else { continue }
            let n = CMBlockBufferGetDataLength(d)
            var x = [Float](repeating: 0, count: n / 4)
            x.withUnsafeMutableBytes { p in _ = CMBlockBufferCopyDataBytes(d, atOffset: 0, dataLength: n, destination: p.baseAddress!) }
            out += x
        }
        if r.status == .failed { throw r.error ?? AppError(tr("Ovozni o‘qib bo‘lmadi", "Не удалось прочитать звук")) }
        return out
    }

    // MARK: Ovoz effektlari
    /// Effekt qo‘yilgan nusxa bir marta tayyorlanadi va keshda turadi; asl fayl o‘zgarmaydi.
    static func processed(_ u: URL, fx: String, denoise: Bool, gain: Double) async throws -> URL {
        if fx == "none" && !denoise && gain <= 1 { return u }
        let dir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("ovoz")
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let out = dir.appendingPathComponent("\(u.deletingPathExtension().lastPathComponent)_\(fx)_\(denoise ? 1 : 0)_\(Int(gain * 100)).caf")
        if FileManager.default.fileExists(atPath: out.path) { return out }
        let tmp = Media.temp("caf")
        try await Task.detached(priority: .userInitiated) { try await render(u, fx: fx, denoise: denoise, gain: gain, to: tmp) }.value
        try? FileManager.default.removeItem(at: out)
        try FileManager.default.moveItem(at: tmp, to: out)
        return out
    }

    private static func render(_ u: URL, fx: String, denoise: Bool, gain: Double, to out: URL) async throws {
        // Videodagi ovozni ham qabul qilish uchun avval PCM nusxa olinadi
        let src = Media.temp("caf")
        defer { try? FileManager.default.removeItem(at: src) }
        try await plain(u, to: src)
        let file = try AVAudioFile(forReading: src), fmt = file.processingFormat
        let engine = AVAudioEngine(), node = AVAudioPlayerNode()
        engine.attach(node)
        var last: AVAudioNode = node
        func chain(_ n: AVAudioNode) { engine.attach(n); engine.connect(last, to: n, format: fmt); last = n }
        func eq(_ bands: [(AVAudioUnitEQFilterType, Float)]) {
            let e = AVAudioUnitEQ(numberOfBands: bands.count)
            for (i, b) in bands.enumerated() { e.bands[i].filterType = b.0; e.bands[i].frequency = b.1; e.bands[i].bypass = false }
            chain(e)
        }
        func pitch(_ semitones: Float) { let p = AVAudioUnitTimePitch(); p.pitch = semitones * 100; chain(p) }
        func delay(_ t: TimeInterval, _ feedback: Float, _ mix: Float) { let d = AVAudioUnitDelay(); d.delayTime = t; d.feedback = feedback; d.wetDryMix = mix; chain(d) }
        func distort(_ p: AVAudioUnitDistortionPreset, _ mix: Float) { let d = AVAudioUnitDistortion(); d.loadFactoryPreset(p); d.wetDryMix = mix; chain(d) }

        if denoise {
            eq([(.highPass, 80)])
            // Jim joylardagi shovqinni pasaytiruvchi ekspander
            let dyn = AVAudioUnitEffect(audioComponentDescription: AudioComponentDescription(componentType: kAudioUnitType_Effect, componentSubType: kAudioUnitSubType_DynamicsProcessor, componentManufacturer: kAudioUnitManufacturer_Apple, componentFlags: 0, componentFlagsMask: 0))
            chain(dyn)
            AudioUnitSetParameter(dyn.audioUnit, kDynamicsProcessorParam_Threshold, kAudioUnitScope_Global, 0, -12, 0)
            AudioUnitSetParameter(dyn.audioUnit, kDynamicsProcessorParam_ExpansionRatio, kAudioUnitScope_Global, 0, 6, 0)
            AudioUnitSetParameter(dyn.audioUnit, kDynamicsProcessorParam_ExpansionThreshold, kAudioUnitScope_Global, 0, -42, 0)
        }
        switch fx {
        case "robot": distort(.speechRadioTower, 35); delay(0.012, 60, 55)
        case "chipmunk": pitch(7)
        case "deep": pitch(-5)
        case "monster": pitch(-9); delay(0.04, 20, 25)
        case "echo": delay(0.28, 38, 40)
        case "hall": let r = AVAudioUnitReverb(); r.loadFactoryPreset(.largeHall2); r.wetDryMix = 42; chain(r)
        case "phone": eq([(.highPass, 400), (.lowPass, 3200)])
        case "radio": eq([(.highPass, 250), (.lowPass, 5000)]); distort(.speechRadioTower, 12)
        case "megaphone": eq([(.highPass, 700), (.lowPass, 3000)]); distort(.speechGoldenPi, 22)
        case "underwater": eq([(.lowPass, 450)])
        default: break
        }
        engine.connect(last, to: engine.mainMixerNode, format: fmt)
        engine.mainMixerNode.outputVolume = Float(min(3, max(1, gain)))
        try engine.enableManualRenderingMode(.offline, format: fmt, maximumFrameCount: 4096)
        try engine.start()
        node.scheduleFile(file, at: nil, completionHandler: nil)
        node.play()
        let o = try AVAudioFile(forWriting: out, settings: fmt.settings)
        let buf = AVAudioPCMBuffer(pcmFormat: engine.manualRenderingFormat, frameCapacity: engine.manualRenderingMaximumFrameCount)!
        while engine.manualRenderingSampleTime < file.length {
            try Task.checkCancellation()
            let left = AVAudioFrameCount(min(Int64(buf.frameCapacity), file.length - engine.manualRenderingSampleTime))
            switch try engine.renderOffline(left, to: buf) {
            case .success: try o.write(from: buf)
            case .error: throw AppError(tr("Ovoz effektini qo‘llab bo‘lmadi", "Не удалось применить эффект"))
            default: break
            }
        }
        node.stop()
        engine.stop()
    }

    private static func plain(_ u: URL, to out: URL) async throws {
        let a = AVURLAsset(url: u, options: [AVURLAssetPreferPreciseDurationAndTimingKey: true])
        guard let t = try await a.loadTracks(withMediaType: .audio).first else { throw AppError(tr("Bu faylda ovoz yo‘q", "В файле нет звука")) }
        let r = try AVAssetReader(asset: a)
        let s: [String: Any] = [AVFormatIDKey: kAudioFormatLinearPCM, AVSampleRateKey: 44100, AVNumberOfChannelsKey: 2, AVLinearPCMBitDepthKey: 32, AVLinearPCMIsFloatKey: true, AVLinearPCMIsBigEndianKey: false, AVLinearPCMIsNonInterleaved: false]
        let o = AVAssetReaderTrackOutput(track: t, outputSettings: s)
        r.add(o)
        r.startReading()
        let fmt = AVAudioFormat(standardFormatWithSampleRate: 44100, channels: 2)!
        let f = try AVAudioFile(forWriting: out, settings: fmt.settings)
        while let b = o.copyNextSampleBuffer() {
            let n = CMSampleBufferGetNumSamples(b)
            guard n > 0, let d = CMSampleBufferGetDataBuffer(b), let p = AVAudioPCMBuffer(pcmFormat: fmt, frameCapacity: AVAudioFrameCount(n)) else { continue }
            var x = [Float](repeating: 0, count: n * 2)
            x.withUnsafeMutableBytes { q in _ = CMBlockBufferCopyDataBytes(d, atOffset: 0, dataLength: n * 8, destination: q.baseAddress!) }
            p.frameLength = AVAudioFrameCount(n)
            for i in 0..<n { p.floatChannelData![0][i] = x[i * 2]; p.floatChannelData![1][i] = x[i * 2 + 1] }
            try f.write(from: p)
        }
        if r.status == .failed { throw r.error ?? AppError("PCM") }
    }
}
