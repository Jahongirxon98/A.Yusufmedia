import AVKit
import AYCore
import SwiftUI

struct ExportScreen: View {
    @State private var p: Project
    let back: [Clip]?
    @EnvironmentObject private var nav: Nav
    @ObservedObject private var job = ExportJob.shared
    @State private var why: String?
    @State private var cover: UIImage?
    @State private var play: URL?
    @State private var saveAs: URL?
    init(_ p: Project, back: [Clip]?) { _p = State(initialValue: p); self.back = back }

    var body: some View {
        VStack(spacing: 0) {
            if job.running { HStack { T(tr("Eksport", "Экспорт"), 17, bold: true); Spacer() }.frame(height: 52).padding(.leading, 18) } else { TopBar(title: tr("Eksport", "Экспорт")) { leave() } }
            switch job.state {
            case .idle: options
            case .run(let v, let left): run(v, left)
            case .done(let u, let saved, let b, let s): done(u, saved, b, s)
            case .unsaved(let u, let m): problem(tr("Video tayyor, lekin Foto’ga yozilmadi", "Видео готово, но не записалось в Фото"), m) { Primary(tr("Boshqa joyga saqlash", "Сохранить в другое место"), icon: "folder") { saveAs = u }; ShareLink(item: u) { shareLabel } }
            case .fail(let m): problem(tr("Eksport tugamadi", "Экспорт не завершён"), m) { Primary(tr("Qayta urinish", "Повторить")) { go() }; Ghost(tr("Sozlamaga qaytish", "К настройкам"), wide: true) { job.reset() } }
            }
        }
        .background(C.bg.ignoresSafeArea())
        .task { await Media.writeCover(p); cover = UIImage(contentsOfFile: Media.coverURL(p.id).path); why = Exporter.problem(p, p.export) }
        .fullScreenCover(isPresented: Binding(get: { play != nil }, set: { if !$0 { play = nil } })) { if let u = play { Watch(u: u) } }
        .sheet(isPresented: Binding(get: { saveAs != nil }, set: { if !$0 { saveAs = nil } })) { if let u = saveAs { SaveFile(u: u) } }
    }
    private func leave() { job.reset(); try? Media.save(p); if let back { nav.go(.auto(p.id, back)) } else { nav.go(.editor(p)) } }
    private func set(_ f: (inout ExportOpts) -> Void) { f(&p.export); why = Exporter.problem(p, p.export) }
    private func go() { why = Exporter.problem(p, p.export); if why == nil { try? Media.save(p); job.start(p, p.export) } }
    private func pic(_ w: CGFloat, _ h: CGFloat) -> some View { ZStack { C.card2; if let cover { Image(uiImage: cover).resizable().scaledToFill() } }.frame(width: w, height: h).clipShape(RoundedRectangle(cornerRadius: 14)) }

    private var options: some View {
        let o = p.export, z = p.size(o.format == "gif" ? min(480, o.short) : o.short)
        return VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 16) { pic(78, 104); VStack(alignment: .leading, spacing: 3) { T(p.name, 16, bold: true, lines: 2); T(fmtTime(p.totalUs, tenths: true) + (o.format == "m4a" ? "" : " · \(z.w) × \(z.h)"), 13, C.dim); T("≈ \(max(1, Exporter.estimate(p, o) / 1_048_576)) MB", 13, C.dim) } }.padding(.horizontal, 18)
                    Label2(tr("Format", "Формат"))
                    Chips(items: [("mp4", tr("Video (MP4)", "Видео (MP4)")), ("gif", "GIF"), ("m4a", tr("Faqat ovoz (M4A)", "Только звук (M4A)"))], sel: o.format) { v in set { $0.format = v } }
                    if o.format == "mp4" {
                        Label2(tr("O‘lcham", "Размер"))
                        Chips(items: [(480, "480p"), (720, "720p"), (1080, "1080p"), (1440, "2K"), (2160, "4K (2160p)")], sel: o.short) { v in set { $0.short = v } }
                        Label2(tr("Kadr/soniya", "Кадров в секунду"))
                        Chips(items: [24, 25, 30, 60].map { ($0, "\($0)") }, sel: o.fps) { v in set { $0.fps = v } }
                        Label2(tr("Sifat", "Качество"))
                        Chips(items: [(0, tr("Yengil fayl", "Лёгкий файл")), (1, tr("Yaxshi", "Хорошее")), (2, tr("Eng yuqori", "Максимум"))], sel: o.quality) { v in set { $0.quality = v } }
                        Label2(tr("Reels, TikTok va Shorts uchun 1080p, 30 kadr/s mos. Video toza chiqadi: suv belgisi va reklama yo‘q.", "Для Reels, TikTok и Shorts подходит 1080p, 30 к/с. Без водяных знаков и рекламы."))
                    }
                    if let why { HStack(spacing: 10) { Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(C.bad); T(why, 14, C.bad); Spacer(minLength: 0) }.padding(14).background(C.badBg, in: RoundedRectangle(cornerRadius: 14)).padding(.horizontal, 16) }
                }
                .padding(.vertical, 6)
            }
            Primary(tr("Saqlash", "Сохранить"), icon: "square.and.arrow.down", enabled: why == nil) { go() }.padding(.horizontal, 16).padding(.bottom, 10)
        }
    }
    private func run(_ v: Double, _ left: Int) -> some View {
        VStack(spacing: 14) {
            Spacer()
            ProgressRing(p: v, size: 170)
            if left >= 0 { T(tr("≈ \(fmtTime(Us(left) * second)) qoldi", "осталось ≈ \(fmtTime(Us(left) * second))"), 13, C.dim).monospacedDigit() }
            T(tr("Video tayyorlanmoqda", "Видео готовится"), 18, bold: true)
            T(tr("Ilovani ochiq qoldiring. Boshqa ilovaga o‘tsangiz, qaytganda qaytadan boshlanadi.", "Не сворачивайте приложение. Если переключиться, экспорт начнётся заново после возврата."), 13, C.dim).multilineTextAlignment(.center)
            Ghost(tr("Bekor qilish", "Отменить")) { job.cancel() }.padding(.top, 10)
            Spacer()
        }
        .padding(28)
    }
    private var shareLabel: some View { HStack(spacing: 8) { Image(systemName: "square.and.arrow.up"); Text(tr("Ulashish", "Поделиться")).font(.system(size: 16, weight: .bold)) }.foregroundStyle(.black).frame(maxWidth: .infinity, minHeight: 52).background(.white, in: RoundedRectangle(cornerRadius: 16)) }
    private func done(_ u: URL, _ saved: Bool, _ b: Int64, _ s: Int) -> some View {
        VStack(spacing: 8) {
            Spacer()
            pic(150, 200).overlay(Image(systemName: "checkmark").font(.system(size: 28, weight: .bold)).foregroundStyle(.black).frame(width: 58, height: 58).background(.white, in: Circle()))
            T(tr("Tayyor!", "Готово!"), 24, bold: true).padding(.top, 10)
            T(saved ? tr("Foto ilovasiga saqlandi", "Сохранено в приложении «Фото»") : tr("Fayl tayyor. «Fayllar»ga saqlang yoki ulashing.", "Файл готов. Сохраните в «Файлы» или отправьте."), 14, C.dim).multilineTextAlignment(.center)
            T(String(format: "%.1f MB", Double(b) / 1_048_576) + tr(" · \(s) soniyada", " · за \(s) с"), 12, C.off)
            Spacer()
            HStack(spacing: 8) { Ghost(tr("Ochish", "Открыть"), icon: "play.rectangle", wide: true) { play = u }; ShareLink(item: u) { shareLabel } }
            Ghost(tr("Fayllarga saqlash", "Сохранить в «Файлы»"), icon: "folder", wide: true) { saveAs = u }
            HStack(spacing: 8) { Ghost(tr("Tahrirga qaytish", "К монтажу"), wide: true) { leave() }; Ghost(tr("Bosh sahifa", "Главная"), wide: true) { job.reset(); nav.go(.home) } }
        }
        .padding(16)
    }
    private func problem<V: View>(_ t: String, _ m: String, @ViewBuilder _ b: () -> V) -> some View {
        VStack(spacing: 10) {
            Spacer()
            Image(systemName: "exclamationmark.triangle.fill").font(.system(size: 40)).foregroundStyle(C.bad)
            T(t, 19, bold: true).multilineTextAlignment(.center)
            T(m, 13, C.dim).multilineTextAlignment(.center)
            T(tr("Loyihangiz saqlangan.", "Проект сохранён."), 13, C.dim)
            Spacer()
            b()
        }
        .padding(18)
    }
}

struct Watch: View {
    let u: URL
    @Environment(\.dismiss) private var dismiss
    @State private var pl: AVPlayer?
    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.ignoresSafeArea()
            if ["gif", "png", "jpg"].contains(u.pathExtension) { GifView(u: u) } else { VideoPlayer(player: pl) }
            IconBtn("xmark", tr("Yopish", "Закрыть")) { dismiss() }.background(.black.opacity(0.5), in: Circle()).padding(10)
        }
        .onAppear { let x = AVPlayer(url: u); pl = x; x.play() }.onDisappear { pl?.pause() }
    }
}
struct GifView: UIViewRepresentable {
    let u: URL
    func makeUIView(context: Context) -> UIImageView {
        let v = UIImageView()
        v.contentMode = .scaleAspectFit
        v.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        v.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        if let s = CGImageSourceCreateWithURL(u as CFURL, nil) {
            let n = CGImageSourceGetCount(s)
            v.animationImages = (0..<n).compactMap { CGImageSourceCreateImageAtIndex(s, $0, nil).map { UIImage(cgImage: $0) } }
            v.animationDuration = Double(n) / 12
            v.startAnimating()
        }
        return v
    }
    func updateUIView(_ v: UIImageView, context: Context) {}
}
struct SaveFile: UIViewControllerRepresentable {
    let u: URL
    func makeUIViewController(context: Context) -> UIDocumentPickerViewController { UIDocumentPickerViewController(forExporting: [u], asCopy: true) }
    func updateUIViewController(_ v: UIDocumentPickerViewController, context: Context) {}
}
