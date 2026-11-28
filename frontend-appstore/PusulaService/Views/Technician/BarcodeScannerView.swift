import SwiftUI
import AVFoundation

/// Barcode scanner view using AVFoundation camera.
/// When a barcode is detected, looks it up via API and returns the InventoryItemDTO.
@MainActor
struct BarcodeScannerView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var scanState = BarcodeScanState()
    @State private var lookupTask: Task<Void, Never>?
    @State private var foundItem: InventoryItemDTO?
    @State private var errorMessage: String?
    @State private var quantity = 1.0
    @State private var unitPriceText = ""
    @State private var showPriceChangeConfirmation = false
    
    let onItemSelected: (InventoryItemDTO, Double, Double) -> Void
    #if DEBUG
    var testLookup: (@MainActor (String) async throws -> InventoryItemDTO)?
    #endif
    
    var body: some View {
        NavigationStack {
            ZStack {
                // Camera preview
                cameraPreview.ignoresSafeArea()
                
                // Overlay
                VStack {
                    Spacer()
                    
                    // Scan guide frame
                    RoundedRectangle(cornerRadius: PusulaTheme.radius)
                        .stroke(PusulaTheme.accent, lineWidth: 2)
                        .frame(width: 280, height: 160)
                        .background(.black.opacity(0.01)) // Invisible tap target
                    
                    Spacer()
                    
                    // Result card
                    if let item = foundItem {
                        foundItemCard(item)
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    } else if isSearching {
                        ProgressView("Ürün aranıyor...")
                            .padding()
                            .background(.ultraThinMaterial)
                            .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
                    } else if let error = errorMessage {
                        VStack(spacing: 12) {
                            Label(error, systemImage: "exclamationmark.triangle.fill")
                                .font(.subheadline)
                            Button(action: restartScanning) {
                                Label("Yeniden Tara", systemImage: "barcode.viewfinder")
                            }
                            .buttonStyle(.borderedProminent)
                            .accessibilityIdentifier("barcode.rescan")
                        }
                        .padding()
                        .background(.ultraThinMaterial)
                        .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
                    } else {
                        Text("Barkodu kameraya gösterin")
                            .font(.subheadline)
                            .padding()
                            .background(.ultraThinMaterial)
                            .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
                    }
                }
                .padding()
            }
            .pusulaKeyboardDismissal()
            .navigationTitle("Barkod Okuyucu")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("İptal") { dismiss() }
                }
                #if DEBUG
                if isOfflineTest {
                    ToolbarItem(placement: .topBarTrailing) {
                        BarcodeFixtureCaptureMenu(onCapture: handleBarcodes)
                            .disabled(!scanState.canScan)
                    }
                }
                #endif
            }
            .animation(.spring(duration: 0.3), value: foundItem != nil)
            .onAppear { scanState.activate() }
            .onDisappear {
                lookupTask?.cancel()
                lookupTask = nil
                scanState.invalidate()
            }
            .alert("Satış fiyatı değiştirilsin mi?", isPresented: $showPriceChangeConfirmation) {
                Button("Vazgeç", role: .cancel) {}
                Button("Onayla ve Ekle") {
                    if let item = foundItem { submit(item) }
                }
            } message: {
                if let item = foundItem {
                    Text("Envanter fiyatı: \(formatCurrency(item.sellPrice ?? 0))\nYeni fiyat: \(formatCurrency(parsedUnitPrice ?? 0))")
                }
            }
        }
    }
    
    private func foundItemCard(_ item: InventoryItemDTO) -> some View {
        VStack(spacing: 14) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(item.partName)
                        .font(.headline)
                    HStack(spacing: 8) {
                        if let brand = item.brand {
                            Text(brand)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Text("Stok: \(formatQuantity(item.quantity)) \(item.unitLabel)")
                            .font(.caption)
                            .foregroundColor(item.quantity > 0 ? .green : .red)
                    }
                }
                Spacer()
                Text(formatCurrency(item.sellPrice ?? 0))
                    .font(.title3.weight(.bold))
                    .foregroundColor(PusulaTheme.accent)
            }
            
            if item.quantity > 0 {
                HStack {
                Text("Miktar:")
                    .font(.subheadline)
                TextField(item.unitLabel, value: $quantity, format: .number)
                    .keyboardType(.decimalPad)
                    .textFieldStyle(.roundedBorder)
                Stepper("\(formatQuantity(quantity)) \(item.unitLabel)", value: $quantity,
                        in: quantityStep(item)...max(item.quantity, quantityStep(item)), step: quantityStep(item))
                    .font(.subheadline.weight(.semibold))
                }
            } else {
                Label("Stok yok. Bu ürün servis fişine eklenemez.", systemImage: "exclamationmark.triangle")
                    .font(.subheadline)
                    .foregroundStyle(.red)
            }

            VStack(alignment: .leading, spacing: 6) {
                Text("Bu servisteki birim satış fiyatı")
                    .font(.caption.weight(.semibold))
                TextField("Birim satış fiyatı", text: $unitPriceText)
                    .keyboardType(.decimalPad)
                    .textFieldStyle(.roundedBorder)
                if let price = parsedUnitPrice {
                    Text("Toplam: \(formatCurrency(price * quantity))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            
            Button(action: {
                PusulaKeyboard.dismiss()
                if isPriceChanged(from: item.sellPrice ?? 0) {
                    showPriceChangeConfirmation = true
                } else {
                    submit(item)
                }
            }) {
                HStack {
                    Image(systemName: "cart.badge.plus")
                    Text("Sepete Ekle")
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .font(.headline)
            }
            .background(PusulaTheme.accent)
            .foregroundColor(.white)
            .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
            .disabled(!BarcodeLookupPolicy.canAdd(quantity: quantity, stock: item.quantity,
                                                  price: parsedUnitPrice, fractional: item.allowsFractionalQuantity))
            .accessibilityIdentifier("barcode.add")
            Button(action: restartScanning) {
                Label("Başka Barkod Tara", systemImage: "barcode.viewfinder")
            }
            .accessibilityIdentifier("barcode.rescan")
        }
        .padding()
        .background(.ultraThickMaterial)
        .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
    }
    
    private var isSearching: Bool {
        if case .lookingUp = scanState.phase { return true }
        return false
    }

    @ViewBuilder private var cameraPreview: some View {
        #if DEBUG
        if isOfflineTest { Color.black }
        else { CameraPreview(isScanningEnabled: scanState.canScan, onBarcodesDetected: handleBarcodes) }
        #else
        CameraPreview(isScanningEnabled: scanState.canScan, onBarcodesDetected: handleBarcodes)
        #endif
    }

    private var isOfflineTest: Bool {
        #if DEBUG
        BarcodeScannerFixture.isEnabled && testLookup != nil
        #else
        false
        #endif
    }

    private func acceptsSession(_ snapshot: AuthenticatedSessionSnapshot?) -> Bool {
        if isOfflineTest { return true }
        guard let snapshot else { return false }
        return SessionManager.shared.isCurrent(snapshot)
    }

    private func lookupItem(_ code: String) async throws -> InventoryItemDTO {
        #if DEBUG
        if isOfflineTest, let testLookup { return try await testLookup(code) }
        #endif
        return try await TicketService.lookupBarcode(code)
    }

    private func handleBarcodes(_ codes: [String]) {
        guard let request = scanState.begin() else { return }
        errorMessage = nil
        foundItem = nil
        let code: String
        do { code = try BarcodeLookupPolicy.singleCode(from: codes) }
        catch {
            errorMessage = error.localizedDescription
            scanState.fail(request)
            return
        }
        let snapshot = SessionManager.shared.authenticatedSnapshot
        guard acceptsSession(snapshot) else {
            scanState.fail(request)
            errorMessage = "Oturum bulunamadı. Lütfen tekrar giriş yapın."
            return
        }
        lookupTask = Task { @MainActor in
            do {
                let item = try await lookupItem(code)
                try Task.checkCancellation()
                guard acceptsSession(snapshot), scanState.complete(request) else { return }
                quantity = BarcodeLookupPolicy.initialQuantity(stock: item.quantity, fractional: item.allowsFractionalQuantity)
                unitPriceText = editableBarcodePriceText(item.sellPrice ?? 0)
                foundItem = item
            } catch {
                guard acceptsSession(snapshot), scanState.fail(request) else { return }
                if LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled) {
                    // Dismiss/rescan already invalidated the request above. An unexpected
                    // cancellation while still visible must not leave a permanent spinner.
                    errorMessage = "Tarama tamamlanamadı. Yeniden tarayabilirsiniz."
                } else if case NetworkError.serverError(404) = error {
                    errorMessage = "Bu barkodla kayıtlı ürün bulunamadı. Ürünü envantere ekleyin veya başka barkod tarayın."
                } else {
                    errorMessage = error.localizedDescription
                }
            }
        }
    }

    private func restartScanning() {
        lookupTask?.cancel()
        lookupTask = nil
        foundItem = nil
        errorMessage = nil
        showPriceChangeConfirmation = false
        quantity = 1
        unitPriceText = ""
        scanState.rescan()
    }

    private var parsedUnitPrice: Double? {
        guard let value = parseEditableBarcodePrice(unitPriceText), value >= 0, value.isFinite else { return nil }
        return value
    }

    private func isPriceChanged(from inventoryPrice: Double) -> Bool {
        guard let price = parsedUnitPrice else { return false }
        return abs(price - inventoryPrice) >= 0.005
    }

    private func submit(_ item: InventoryItemDTO) {
        PusulaKeyboard.dismiss()
        guard let price = parsedUnitPrice, foundItem?.id == item.id,
              BarcodeLookupPolicy.canAdd(quantity: quantity, stock: item.quantity,
                                         price: price, fractional: item.allowsFractionalQuantity),
              scanState.claimSubmission() else { return }
        onItemSelected(item, quantity, price)
        dismiss()
    }

    private func formatCurrency(_ value: Double) -> String {
        value.formatted(.currency(code: "TRY").locale(Locale(identifier: "tr_TR")))
    }

    private func quantityStep(_ item: InventoryItemDTO) -> Double { item.allowsFractionalQuantity ? 0.001 : 1 }

    private func formatQuantity(_ value: Double) -> String {
        value.formatted(.number.precision(.fractionLength(0...3)).locale(Locale(identifier: "tr_TR")))
    }
}

private func editableBarcodePriceText(_ value: Double) -> String {
    String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), value)
}

private func parseEditableBarcodePrice(_ text: String) -> Double? {
    let compact = text
        .trimmingCharacters(in: .whitespacesAndNewlines)
        .replacingOccurrences(of: " ", with: "")
        .replacingOccurrences(of: "\u{00A0}", with: "")
    guard !compact.isEmpty else { return nil }

    let normalized: String
    if let comma = compact.lastIndex(of: ","), let dot = compact.lastIndex(of: ".") {
        if comma > dot {
            normalized = compact.replacingOccurrences(of: ".", with: "")
                .replacingOccurrences(of: ",", with: ".")
        } else {
            normalized = compact.replacingOccurrences(of: ",", with: "")
        }
    } else if compact.contains(",") {
        normalized = compact.replacingOccurrences(of: ",", with: ".")
    } else {
        normalized = compact
    }
    return Double(normalized)
}

// MARK: - Camera Preview (AVFoundation)

struct CameraPreview: UIViewControllerRepresentable {
    let isScanningEnabled: Bool
    let onBarcodesDetected: ([String]) -> Void
    
    func makeUIViewController(context: Context) -> CameraScannerController {
        let controller = CameraScannerController()
        controller.isScanningEnabled = isScanningEnabled
        controller.onBarcodesDetected = onBarcodesDetected
        return controller
    }
    
    func updateUIViewController(_ uiViewController: CameraScannerController, context: Context) {
        uiViewController.isScanningEnabled = isScanningEnabled
        uiViewController.onBarcodesDetected = onBarcodesDetected
    }

    static func dismantleUIViewController(_ controller: CameraScannerController, coordinator: ()) {
        controller.stopCapture()
    }
}

class CameraScannerController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    private let capture = BarcodeCaptureDriver()
    private var isVisible = false
    var previewLayer: AVCaptureVideoPreviewLayer?
    var isScanningEnabled = true
    var onBarcodesDetected: (([String]) -> Void)?
    
    override func viewDidLoad() {
        super.viewDidLoad()
        
        let preview = AVCaptureVideoPreviewLayer(session: capture.session)
        preview.videoGravity = .resizeAspectFill
        preview.frame = view.layer.bounds
        view.layer.addSublayer(preview)
        
        previewLayer = preview
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        isVisible = true
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: capture.start(delegate: self)
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                DispatchQueue.main.async {
                    guard let self, granted, self.isVisible else { return }
                    self.capture.start(delegate: self)
                }
            }
        default: break
        }
    }
    
    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.layer.bounds
    }
    
    func metadataOutput(_ output: AVCaptureMetadataOutput,
                        didOutput metadataObjects: [AVMetadataObject],
                        from connection: AVCaptureConnection) {
        guard isVisible, isScanningEnabled else { return }
        let codes = metadataObjects.compactMap { ($0 as? AVMetadataMachineReadableCodeObject)?.stringValue }
        guard !codes.isEmpty else { return }
        // Close the delivery gate synchronously, before SwiftUI has redrawn the result.
        isScanningEnabled = false
        
        // Haptic feedback
        let generator = UIImpactFeedbackGenerator(style: .medium)
        generator.impactOccurred()
        
        onBarcodesDetected?(codes)
    }
    
    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        stopCapture()
    }

    func stopCapture() {
        isVisible = false
        capture.stop()
    }
}

/// Only this serial queue mutates session configuration/running state. The immutable
/// session reference is also used by the preview layer; no UIKit work runs here.
private final class BarcodeCaptureDriver: @unchecked Sendable {
    let session = AVCaptureSession()
    private let sessionQueue = DispatchQueue(label: "com.pusula.barcode.capture", qos: .userInitiated)
    private var configured = false

    func start(delegate: AVCaptureMetadataOutputObjectsDelegate) {
        sessionQueue.async { [self] in
            if !configured {
                guard let device = AVCaptureDevice.default(for: .video),
                      let input = try? AVCaptureDeviceInput(device: device) else { return }
                let output = AVCaptureMetadataOutput()
                session.beginConfiguration()
                guard session.canAddInput(input), session.canAddOutput(output) else {
                    session.commitConfiguration()
                    return
                }
                session.addInput(input)
                session.addOutput(output)
                output.setMetadataObjectsDelegate(delegate, queue: .main)
                let supported: [AVMetadataObject.ObjectType] = [.ean8, .ean13, .code128, .qr, .upce, .code39]
                output.metadataObjectTypes = supported.filter { output.availableMetadataObjectTypes.contains($0) }
                session.commitConfiguration()
                configured = true
            }
            if !session.isRunning { session.startRunning() }
        }
    }

    func stop() {
        sessionQueue.async { [self] in
            if session.isRunning { session.stopRunning() }
        }
    }
}
