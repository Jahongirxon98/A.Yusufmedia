import AYCore
import SwiftUI

struct MusicSheet: View {
    var start = 0
    let phone: () -> Void
    var sfx: ((Sfx) -> Void)?
    let track: (Track) -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var ls = Listen.shared
    @State private var tab = 0
    @State private var mood = ""
    init(start: Int = 0, phone: @escaping () -> Void, sfx: ((Sfx) -> Void)? = nil, track: @escaping (Track) -> Void) { self.start = start; self.phone = phone; self.sfx = sfx; self.track = track; _tab = State(initialValue: start) }

    var body: some View {
        VStack(spacing: 8) {
            HStack { T(tr("Musiqa va tovush", "Музыка и звуки"), 18, bold: true); Spacer(); IconBtn("xmark", tr("Yopish", "Закрыть")) { dismiss() } }.padding(.leading, 18).padding(.trailing, 6).padding(.top, 10)
            Chips(items: [(0, tr("Tayyor musiqa", "Готовая музыка"))] + (sfx == nil ? [] : [(3, tr("Tovushlar", "Звуки"))]) + [(1, tr("Trendlar", "Тренды")), (2, tr("Telefonimdan", "С телефона"))], sel: tab) { ls.stop(); if $0 == 2 { phone() } else { tab = $0 } }
            switch tab {
            case 1: Trends()
            case 3: ScrollView { LazyVStack(spacing: 8) { ForEach(Library.shared.sfx) { s in row("s" + s.id, s.title.s, fmtTime(s.durUs, tenths: true), s.file) { sfx?(s) } } }.padding(16) }
            default:
                Chips(items: [("", tr("Hammasi", "Все"))] + Library.moods.map { ($0.id, $0.title.s) }, sel: mood) { mood = $0 }
                ScrollView {
                    LazyVStack(spacing: 8) {
                        ForEach(Library.shared.tracks.filter { mood.isEmpty || $0.mood == mood }) { t in
                            row(t.id, t.title.s, "\(fmtTime(t.durUs)) · \(Int(t.bpm)) BPM · \(Library.moods.first { $0.id == t.mood }?.title.s ?? "")", t.file) { track(t) }
                        }
                        T(tr("Bu treklar aynan shu ilova uchun yozilgan original kompozitsiyalar. Rolikda, reklamada va ijtimoiy tarmoqda bepul ishlating, muallifni ko‘rsatish shart emas.", "Эти треки — оригинальные композиции, написанные для этого приложения. Используйте бесплатно в роликах, рекламе и соцсетях, указывать автора не нужно."), 12, C.off).padding(.vertical, 8)
                    }
                    .padding(16)
                }
            }
        }
        .background(C.panel.ignoresSafeArea()).onDisappear { ls.stop() }
    }
    private func row(_ id: String, _ name: String, _ sub: String, _ file: String, _ add: @escaping () -> Void) -> some View {
        HStack(spacing: 12) {
            Button { ls.toggle(id, Library.url(file)) } label: { Image(systemName: ls.now == id ? "pause.fill" : "play.fill").foregroundStyle(ls.now == id ? Color.black : C.text).frame(width: 46, height: 46).background(ls.now == id ? Color.white : C.card2, in: Circle()) }.accessibilityLabel(tr("Tinglash", "Слушать"))
            VStack(alignment: .leading, spacing: 2) { T(name, 15, bold: true, lines: 1); T(sub, 12, C.dim, lines: 1) }
            Spacer(minLength: 0)
            Chip(tr("Qo‘shish", "Добавить"), false) { ls.stop(); add() }
        }
        .padding(8).background(C.card, in: RoundedRectangle(cornerRadius: 14))
    }
}

/// Trendlar: faqat ro‘yxat va manbaga havola; qo‘shiq yuklab olinmaydi.
struct Trends: View {
    @Environment(\.openURL) private var open
    @State private var reg = "uz"
    @State private var n = 0
    @State private var load = true
    @State private var ch: Chart?
    private struct K: Hashable { let r: String, n: Int }
    var body: some View {
        VStack(spacing: 6) {
            Chips(items: [("uz", tr("O‘zbekiston", "Узбекистан")), ("us", tr("Dunyo (AQSh)", "Мир (США)"))], sel: reg) { reg = $0 }
            if load { Spacer(); ProgressView().controlSize(.large); Spacer() }
            else if let ch, !ch.hits.isEmpty {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 8) {
                        T((ch.stale ? tr("Internet yo‘q. Oxirgi saqlangan ro‘yxat: ", "Нет сети. Последний сохранённый список: ") : tr("Manba: Apple Music · yangilangan: ", "Источник: Apple Music · обновлено: ")) + dateText(ch.loaded), 12, C.dim)
                        T(tr("Bu qo‘shiqlar mualliflik huquqi bilan himoyalangan: faqat manbada tinglanadi, rolikka qo‘shilmaydi.", "Эти песни защищены авторским правом: их можно слушать в источнике, но нельзя добавить в ролик."), 12, C.off)
                        ForEach(Array(ch.hits.enumerated()), id: \.element.id) { i, h in
                            HStack(spacing: 8) { T("\(i + 1)", 14, C.off, bold: true).frame(width: 26, alignment: .leading); VStack(alignment: .leading, spacing: 2) { T(h.name, 15, bold: true, lines: 1); T(h.artist, 12, C.dim, lines: 1) }; Spacer(minLength: 0); Chip(tr("Manbada ochish", "Открыть"), false) { open(h.url) } }.padding(10).background(C.card, in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                    .padding(16)
                }
            } else {
                Spacer()
                Image(systemName: "wifi.exclamationmark").font(.system(size: 32)).foregroundStyle(C.dim)
                T(tr("Ro‘yxat ochilmadi", "Список не открылся"), 16, bold: true)
                T(tr("Internetni tekshiring. Tayyor musiqa va telefoningizdagi audio internetsiz ham ishlaydi.", "Проверьте интернет. Готовая музыка и аудио с телефона работают и без сети."), 13, C.dim).multilineTextAlignment(.center).padding(.horizontal, 30)
                Ghost(tr("Qayta urinish", "Повторить")) { n += 1 }
                Spacer()
            }
        }
        .task(id: K(r: reg, n: n)) { load = true; ch = await Library.shared.chart(reg); load = false }
    }
}
