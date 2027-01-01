import AVFoundation
import AYCore
import SwiftUI

@main
struct RamzFilmMediaApp: App {
    init() {
        Session.playback()
        Media.cleanTemp()
        #if DEBUG
        // Ekran sinovlari bo‘sh ilovadan boshlanadi
        if ProcessInfo.processInfo.arguments.contains("-toza") { try? FileManager.default.removeItem(at: Media.root) }
        #endif
        _ = Library.shared
    }
    var body: some Scene { WindowGroup { Root().preferredColorScheme(.dark).tint(Color(argb: 0xFF7C808A)) } }
}

enum Mode { case auto, manual, template([Recipe])
    var recipes: [Recipe] { if case .template(let r) = self { return r }; return [] }
    var recipe: Recipe? { recipes.first }
    /// Yangi uslubdagi yoki bir nechta shablon birga
    var kesma: Bool { recipes.count > 1 || recipe?.kesma == true }
    var isAuto: Bool { if case .auto = self { return true }; return false } }

enum Screen { case home, tray(Mode, String, [Clip]), auto(String, [Clip]), editor(Project), export(Project, fromAuto: [Clip]?) }

/// Ekranlar orasidagi yo‘l. Tugallanmagan montaj qayta ochilganda taklif qilinadi.
@MainActor
final class Nav: ObservableObject {
    @Published var at = Screen.home
    @Published var tab = 0
    func go(_ s: Screen) { withAnimation(.easeOut(duration: 0.18)) { at = s } }
}

struct Root: View {
    @StateObject private var nav = Nav()
    @ObservedObject private var lang = Lang.shared
    var body: some View {
        ZStack {
            C.bg.ignoresSafeArea()
            switch nav.at {
            case .home: Home().id(lang.ru)
            case .tray(let m, let id, let c): Tray(mode: m, pid: id, start: c).id(id)
            case .auto(let id, let c): AutoScreen(pid: id, clips: c).id(id)
            case .editor(let p): EditorScreen(p).id(p.id)
            case .export(let p, let back): ExportScreen(p, back: back).id(p.id)
            }
        }
        .environmentObject(nav)
        .foregroundStyle(C.text)
    }
}
