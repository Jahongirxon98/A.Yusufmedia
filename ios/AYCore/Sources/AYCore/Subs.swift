import Foundation

public struct Cue: Equatable, Sendable { public var startUs: Us, endUs: Us, text: String; public init(_ s: Us, _ e: Us, _ t: String) { startUs = s; endUs = e; text = t } }

public enum Subs {
    public static func decode(_ d: Data) -> String {
        let b = [UInt8](d.prefix(3)); var s: String
        if b.count > 1, b[0] == 0xFF, b[1] == 0xFE { s = String(data: d.dropFirst(2), encoding: .utf16LittleEndian) ?? "" } else if b.count > 1, b[0] == 0xFE, b[1] == 0xFF { s = String(data: d.dropFirst(2), encoding: .utf16BigEndian) ?? "" }
        else { s = String(data: d, encoding: .utf8) ?? String(data: d, encoding: .windowsCP1251) ?? "" }
        if s.hasPrefix("\u{FEFF}") { s.removeFirst() }; return s
    }
    public static func parse(_ d: Data) -> [Cue] { parse(decode(d)) }
    public static func parse(_ s: String) -> [Cue] {
        let re = try! NSRegularExpression(pattern: "(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})")
        let l = s.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n").components(separatedBy: "\n"); var o: [Cue] = [], i = 0
        func hit(_ x: String) -> NSTextCheckingResult? { re.firstMatch(in: x, range: NSRange(x.startIndex..., in: x)) }
        while i < l.count {
            guard let m = hit(l[i]) else { i += 1; continue }; let line = l[i]
            func g(_ k: Int) -> String { Range(m.range(at: k), in: line).map { String(line[$0]) } ?? "" }
            func num(_ k: Int) -> Us { Us(g(k)) ?? 0 }
            func t(_ k: Int) -> Us {
                let ms: Us = Us(g(k + 3).padding(toLength: 3, withPad: "0", startingAt: 0)) ?? 0
                let sec: Us = num(k) * 3600 + num(k + 1) * 60 + num(k + 2)
                return sec * second + ms * 1000
            }
            var tx: [String] = []; i += 1
            while i < l.count, !l[i].trimmingCharacters(in: .whitespaces).isEmpty, hit(l[i]) == nil {
                var x = l[i].replacingOccurrences(of: "<[^>]*>|\\{\\\\[^}]*\\}", with: "", options: .regularExpression); for (a, b) in [("&lt;", "<"), ("&gt;", ">"), ("&nbsp;", " "), ("&amp;", "&")] { x = x.replacingOccurrences(of: a, with: b) }
                tx.append(x.trimmingCharacters(in: .whitespaces)); i += 1 }
            let a = t(1), e = t(5), x = tx.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines); if !x.isEmpty, e > a { o.append(Cue(a, e, x)) }
        }
        return o.sorted { $0.startUs < $1.startUs }
    }
    public static func srt(_ c: [Cue]) -> String {
        func f(_ us: Us) -> String { let m = Int(us / 1000); return String(format: "%02d:%02d:%02d,%03d", m / 3_600_000, m / 60_000 % 60, m / 1000 % 60, m % 1000) }
        return c.sorted { $0.startUs < $1.startUs }.enumerated().map { "\($0 + 1)\n\(f($1.startUs)) --> \(f($1.endUs))\n\($1.text)\n" }.joined(separator: "\n")
    }
    public static func layer(_ c: Cue, like: Layer? = nil) -> Layer { var l = like ?? { var x = Layer(.text); x.cy = 0.82; x.scale = 0.8; return x }(); l.id = newId(); l.text = c.text; l.startUs = c.startUs; l.endUs = c.endUs; l.keys = []; l.sub = true; return l }
    public static func cues(_ p: Project) -> [Cue] { p.layers.filter(\.sub).map { Cue($0.startUs, $0.endUs, $0.text) } }
    /// So‘zlarni o‘qishga qulay qatorlarga yig‘adi.
    public static func group(_ w: [Cue]) -> [Cue] {
        var o: [[Cue]] = []
        for x in w.sorted(by: { $0.startUs < $1.startUs }) { if let g = o.last, x.startUs - g.last!.endUs <= 700_000, x.endUs - g[0].startUs <= 2_800_000, g.count < 6, g.reduce(0, { $0 + $1.text.count + 1 }) + x.text.count <= 34 { o[o.count - 1].append(x) } else { o.append([x]) } }
        return o.enumerated().map { i, g in let next = i + 1 < o.count ? o[i + 1][0].startUs : Us.max; return Cue(g[0].startUs, min(next, max(g.last!.endUs + 150_000, g[0].startUs + 500_000)), g.map(\.text).joined(separator: " ")) }
    }
}
