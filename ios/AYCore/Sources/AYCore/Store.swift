import Foundation

/// Xavfsiz saqlash: vaqtinchalik fayl → tekshirish → almashtirish; oldingi nusxa .bak bo‘lib qoladi.
public enum ProjectFile {
    public static func save(_ p: Project, to dir: URL) throws {
        let fm = FileManager.default; try fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let f = dir.appendingPathComponent("project.json"), b = dir.appendingPathComponent("project.json.bak"), d = try p.data()
        _ = try Project.of(d)
        if fm.fileExists(atPath: f.path) { try? fm.removeItem(at: b); try fm.copyItem(at: f, to: b) }
        try d.write(to: f, options: .atomic)
    }
    public static func load(_ dir: URL) -> Project? {
        for n in ["project.json", "project.json.bak"] { if let d = try? Data(contentsOf: dir.appendingPathComponent(n)), let p = try? Project.of(d) { return p } }
        return nil
    }
}
