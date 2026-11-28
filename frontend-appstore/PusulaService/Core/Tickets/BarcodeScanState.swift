import Foundation

/// The scanner stays paused through lookup, result, errors and price confirmation.
/// A deliberate rescan invalidates old completions instead of scheduling timed resets.
struct BarcodeScanState: Equatable {
    enum Phase: Equatable {
        case ready, lookingUp(UUID), result(UUID), failed(UUID), submitted, inactive
    }
    private(set) var phase: Phase = .ready
    var canScan: Bool { phase == .ready }

    mutating func begin() -> UUID? {
        guard canScan else { return nil }
        let request = UUID()
        phase = .lookingUp(request)
        return request
    }

    func accepts(_ request: UUID) -> Bool { phase == .lookingUp(request) }

    @discardableResult mutating func complete(_ request: UUID) -> Bool {
        guard accepts(request) else { return false }
        phase = .result(request)
        return true
    }

    @discardableResult mutating func fail(_ request: UUID) -> Bool {
        guard accepts(request) else { return false }
        phase = .failed(request)
        return true
    }

    mutating func rescan() { phase = .ready }
    mutating func invalidate() { phase = .inactive }
    mutating func activate() { if phase == .inactive { phase = .ready } }

    mutating func claimSubmission() -> Bool {
        guard case .result = phase else { return false }
        phase = .submitted
        return true
    }
}

enum BarcodeLookupPolicy {
    enum InvalidCode: LocalizedError {
        case invalid, multiple
        var errorDescription: String? {
            switch self {
            case .invalid: return "Barkod içeriği geçersiz. Lütfen başka bir barkod okutun."
            case .multiple: return "Birden fazla barkod görünüyor. Kamerayı tek bir barkoda yaklaştırıp yeniden tarayın."
            }
        }
    }

    static func singleCode(from codes: [String]) throws -> String {
        let distinct = Set(codes.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) })
        guard distinct.count <= 1 else { throw InvalidCode.multiple }
        return try normalizedCode(distinct.first ?? "")
    }

    static func normalizedCode(_ code: String) throws -> String {
        let value = code.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !value.isEmpty, value.unicodeScalars.count <= 255,
              !value.unicodeScalars.contains(where: { CharacterSet.controlCharacters.contains($0) })
        else { throw InvalidCode.invalid }
        return value
    }

    static func lookupPath(for code: String) throws -> String {
        let value = try normalizedCode(code)
        // Query items must also escape '+' (form decoders interpret a literal '+' as a space).
        let unreserved = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
        guard let encoded = value.addingPercentEncoding(withAllowedCharacters: unreserved)
        else { throw InvalidCode.invalid }
        return "/api/inventory/barcode?code=\(encoded)"
    }

    static func initialQuantity(stock: Double, fractional: Bool) -> Double {
        guard stock.isFinite, stock > 0 else { return 0 }
        return fractional ? min(stock, 0.001) : min(stock.rounded(.down), 1)
    }

    static func canAdd(quantity: Double, stock: Double, price: Double?, fractional: Bool) -> Bool {
        guard quantity.isFinite, stock.isFinite, stock > 0,
              quantity > 0, quantity <= stock, let price, price.isFinite, price >= 0 else { return false }
        return fractional || quantity.rounded() == quantity
    }
}
