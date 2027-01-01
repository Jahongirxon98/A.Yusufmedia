import XCTest

/// Ekranlarni yurib chiqadi; rasmlar /tmp/ay papkasiga tushadi.
final class ScreenTests: XCTestCase {
    let app = XCUIApplication()
    override func setUp() { continueAfterFailure = false; app.launchArguments = ["-toza"] }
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
        let b = app.buttons[s].firstMatch, f = app.windows.firstMatch, W = f.frame.width
        for _ in 0..<16 {
            if b.exists, b.frame.width > 20, b.frame.midX > 24, b.frame.midX < W - 24 { b.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); return }
            f.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.94)).press(forDuration: 0.03, thenDragTo: f.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.94)))
        }
        shot("TOPILMADI"); XCTFail("vosita: \(s)")
    }
    func testYurish() {
        app.launch()
        tap("O‘zbekcha"); shot("bosh_uz"); tap("Русский"); shot("bosh_ru"); tap("O‘zbekcha")
        tap("Shablonlar"); sleep(2); shot("shablonlar"); tap("Bir nechta tanlash"); for x in ["Zarba", "Glitch"] { app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", x)).firstMatch.tap() }; sleep(1); shot("shablonlar_kop"); tap("Asosiy"); tap("Yordam"); sleep(1); shot("yordam")
    }
    func testMontaj() {
        app.launch(); tap("O‘zbekcha")
        let n = app.buttons["Namuna"].firstMatch
        if n.waitForExistence(timeout: 4) { n.tap() } else { app.buttons.matching(NSPredicate(format: "label CONTAINS 'Namuna loyiha'")).firstMatch.tap() }
        XCTAssertTrue(app.buttons["Eksport"].waitForExistence(timeout: 30)); sleep(3); shot("montaj")
        tap("Ijro"); sleep(3); shot("ijro"); tap("Pauza")
        let k = app.buttons["Klip 1"].firstMatch
        if k.waitForExistence(timeout: 5) { k.tap() } else { app.otherElements["Klip 1"].firstMatch.tap() }
        sleep(1); shot("klip"); tool("Rang"); sleep(2); shot("panel_rang"); tap("Tasdiqlash")
        tool("Kesish"); sleep(2); shot("kesish"); tap("1:1"); shot("kesish_1x1"); tap("Tayyor")
        app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)).tap(); sleep(1)
        tool("Shablon"); sleep(6); shot("shablon_panel")
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Glitch'")).firstMatch.tap(); sleep(8); shot("shablon_glitch")
        tap("Yozuvni almashtirish"); sleep(2); shot("yozuvlar"); tap("Tasdiqlash"); tool("Bezak"); sleep(3); shot("bezaklar"); tap("Tasdiqlash")
        tap("Eksport"); sleep(1); shot("eksport"); tap("720p"); tap("Saqlash")
        let al = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons.matching(NSPredicate(format: "label IN {'Allow', 'OK', 'Ruxsat berish'}")).firstMatch
        if al.waitForExistence(timeout: 120) { al.tap() }
        let tay = app.staticTexts["Tayyor!"].waitForExistence(timeout: 300); shot("tayyor"); XCTAssertTrue(tay)
    }
    /// Avtomontaj: simulyatordagi tayyor suratlar bilan boshidan oxirigacha.
    func testAvto() {
        app.launch(); tap("O‘zbekcha")
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Avtomontaj'")).firstMatch.tap()
        let im = app.images.matching(NSPredicate(format: "label BEGINSWITH[c] 'photo,' OR label BEGINSWITH[c] 'video,' OR identifier BEGINSWITH 'PXGGridLayout'"))
        let ok = im.firstMatch.waitForExistence(timeout: 150); shot("galereya"); if !ok { print(app.debugDescription) }
        XCTAssertTrue(ok); let n = min(4, im.count)
        for i in 0..<n { im.element(boundBy: i).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
        sleep(1)
        shot("galereya2")
        for x in ["Add", "Qo‘shish", "Done", "Добавить"] { let b = app.buttons[x].firstMatch; if b.exists, b.isHittable { b.tap(); break } }
        XCTAssertTrue(app.buttons["Davom etish"].waitForExistence(timeout: 20)); sleep(4); shot("tanlangan")
        tap("Davom etish"); sleep(1); shot("avto_sozlama"); tap("Yig‘ish")
        XCTAssertTrue(app.buttons["Boshqa variant"].waitForExistence(timeout: 90)); sleep(3); shot("avto_tayyor")
        tap("Boshqa variant"); sleep(6); shot("avto_variant"); tap("Tahrirlash"); sleep(4); shot("avto_tahrir")
        tool("Memlar"); sleep(2); shot("memlar"); tap("Tasdiqlash"); tool("Musiqa"); sleep(2); shot("musiqa"); tap("Trendlar"); sleep(6); shot("trendlar"); tap("Yopish")
        tool("Matn"); sleep(2); shot("matn_panel"); tap("Tasdiqlash"); sleep(1); tool("Uslub"); sleep(2); shot("uslub"); tap("Tasdiqlash")
        app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.84)).tap(); sleep(1)
        for x in ["Subtitr", "Uslublar", "Format", "Kollaj"] { tool(x); sleep(1); shot("panel_\(x)"); tap("Tasdiqlash") }
    }
}
