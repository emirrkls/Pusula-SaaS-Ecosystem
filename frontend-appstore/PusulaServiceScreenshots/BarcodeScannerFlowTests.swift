import XCTest

final class BarcodeScannerFlowTests: XCTestCase {
    override func setUpWithError() throws { continueAfterFailure = false }

    func testUnknownAndQRRemainInScannerAndCanRecoverToAddProduct() {
        let app = launch()
        for sample in ["Bilinmeyen", "QR Adresi"] {
            capture(sample, in: app)
            XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "kayıtlı ürün bulunamadı")).firstMatch.waitForExistence(timeout: 5))
            XCTAssertTrue(app.navigationBars["Barkod Okuyucu"].exists)
            XCTAssertFalse(app.buttons["barcode.fixture.capture"].isEnabled)
            app.buttons["barcode.rescan"].tap()
        }
        capture("Ürün", in: app)
        XCTAssertTrue(app.staticTexts["Sentetik barkod ürünü"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["barcode.fixture.capture"].isEnabled)
        app.buttons["barcode.add"].tap()
        XCTAssertTrue(app.staticTexts["barcode.fixture.added"].waitForExistence(timeout: 5))
        XCTAssertEqual(app.staticTexts["barcode.fixture.added"].label, "Eklenen ürün: 1")
    }

    func testMultipleCodesAndZeroStockRequireDeliberateRescanWithoutLogout() {
        let app = launch()
        capture("Birden Fazla", in: app)
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "Birden fazla barkod")).firstMatch.waitForExistence(timeout: 5))
        app.buttons["barcode.rescan"].tap()
        capture("Stok Yok", in: app)
        XCTAssertTrue(app.staticTexts["Sentetik barkod ürünü"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["barcode.add"].isEnabled)
        XCTAssertFalse(app.buttons["barcode.fixture.capture"].isEnabled)
        app.buttons["barcode.rescan"].tap()
        capture("Ürün", in: app)
        XCTAssertTrue(app.buttons["barcode.add"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["barcode.add"].isEnabled)
    }

    func testTransportFailureIsNotMisreportedAsUnknownBarcode() {
        let app = launch()
        capture("Bağlantı Hatası", in: app)
        XCTAssertTrue(app.buttons["barcode.rescan"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "kayıtlı ürün bulunamadı")).firstMatch.exists)
        XCTAssertTrue(app.navigationBars["Barkod Okuyucu"].exists)
        app.buttons["barcode.rescan"].tap()
        capture("Ürün", in: app)
        XCTAssertTrue(app.buttons["barcode.add"].waitForExistence(timeout: 5))
    }

    func testDismissedSlowLookupCannotAffectReopenedScanner() {
        let app = launch()
        capture("Yavaş Yanıt", in: app)
        XCTAssertFalse(app.buttons["barcode.fixture.capture"].isEnabled)
        app.buttons["İptal"].tap()
        XCTAssertTrue(app.buttons["barcode.fixture.open"].waitForExistence(timeout: 5))
        app.buttons["barcode.fixture.open"].tap()
        capture("Bilinmeyen", in: app)
        XCTAssertTrue(app.buttons["barcode.rescan"].waitForExistence(timeout: 5))
        let oldResult = app.staticTexts["Sentetik barkod ürünü"]
        XCTAssertFalse(oldResult.waitForExistence(timeout: 3))
        XCTAssertEqual(app.alerts.count, 0)
    }

    func testActiveCancellationOffersRescanInsteadOfAnEndlessSpinner() {
        let app = launch()
        capture("Kesilen İstek", in: app)
        XCTAssertTrue(app.buttons["barcode.rescan"].waitForExistence(timeout: 5))
        XCTAssertEqual(app.alerts.count, 0)
        app.buttons["barcode.rescan"].tap()
        capture("Ürün", in: app)
        XCTAssertTrue(app.buttons["barcode.add"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["barcode.add"].isEnabled)
    }

    private func launch() -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["--app-store-screenshots", "-AppleLanguages", "(tr)", "-AppleLocale", "tr_TR"]
        app.launchEnvironment["PUSULA_BARCODE_FIXTURE"] = "1"
        app.launch()
        XCTAssertTrue(app.buttons["barcode.fixture.capture"].waitForExistence(timeout: 5))
        return app
    }

    private func capture(_ sample: String, in app: XCUIApplication) {
        let menu = app.buttons["barcode.fixture.capture"]
        XCTAssertTrue(menu.waitForExistence(timeout: 5))
        XCTAssertTrue(menu.isEnabled)
        menu.tap()
        let action = app.buttons[sample]
        XCTAssertTrue(action.waitForExistence(timeout: 5))
        action.tap()
    }
}
