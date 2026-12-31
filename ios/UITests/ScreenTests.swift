import XCTest

/// Ekranlarni yurib chiqadi; rasmlar /tmp/ay papkasiga tushadi.
final class ScreenTests: XCTestCase {
    let app = XCUIApplication()
    override func setUp() { continueAfterFailure = false }
    func shot(_ n: String) {
        let d = XCUIScreen.main.screenshot()
        try? FileManager.default.createDirectory(atPath: "/tmp/ay", withIntermediateDirectories: true)
        try? d.pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/ay/ekran_\(n).png"))
        let a = XCTAttachment(screenshot: d); a.name = n; a.lifetime = .keepAlways; add(a)
    }
    func tap(_ s: String, _ t: TimeInterval = 10) {
        let b = app.buttons[s].firstMatch
        XCTAssertTrue(b.waitForExistence(timeout: t), "tugma: \(s)")
        b.tap()
    }
    func tool(_ s: String) {
        let b = app.buttons[s].firstMatch
        for _ in 0..<14 { if b.exists, b.isHittable { b.tap(); return }; let f = app.windows.firstMatch; f.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.93)).press(forDuration: 0.02, thenDragTo: f.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.93))) }
        shot("TOPILMADI"); XCTFail("vosita: \(s)")
    }
    func testYurish() {
        app.launch()
        tap("O‘zbekcha"); shot("bosh_uz"); tap("Русский"); shot("bosh_ru"); tap("O‘zbekcha")
        tap("Shablonlar"); sleep(2); shot("shablonlar"); tap("Ko‘rish"); sleep(3); shot("shablon_namuna"); tap("Yopish"); tap("Asosiy"); tap("Yordam"); sleep(1); shot("yordam")
    }
    func testMontaj() {
        app.launch(); tap("O‘zbekcha")
        let n = app.buttons["Namuna"].firstMatch
        if n.waitForExistence(timeout: 4) { n.tap() } else { app.buttons.matching(NSPredicate(format: "label CONTAINS 'Namuna loyiha'")).firstMatch.tap() }
        XCTAssertTrue(app.buttons["Eksport"].waitForExistence(timeout: 30)); sleep(3); shot("montaj")
        tap("Ijro"); sleep(3); shot("ijro"); tap("Pauza")
        let k = app.buttons["Klip 1"].firstMatch
        if k.waitForExistence(timeout: 5) { k.tap() } else { app.otherElements["Klip 1"].firstMatch.tap() }
        shot("klip"); tool("Rang"); sleep(2); shot("panel_rang"); tap("Tasdiqlash")
        tool("Kesish"); sleep(2); shot("kesish"); tap("1:1"); shot("kesish_1x1"); tap("Tayyor")
        tap("Eksport"); sleep(1); shot("eksport"); tap("720p"); tap("Saqlash")
        let al = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons.matching(NSPredicate(format: "label IN {'Allow', 'OK', 'Ruxsat berish'}")).firstMatch
        if al.waitForExistence(timeout: 120) { al.tap() }
        XCTAssertTrue(app.staticTexts["Tayyor!"].waitForExistence(timeout: 120)); shot("tayyor")
    }
}
