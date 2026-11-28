#if DEBUG
import SwiftUI

enum BarcodeScannerFixture {
    static var isEnabled: Bool {
        #if targetEnvironment(simulator)
        AppStoreScreenshotMode.isEnabled && ProcessInfo.processInfo.environment["PUSULA_BARCODE_FIXTURE"] == "1"
        #else
        false
        #endif
    }
}

struct BarcodeFixtureCaptureMenu: View {
    let onCapture: ([String]) -> Void
    var body: some View {
        Menu("Örnek Oku") {
            Button("Ürün") { onCapture(["PRODUCT"]) }
            Button("Stok Yok") { onCapture(["ZERO"]) }
            Button("Bilinmeyen") { onCapture(["UNKNOWN"]) }
            Button("QR Adresi") { onCapture(["https://example.invalid/part?a=1&b=+2#top"]) }
            Button("Birden Fazla") { onCapture(["PRODUCT", "OTHER"]) }
            Button("Yavaş Yanıt") { onCapture(["SLOW"]) }
            Button("Bağlantı Hatası") { onCapture(["TLS"]) }
            Button("Kesilen İstek") { onCapture(["CANCEL"]) }
        }
        .accessibilityIdentifier("barcode.fixture.capture")
    }
}

@MainActor
struct BarcodeScannerHarness: View {
    @State private var showScanner = true
    @State private var added = 0

    private var scanner: BarcodeScannerView {
        var view = BarcodeScannerView { _, _, _ in added += 1 }
        view.testLookup = { code in
            _ = try BarcodeLookupPolicy.lookupPath(for: code)
            if code == "UNKNOWN" || code.hasPrefix("https:") { throw NetworkError.serverError(404) }
            if code == "TLS" { throw URLError(.secureConnectionFailed) }
            if code == "CANCEL" { throw URLError(.cancelled) }
            if code == "SLOW" { try? await Task.sleep(nanoseconds: 2_000_000_000) }
            let stock = code == "ZERO" ? 0 : 5
            let json = "{\"id\":55,\"partName\":\"Sentetik barkod ürünü\",\"quantity\":\(stock),\"sellPrice\":35,\"unitOfMeasure\":\"ADET\"}"
            return try JSONDecoder().decode(InventoryItemDTO.self, from: Data(json.utf8))
        }
        return view
    }

    var body: some View {
        VStack(spacing: 20) {
            Text("Eklenen ürün: \(added)").accessibilityIdentifier("barcode.fixture.added")
            Button("Tarayıcıyı Aç") { showScanner = true }
                .accessibilityIdentifier("barcode.fixture.open")
        }
        .sheet(isPresented: $showScanner) { scanner }
    }
}
#endif
