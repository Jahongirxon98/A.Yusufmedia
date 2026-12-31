import Foundation

public enum Sel: Equatable, Sendable { case none, clip(String), layer(String), audio(String)
    public var id: String { switch self { case .none: ""; case .clip(let i), .layer(let i), .audio(let i): i } } }

/// Tahrirlar tarixi va vaqt chizig‘i amallari. Asl fayllar o‘zgarmaydi.
public struct EditorCore: Sendable {
    public private(set) var project: Project
    public private(set) var version = 0
    public var sel = Sel.none
    private var past: [Project] = [], future: [Project] = [], base: Project?
    public static let history = 100
    public init(_ p: Project) { project = p }
    public var canUndo: Bool { !past.isEmpty || base != nil }
    public var canRedo: Bool { !future.isEmpty }

    private mutating func put(_ p: Project) { project = p; version += 1; if (clip == nil && layer == nil && audio == nil) { sel = .none } }
    public mutating func commit(_ p: Project) {
        let b = base ?? project; base = nil; if p == b { put(p); return }
        past.append(b); if past.count > Self.history { past.removeFirst() }; future = []; var q = p; q.updated = Us(Date().timeIntervalSince1970 * 1000); put(q)
    }
    /// Surish paytida: ko‘rinadi, tarixga bitta amal bo‘lib yoziladi.
    public mutating func live(_ p: Project) { if base == nil { base = project }; put(p) }
    public mutating func done() { if base != nil { commit(project) } }
    public mutating func revert() { if let b = base { base = nil; put(b) } }
    public mutating func undo() { done(); guard let p = past.popLast() else { return }; future.append(project); put(p) }
    public mutating func redo() { done(); guard let p = future.popLast() else { return }; past.append(project); put(p) }

    public var clip: Clip? { if case .clip(let i) = sel { return project.clips.first { $0.id == i } }; return nil }
    public var layer: Layer? { if case .layer(let i) = sel { return project.layers.first { $0.id == i } }; return nil }
    public var audio: AudioTrack? { if case .audio(let i) = sel { return project.audios.first { $0.id == i } }; return nil }
    public var clipIndex: Int? { project.clips.firstIndex { $0.id == sel.id } }

    private mutating func apply(_ p: Project, _ l: Bool) { if l { live(p) } else { commit(p) } }
    public mutating func editClip(live l: Bool = false, _ id: String? = nil, _ f: (inout Clip) -> Void) { var p = project; guard let i = p.clips.firstIndex(where: { $0.id == id ?? sel.id }) else { return }; f(&p.clips[i]); apply(p, l) }
    public mutating func editLayer(live l: Bool = false, _ id: String? = nil, _ f: (inout Layer) -> Void) { var p = project; guard let i = p.layers.firstIndex(where: { $0.id == id ?? sel.id }) else { return }; f(&p.layers[i]); apply(p, l) }
    public mutating func editAudio(live l: Bool = false, _ id: String? = nil, _ f: (inout AudioTrack) -> Void) { var p = project; guard let i = p.audios.firstIndex(where: { $0.id == id ?? sel.id }) else { return }; f(&p.audios[i]); apply(p, l) }
    public mutating func edit(live l: Bool = false, _ f: (inout Project) -> Void) { var p = project; f(&p); apply(p, l) }

    public mutating func add(clips c: [Clip], at t: Us) {
        guard let f = c.first else { return }; let i: Int
        if let s = project.segs.first(where: { t < $0.endUs }) { i = t - s.startUs < s.clip.durUs / 2 ? s.index : s.index + 1 } else { i = project.clips.count }
        edit { $0.clips.insert(contentsOf: c, at: i) }; sel = .clip(f.id)
    }
    public mutating func add(layer l: Layer) { edit { $0.layers.append(l) }; sel = .layer(l.id) }
    public mutating func add(audio a: AudioTrack) { edit { $0.audios.append(a) }; sel = .audio(a.id) }
    public func span(at t: Us, _ d: Us = 3 * second) -> (Us, Us) { let tot = project.totalUs, a = min(max(0, t), max(0, tot - 500_000)); return (a, min(max(tot, a + 500_000), a + d)) }

    public mutating func delete() { let s = sel; sel = .none; edit { p in switch s { case .clip(let i): p.clips.removeAll { $0.id == i }; case .layer(let i): p.layers.removeAll { $0.id == i }; case .audio(let i): p.audios.removeAll { $0.id == i }; case .none: break } } }
    public mutating func duplicate() {
        if var c = clip, let i = clipIndex { c.id = newId(); edit { $0.clips.insert(c, at: i + 1) }; sel = .clip(c.id) }
        else if var l = layer { l.id = newId(); l.cx = min(0.95, l.cx + 0.06); l.cy = min(0.95, l.cy + 0.04); add(layer: l) }
        else if var a = audio { a.startUs = a.endUs; a.id = newId(); add(audio: a) }
    }
    /// Vaqt belgisi joyida bo‘ladi; umumiy vaqt va harakat saqlanadi.
    public mutating func split(at t: Us) -> Bool {
        func cut(_ keys: [Key], _ d: Us, _ b: Key) -> ([Key], [Key]) { if keys.isEmpty { return ([], []) }; var k = Keys.at(keys, d, b); k.t = d; var z = k; z.t = 0; return (Keys.upsert(keys.filter { $0.t <= d }, k), Keys.upsert(keys.filter { $0.t >= d }.map { var q = $0; q.t -= d; return q }, z)) }
        if let l = layer { if l.pin || t <= l.startUs + 100_000 || t >= l.endUs - 100_000 { return false }; let d = t - l.startUs, k = cut(l.keys, d, l.base); var a = l, b = l; a.endUs = t; a.animOut = "none"; a.keys = k.0; b.id = newId(); b.startUs = t; b.inUs += Us(Double(d) * l.speed); b.animIn = "none"; b.keys = k.1
            edit { p in let i = p.layers.firstIndex { $0.id == l.id }!; p.layers[i] = a; p.layers.insert(b, at: i + 1) }; sel = .layer(b.id); return true }
        if let a = audio { if t <= a.startUs + 100_000 || t >= a.endUs - 100_000 { return false }; let c = a.inUs + t - a.startUs; var x = a, y = a; x.outUs = c; x.fadeOutUs = 0; y.id = newId(); y.startUs = t; y.inUs = c; y.fadeInUs = 0
            edit { p in let i = p.audios.firstIndex { $0.id == a.id }!; p.audios[i] = x; p.audios.insert(y, at: i + 1) }; sel = .audio(y.id); return true }
        let hit = project.segs.filter { t >= $0.startUs && t < $0.endUs }; guard let s = hit.last(where: { $0.clip.id == sel.id }) ?? hit.last else { return false }; let c = s.clip, d = t - s.startUs; if d < 100_000 || c.durUs - d < 100_000 { return false }
        let m = c.inUs + Us((Double(d) * c.speed).rounded()), k = cut(c.keys, d, c.base); var a = c, b = c; a.outUs = m; a.transition = "none"; a.keys = k.0; b.id = newId(); b.inUs = m; b.keys = k.1
        edit { $0.clips[s.index] = a; $0.clips.insert(b, at: s.index + 1) }; sel = .clip(b.id); return true
    }
    public mutating func move(_ from: Int, _ to: Int) { guard from != to, project.clips.indices.contains(from) else { return }; edit { let c = $0.clips.remove(at: from); $0.clips.insert(c, at: min(max(0, to), $0.clips.count)) } }
    public mutating func order(up: Bool) { guard let i = project.layers.firstIndex(where: { $0.id == sel.id }) else { return }; let j = up ? i + 1 : i - 1; guard project.layers.indices.contains(j) else { return }; edit { $0.layers.swapAt(i, j) } }

    public mutating func trimClip(_ id: String, left: Bool, by dUs: Us) { editClip(live: true, id) { c in
        let d = Us(Double(dUs) * c.speed), mn = Us(Double(minClipUs * 2) * c.speed)
        if c.isPhoto { c.outUs = min(photoMaxUs, max(mn, c.outUs - c.inUs + (left ? -d : d))); c.inUs = 0 }
        else if left { let n = min(max(0, c.inUs + d), c.outUs - mn), sh = Us(Double(n - c.inUs) / c.speed); c.keys = c.keys.map { var k = $0; k.t = max(0, k.t - sh); return k }; c.inUs = n } else { c.outUs = max(c.inUs + mn, min(c.srcDurUs, c.outUs + d)) } } }
    public mutating func trimLayer(_ id: String, left: Bool, by d: Us) { editLayer(live: true, id) { l in let v = l.kind == .video
        if left { let lo = v ? max(0, l.startUs - Us(Double(l.inUs) / l.speed)) : 0, n = min(max(lo, l.startUs + d), l.endUs - 200_000), sh = n - l.startUs; if v { l.inUs += Us(Double(sh) * l.speed) }; l.keys = l.keys.map { var k = $0; k.t = max(0, k.t - sh); return k }; l.startUs = n }
        else { let hi = v ? l.startUs + Us(Double(l.srcDurUs - l.inUs) / l.speed) : Us.max; l.endUs = max(l.startUs + 200_000, min(hi, l.endUs + d)) } } }
    public mutating func trimAudio(_ id: String, left: Bool, by d: Us) { editAudio(live: true, id) { a in if left { let n = min(max(max(0, a.inUs - a.startUs), a.inUs + d), a.outUs - 200_000); a.startUs += n - a.inUs; a.inUs = n } else { a.outUs = max(a.inUs + 200_000, min(a.srcDurUs, a.outUs + d)) } } }
    public mutating func shiftLayer(_ id: String, by d: Us) { editLayer(live: true, id) { l in let n = max(0, l.startUs + d), k = l.durUs; l.startUs = n; l.endUs = n + k } }
    public mutating func shiftAudio(_ id: String, by d: Us) { editAudio(live: true, id) { $0.startUs = max(0, $0.startUs + d) } }

    public func local(_ t: Us) -> Us {
        if let c = clip, let s = project.segs.first(where: { $0.clip.id == c.id }) { return min(max(0, t - s.startUs), c.durUs) }
        if let l = layer { return min(max(0, t - project.start(l)), project.end(l) - project.start(l)) }; return 0
    }
    /// true — qo‘shildi, false — shu joydagi kalit olib tashlandi.
    public mutating func toggleKey(at t: Us) -> Bool {
        let x = local(t); func f(_ ks: [Key], _ b: Key) -> ([Key], Bool) { if let n = Keys.near(ks, x) { return (ks.filter { $0 != n }, false) }; var k = Keys.at(ks, x, b); k.t = x; return (Keys.upsert(ks, k), true) }
        if let l = layer { let r = f(l.keys, l.base); editLayer { $0.keys = r.0 }; return r.1 }; if let c = clip { let r = f(c.keys, c.base); editClip { $0.keys = r.0 }; return r.1 }; return false
    }
    public mutating func place(live l: Bool, at t: Us, _ f: (inout Key) -> Void) {
        let x = local(t)
        if layer != nil { editLayer(live: l) { y in if y.keys.isEmpty { var k = y.base; f(&k); y.cx = k.x; y.cy = k.y; y.scale = k.s; y.rotation = k.r; y.opacity = k.o } else { var k = Keys.at(y.keys, x, y.base); f(&k); k.t = x; y.keys = Keys.upsert(y.keys, k) } } }
        else if clip != nil { editClip(live: l) { c in if c.keys.isEmpty { var k = c.base; f(&k); c.panX = k.x; c.panY = k.y; c.zoom = k.s } else { var k = Keys.at(c.keys, x, c.base); f(&k); k.t = x; c.keys = Keys.upsert(c.keys, k) } } }
    }
    /// Yo‘qolgan faylni qayta bog‘lash: shu manbadan olingan hamma joy yangilanadi.
    public mutating func relink(_ old: String, clip c: Clip? = nil, layer l: Layer? = nil, audio a: AudioTrack? = nil) { edit { p in
        if let c { for i in p.clips.indices where p.clips[i].path == old { let k = p.clips[i], len = min(k.outUs - k.inUs, c.srcDurUs), s = min(k.inUs, c.srcDurUs - len); p.clips[i].path = c.path; p.clips[i].name = c.name; p.clips[i].isPhoto = c.isPhoto; p.clips[i].srcDurUs = c.srcDurUs; p.clips[i].hasAudio = c.hasAudio; p.clips[i].width = c.width; p.clips[i].height = c.height; p.clips[i].inUs = s; p.clips[i].outUs = s + len } }
        if let l { for i in p.layers.indices where p.layers[i].path == old { p.layers[i].path = l.path; p.layers[i].kind = l.kind; p.layers[i].vw = l.vw; p.layers[i].vh = l.vh; p.layers[i].srcDurUs = l.srcDurUs; p.layers[i].hasAudio = l.hasAudio; p.layers[i].inUs = min(p.layers[i].inUs, max(0, l.srcDurUs - 100_000)) } }
        if let a { for i in p.audios.indices where p.audios[i].path == old { p.audios[i].path = a.path; p.audios[i].name = a.name; p.audios[i].srcDurUs = a.srcDurUs; p.audios[i].inUs = min(p.audios[i].inUs, a.srcDurUs / 2); p.audios[i].outUs = min(p.audios[i].outUs, a.srcDurUs) } } } }
}
