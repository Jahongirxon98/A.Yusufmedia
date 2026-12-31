import AVFoundation
import AYCore
import Combine
import SwiftUI

/// Ko‘rish oynasi: eksport bilan bir xil kompozitor, 720p o‘lchamda.
@MainActor
final class Player: ObservableObject {
    let av = AVPlayer()
    @Published private(set) var t: Us = 0
    @Published private(set) var playing = false
    @Published private(set) var project = Project(name: "")
    @Published private(set) var missing: [String] = []
    @Published private(set) var error: String?
    private var key = "", box: LiveBox?, build: Task<Void, Never>?, obs: Any?, end: AnyCancellable?, dirty = false, wantPlay = false
    private var target: Us?, seeking = false, fresh = false
    var loops = false

    init() {
        av.actionAtItemEnd = .pause
        av.automaticallyWaitsToMinimizeStalling = false
        obs = av.addPeriodicTimeObserver(forInterval: CMTime(value: 1, timescale: 30), queue: .main) { [weak self] x in
            MainActor.assumeIsolated { self?.tick(x.us) }
        }
        end = NotificationCenter.default.publisher(for: AVPlayerItem.didPlayToEndTimeNotification).receive(on: DispatchQueue.main).sink { [weak self] n in
            MainActor.assumeIsolated {
                guard let self, (n.object as? AVPlayerItem) === self.av.currentItem else { return }
                if self.loops { self.seek(0); self.play() } else { self.playing = false; self.t = self.project.totalUs }
            }
        }
    }
    func close() {
        build?.cancel()
        if let obs { av.removeTimeObserver(obs) }
        obs = nil
        end = nil
        av.pause()
        av.replaceCurrentItem(with: nil)
        playing = false
    }

    private func tick(_ x: Us) {
        guard playing, target == nil, !seeking else { return }
        t = min(project.totalUs, max(0, x))
    }

    func set(_ p: Project) {
        project = p
        if t > p.totalUs { t = p.totalUs }
        let k = Composer.key(p)
        if k == key {
            box?.value = Painter(p)
            if !playing { refresh() }
            return
        }
        let first = key.isEmpty
        key = k
        build?.cancel()
        build = Task { [weak self] in
            // Surish paytida har millimetrda qayta qurilmasin
            if !first { try? await Task.sleep(nanoseconds: 120_000_000) }
            if Task.isCancelled { return }
            await self?.rebuild(p, k)
        }
    }

    private func rebuild(_ p: Project, _ k: String) async {
        do {
            if p.totalUs <= 0 { av.replaceCurrentItem(with: nil); box = nil; missing = []; return }
            let b = try await Composer.build(p, short: 720, fps: 30)
            guard !Task.isCancelled, k == key else { return }
            b.box.value = Painter(project)
            box = b.box
            missing = b.missing
            error = nil
            let i = AVPlayerItem(asset: b.asset)
            i.videoComposition = b.video
            i.audioMix = b.mix
            i.audioTimePitchAlgorithm = .spectral
            i.seekingWaitsForVideoCompositionRendering = true
            let go = playing || wantPlay
            av.replaceCurrentItem(with: i)
            fresh = true
            _ = await av.seek(to: CMTime(us: at(t)), toleranceBefore: .zero, toleranceAfter: .zero)
            if go { wantPlay = false; play() }
        } catch is CancellationError {} catch { self.error = error.localizedDescription }
    }
    /// Oxirgi kadr ko‘rinib turishi uchun aynan tugash nuqtasiga borilmaydi.
    private func at(_ x: Us) -> Us { min(max(0, x), max(0, project.totalUs - 34_000)) }

    /// To‘xtab turganda kadrni qayta chizadi; tez-tez chaqirilsa birlashtiriladi.
    private func refresh() {
        if dirty { return }
        dirty = true
        Task {
            try? await Task.sleep(nanoseconds: 25_000_000)
            dirty = false
            guard let i = av.currentItem, let v = i.videoComposition?.mutableCopy() as? AVMutableVideoComposition else { return }
            i.videoComposition = v
        }
    }

    func play() {
        guard project.totalUs > 0 else { return }
        if av.currentItem == nil { wantPlay = true; return }
        if t >= project.totalUs - 50_000 { seek(0) }
        playing = true
        av.play()
    }
    func pause() { wantPlay = false; playing = false; av.pause() }
    func toggle() { playing ? pause() : play() }

    /// Tez surishda faqat oxirgi so‘ralgan joyga boriladi.
    func seek(_ x: Us) {
        t = min(max(0, x), project.totalUs)
        target = at(t)
        if seeking { return }
        next()
    }
    private func next() {
        guard let g = target, av.currentItem != nil else { target = nil; return }
        target = nil
        seeking = true
        av.seek(to: CMTime(us: g), toleranceBefore: .zero, toleranceAfter: .zero) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                self.seeking = false
                if self.target != nil { self.next() }
            }
        }
    }
}

struct PlayerView: UIViewRepresentable {
    let player: AVPlayer
    final class V: UIView {
        override class var layerClass: AnyClass { AVPlayerLayer.self }
        var pl: AVPlayerLayer { layer as! AVPlayerLayer }
    }
    func makeUIView(context: Context) -> V {
        let v = V()
        v.pl.player = player
        v.pl.videoGravity = .resizeAspect
        v.isUserInteractionEnabled = false
        return v
    }
    func updateUIView(_ v: V, context: Context) { if v.pl.player !== player { v.pl.player = player } }
}

/// Bitta tinglash pleyeri: yangi tovush eskisini to‘xtatadi.
@MainActor
final class Listen: NSObject, ObservableObject, AVAudioPlayerDelegate {
    static let shared = Listen()
    @Published private(set) var now = ""
    private var p: AVAudioPlayer?
    func toggle(_ id: String, _ u: URL) {
        if now == id { stop(); return }
        stop()
        guard let a = try? AVAudioPlayer(contentsOf: u) else { return }
        a.delegate = self
        a.play()
        p = a
        now = id
    }
    func stop() { p?.stop(); p = nil; now = "" }
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) { Task { @MainActor in Listen.shared.stop() } }
}

enum Session {
    static func playback() {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
        try? AVAudioSession.sharedInstance().setActive(true)
    }
    static func record() throws {
        let s = AVAudioSession.sharedInstance()
        try s.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetoothA2DP])
        try s.setActive(true)
    }
}

@MainActor
final class Recorder: ObservableObject {
    @Published private(set) var on = false
    @Published private(set) var elapsed: Us = 0
    private var r: AVAudioRecorder?, at: Us = 0, timer: Timer?

    static func allowed() async -> Bool { await AVAudioApplication.requestRecordPermission() }

    func start(_ dir: String, at t: Us) throws {
        do {
            try Session.record()
            let u = Media.newFile(dir, "ovoz", "m4a")
            let a = try AVAudioRecorder(url: u, settings: [AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: 44100, AVNumberOfChannelsKey: 1, AVEncoderBitRateKey: 128_000])
            guard a.record() else { throw AppError("") }
            r = a
        } catch {
            Session.playback()
            throw AppError(tr("Mikrofon band yoki ochilmadi. Boshqa ilovani yopib, qayta urining.", "Микрофон занят или не открылся. Закройте другое приложение и повторите."))
        }
        at = t
        on = true
        elapsed = 0
        timer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { if let self, let r = self.r { self.elapsed = Us(r.currentTime * 1e6) } }
        }
    }
    /// Yozuv vaqt belgisi turgan joyga qo‘yiladi.
    func stop() async -> AudioTrack? {
        guard let a = r else { return nil }
        let u = a.url
        a.stop()
        r = nil
        on = false
        timer?.invalidate()
        Session.playback()
        guard let i = await Media.probe(u), i.audio, i.durUs > 300_000 else { try? FileManager.default.removeItem(at: u); return nil }
        var t = AudioTrack(path: u.lastPathComponent, name: tr("Ovoz yozuvi", "Запись голоса"), srcDurUs: i.durUs)
        t.startUs = at
        t.voice = true
        return t
    }
}
