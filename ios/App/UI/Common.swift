import AYCore
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

extension Color {
    init(argb v: UInt32) { self.init(.sRGB, red: Double(v >> 16 & 255) / 255, green: Double(v >> 8 & 255) / 255, blue: Double(v & 255) / 255, opacity: Double(v >> 24 & 255) / 255) }
    init(_ v: Int32) { self.init(argb: UInt32(bitPattern: v)) }
}

/// Qora, grafit va oq; kumush urg‘u.
enum C {
    static let bg = Color.black, panel = Color(argb: 0xFF121315), card = Color(argb: 0xFF1C1D20), card2 = Color(argb: 0xFF2A2C30), line = Color(argb: 0xFF35373C)
    static let text = Color(argb: 0xFFF7F7F8), dim = Color(argb: 0xFFA3A6AD), off = Color(argb: 0xFF72767E), silver = Color(argb: 0xFFD5D7DB), bad = Color(argb: 0xFFFF6B60), badBg = Color(argb: 0xFF331A18)
    static let laneText = Color(argb: 0xFF6E6A9C), laneMedia = Color(argb: 0xFF3F7C86), laneMusic = Color(argb: 0xFF3E7A5C), laneVoice = Color(argb: 0xFF9A6B45), laneMeme = Color(argb: 0xFF96566B)
    static let metal = LinearGradient(colors: [.white, Color(argb: 0xFFB9BCC2), Color(argb: 0xFFF2F3F5), Color(argb: 0xFFA7AAB1)], startPoint: .topLeading, endPoint: .bottomTrailing)
}

struct T: View {
    let s: String
    var size: CGFloat = 15, color = C.text, bold = false, lines: Int?
    init(_ s: String, _ size: CGFloat = 15, _ color: Color = C.text, bold: Bool = false, lines: Int? = nil) { self.s = s; self.size = size; self.color = color; self.bold = bold; self.lines = lines }
    var body: some View { Text(s).font(.system(size: size, weight: bold ? .bold : .regular)).foregroundStyle(color).lineLimit(lines) }
}

struct Press: ButtonStyle {
    func makeBody(configuration c: Configuration) -> some View { c.label.opacity(c.isPressed ? 0.65 : 1).scaleEffect(c.isPressed ? 0.98 : 1).animation(.easeOut(duration: 0.12), value: c.isPressed) }
}

struct Primary: View {
    let title: String
    var icon: String?, enabled = true
    let go: () -> Void
    init(_ t: String, icon: String? = nil, enabled: Bool = true, go: @escaping () -> Void) { title = t; self.icon = icon; self.enabled = enabled; self.go = go }
    var body: some View {
        Button(action: go) {
            HStack(spacing: 8) {
                if let icon { Image(systemName: icon).font(.system(size: 17, weight: .semibold)) }
                Text(title).font(.system(size: 16, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
            }
            .foregroundStyle(enabled ? Color.black : C.off).frame(maxWidth: .infinity, minHeight: 52).padding(.horizontal, 12)
            .background(enabled ? Color.white : C.card2, in: RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(Press()).disabled(!enabled)
    }
}

struct Ghost: View {
    let title: String
    var icon: String?, color = C.text, wide = false
    let go: () -> Void
    init(_ t: String, icon: String? = nil, color: Color = C.text, wide: Bool = false, go: @escaping () -> Void) { title = t; self.icon = icon; self.color = color; self.wide = wide; self.go = go }
    var body: some View {
        Button(action: go) {
            HStack(spacing: 7) {
                if let icon { Image(systemName: icon).font(.system(size: 15, weight: .medium)) }
                Text(title).font(.system(size: 14, weight: .semibold)).lineLimit(2).minimumScaleFactor(0.8)
            }
            .foregroundStyle(color).padding(.horizontal, 14).frame(maxWidth: wide ? .infinity : nil, minHeight: 44)
            .background(C.card2, in: RoundedRectangle(cornerRadius: 13))
        }
        .buttonStyle(Press())
    }
}

struct Chip: View {
    let title: String, on: Bool
    let go: () -> Void
    init(_ t: String, _ on: Bool, go: @escaping () -> Void) { title = t; self.on = on; self.go = go }
    var body: some View {
        Button(action: go) {
            Text(title).font(.system(size: 14, weight: on ? .bold : .medium)).foregroundStyle(on ? Color.black : C.text).lineLimit(1)
                .padding(.horizontal, 14).frame(minHeight: 40).background(on ? Color.white : C.card2, in: Capsule())
        }
        .buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Gorizontal tanlov qatori.
struct Chips<V: Hashable>: View {
    let items: [(V, String)], sel: V
    let pick: (V) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) { ForEach(items, id: \.0) { i in Chip(i.1, i.0 == sel) { pick(i.0) } } }.padding(.horizontal, 16)
        }
    }
}

/// Qatorga sig‘maganlari keyingi qatorga o‘tadi.
struct Flow: Layout {
    var gap: CGFloat = 8
    private func rows(_ w: CGFloat, _ s: Subviews) -> [(CGPoint, CGSize)] {
        var x: CGFloat = 0, y: CGFloat = 0, h: CGFloat = 0, r: [(CGPoint, CGSize)] = []
        for v in s {
            let z = v.sizeThatFits(ProposedViewSize(width: w, height: nil)), zw = min(z.width, w)
            if x > 0, x + zw > w { x = 0; y += h + gap; h = 0 }
            r.append((CGPoint(x: x, y: y), CGSize(width: zw, height: z.height)))
            x += zw + gap
            h = max(h, z.height)
        }
        return r
    }
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let w = proposal.width ?? 320
        return CGSize(width: w, height: rows(w, subviews).map { $0.0.y + $0.1.height }.max() ?? 0)
    }
    func placeSubviews(in b: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        for (v, r) in zip(subviews, rows(b.width, subviews)) { v.place(at: CGPoint(x: b.minX + r.0.x, y: b.minY + r.0.y), proposal: ProposedViewSize(r.1)) }
    }
}

struct Label2: View {
    let s: String
    init(_ s: String) { self.s = s }
    var body: some View { T(s, 13, C.dim).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 18).padding(.vertical, 4) }
}

struct Slide: View {
    let title: String, value: Double, range: ClosedRange<Double>
    var show: (Double) -> String = Slide.pc
    let set: (Double) -> Void
    init(_ t: String, _ v: Double, _ r: ClosedRange<Double>, _ show: @escaping (Double) -> String = Slide.pc, set: @escaping (Double) -> Void) { title = t; value = v; range = r; self.show = show; self.set = set }
    static func pc(_ v: Double) -> String { "\(Int((v * 100).rounded()))%" }
    static func x(_ v: Double) -> String { String(format: "%.2f×", v) }
    static func s(_ v: Double) -> String { String(format: "%.1f s", v) }
    var body: some View {
        VStack(spacing: 2) {
            HStack { T(title, 14); Spacer(); T(show(value), 14, C.dim, bold: true).monospacedDigit() }
            Slider(value: Binding(get: { min(range.upperBound, max(range.lowerBound, value)) }, set: set), in: range).tint(.white).accessibilityLabel(title)
        }
        .padding(.horizontal, 18).padding(.vertical, 3)
    }
}

struct Switch: View {
    let title: String, on: Bool
    var sub: String?
    let set: (Bool) -> Void
    init(_ t: String, _ on: Bool, _ sub: String? = nil, set: @escaping (Bool) -> Void) { title = t; self.on = on; self.sub = sub; self.set = set }
    var body: some View {
        Toggle(isOn: Binding(get: { on }, set: set)) { VStack(alignment: .leading, spacing: 1) { T(title, 15); if let sub { T(sub, 12, C.dim) } } }.tint(Color(argb: 0xFF7C808A)).padding(.horizontal, 18).padding(.vertical, 5)
    }
}

struct Swatches: View {
    let sel: Int32
    let pick: (Int32) -> Void
    init(_ s: Int32, pick: @escaping (Int32) -> Void) { sel = s; self.pick = pick }
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ColorPicker("", selection: Binding(get: { Color(sel) }, set: { pick(Swatches.argb($0)) }), supportsOpacity: false).labelsHidden().frame(width: 40, height: 44)
                ForEach(Art.colors, id: \.self) { c in
                    Button { pick(c) } label: {
                        Circle().fill(Color(c)).frame(width: 34, height: 34).overlay(Circle().stroke(C.line, lineWidth: 1)).padding(4).overlay(Circle().stroke(sel == c ? Color.white : .clear, lineWidth: 2.5))
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }
    static func argb(_ c: Color) -> Int32 {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        UIColor(c).getRed(&r, green: &g, blue: &b, alpha: &a)
        func q(_ v: CGFloat) -> UInt32 { UInt32(min(255, max(0, (v * 255).rounded()))) }
        return Int32(bitPattern: 0xFF00_0000 | q(r) << 16 | q(g) << 8 | q(b))
    }
}

struct IconBtn: View {
    let icon: String, label: String
    var enabled = true, color = C.text
    let go: () -> Void
    init(_ i: String, _ l: String, enabled: Bool = true, color: Color = C.text, go: @escaping () -> Void) { icon = i; label = l; self.enabled = enabled; self.color = color; self.go = go }
    var body: some View {
        Button(action: go) { Image(systemName: icon).font(.system(size: 19, weight: .medium)).foregroundStyle(enabled ? color : C.off).frame(width: 46, height: 46).contentShape(Rectangle()) }
            .buttonStyle(Press()).disabled(!enabled).accessibilityLabel(label)
    }
}

/// Fayldan bitta kadr.
struct Thumb: View {
    let url: URL, photo: Bool, at: Us
    var side: CGFloat = 200
    @State private var img: CGImage?
    var body: some View {
        GeometryReader { g in
            ZStack {
                C.card2
                if let img { Image(decorative: img, scale: 1).resizable().scaledToFill().frame(width: g.size.width, height: g.size.height).clipped() }
            }
        }
        .task(id: "\(url.lastPathComponent)@\(photo ? 0 : at / 250_000)") { img = await Thumbs.shared.frame(url, photo: photo, at: at, side: side) }
    }
}

// MARK: Uzoq ishlar va xabarlar
@MainActor
final class Busy: ObservableObject {
    @Published private(set) var title: String?
    @Published private(set) var p = 0.0
    @Published private(set) var toast: String?
    @Published var error: String?
    private var job: Task<Void, Never>?, note: Task<Void, Never>?
    var on: Bool { title != nil }

    /// Jarayonni boshlaydi; bekor qilinsa yoki xato bo‘lsa loyiha o‘zgarmaydi.
    func run(_ t: String, _ f: @escaping (_ on: @escaping OnP) async throws -> Void) {
        job?.cancel()
        title = t
        p = 0
        job = Task { [weak self] in
            do {
                try await f { v, s in Task { @MainActor in guard let self, self.title != nil else { return }; self.p = v; if !s.isEmpty { self.title = s } } }
            } catch is CancellationError {} catch { if !Task.isCancelled { self?.error = error.localizedDescription } }
            self?.title = nil
        }
    }
    func cancel() { job?.cancel(); title = nil }
    func say(_ s: String) {
        toast = s
        note?.cancel()
        note = Task { try? await Task.sleep(nanoseconds: 3_200_000_000); if !Task.isCancelled { toast = nil } }
    }
}

struct BusyLayer: ViewModifier {
    @ObservedObject var b: Busy
    func body(content: Content) -> some View {
        content
            .overlay {
                if let t = b.title {
                    ZStack {
                        Color.black.opacity(0.72).ignoresSafeArea()
                        VStack(spacing: 16) {
                            ProgressRing(p: b.p, size: 92)
                            T(t, 16, bold: true).multilineTextAlignment(.center)
                            Ghost(tr("Bekor qilish", "Отменить")) { b.cancel() }
                        }
                        .padding(26).frame(maxWidth: 300).background(C.panel, in: RoundedRectangle(cornerRadius: 24))
                    }
                }
            }
            .overlay(alignment: .bottom) {
                if let s = b.toast { T(s, 14).multilineTextAlignment(.center).padding(.horizontal, 18).padding(.vertical, 12).background(C.card2, in: RoundedRectangle(cornerRadius: 16)).padding(.horizontal, 24).padding(.bottom, 96).transition(.opacity).allowsHitTesting(false) }
            }
            .animation(.easeOut(duration: 0.2), value: b.toast)
            .alert(tr("Bajarilmadi", "Не получилось"), isPresented: Binding(get: { b.error != nil }, set: { if !$0 { b.error = nil } })) { Button("OK", role: .cancel) {} } message: { Text(b.error ?? "") }
    }
}

struct ProgressRing: View {
    let p: Double, size: CGFloat
    var body: some View {
        ZStack {
            Circle().stroke(C.card2, lineWidth: 7)
            Circle().trim(from: 0, to: max(0.01, min(1, p))).stroke(Color.white, style: StrokeStyle(lineWidth: 7, lineCap: .round)).rotationEffect(.degrees(-90)).animation(.linear(duration: 0.2), value: p)
            T("\(Int(p * 100))%", size * 0.22, bold: true).monospacedDigit()
        }
        .frame(width: size, height: size)
    }
}

// MARK: Fayl tanlash
/// Galereya va «Fayllar» oynalari uchun bitta umumiy tanlagich.
@MainActor
final class Picker: ObservableObject {
    @Published var gallery = false
    @Published var files = false
    @Published var items: [PhotosPickerItem] = []
    private(set) var max = 1
    private(set) var types: [UTType] = [.movie, .image]
    private var got: (([Pick]) -> Void)?
    enum Pick { case item(PhotosPickerItem), file(URL)
        func url() async throws -> URL { switch self { case .item(let i): try await Media.file(from: i); case .file(let u): u } } }

    func photos(_ n: Int, _ f: @escaping ([Pick]) -> Void) { max = n; items = []; got = f; gallery = true }
    func docs(_ t: [UTType], many: Bool = false, _ f: @escaping ([Pick]) -> Void) { types = t; max = many ? 50 : 1; got = f; files = true }
    func picked() { let i = items; if i.isEmpty { return }; items = []; let f = got; got = nil; f?(i.map(Pick.item)) }
    func picked(_ u: [URL]) { let f = got; got = nil; if !u.isEmpty { f?(u.map(Pick.file)) } }
}

struct PickerLayer: ViewModifier {
    @ObservedObject var k: Picker
    func body(content: Content) -> some View {
        content
            .photosPicker(isPresented: $k.gallery, selection: $k.items, maxSelectionCount: k.max, selectionBehavior: .ordered, matching: .any(of: [.images, .videos]), preferredItemEncoding: .current)
            .onChange(of: k.items) { k.picked() }
            .fileImporter(isPresented: $k.files, allowedContentTypes: k.types, allowsMultipleSelection: k.max > 1) { r in if case .success(let u) = r { k.picked(u) } }
    }
}
extension View {
    func busy(_ b: Busy) -> some View { modifier(BusyLayer(b: b)) }
    func picker(_ k: Picker) -> some View { modifier(PickerLayer(k: k)) }
}

/// Bir fayl o‘qilmasa qolganlari qo‘shiladi, xato fayl nomi bilan qaytadi.
func importMany(_ l: [Picker.Pick], _ pid: String, _ on: @escaping OnP, each: @escaping @MainActor (Clip) -> Void) async throws -> [String] {
    var bad: [String] = []
    for (i, x) in l.enumerated() {
        try Task.checkCancellation()
        on(Double(i) / Double(l.count), tr("Fayl \(i + 1)/\(l.count)", "Файл \(i + 1)/\(l.count)"))
        do {
            let u = try await x.url()
            let c = try await Media.importVisual(u, pid)
            if case .item = x { try? FileManager.default.removeItem(at: u) }
            await each(c)
        } catch is CancellationError { throw CancellationError() } catch { bad.append(error.localizedDescription) }
    }
    return bad
}
func newName() -> String {
    let f = DateFormatter()
    f.dateFormat = "dd.MM HH:mm"
    return tr("Loyiha ", "Проект ") + f.string(from: Date())
}
func dateText(_ d: Date) -> String { let f = DateFormatter(); f.dateFormat = "dd.MM.yyyy HH:mm"; return f.string(from: d) }
