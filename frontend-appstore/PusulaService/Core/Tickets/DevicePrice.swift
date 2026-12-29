import Foundation

struct FxPrice: Codable, Equatable {
    let currency: String
    let amount: Decimal
    let rate: Decimal

    var lira: Decimal {
        var value = amount * rate
        var result = Decimal.zero
        NSDecimalRound(&result, &value, 2, .plain)
        return result
    }

    func display(quantity: Int = 1) -> String {
        let number = (amount * Decimal(quantity)).formatted(.number.locale(Locale(identifier: "tr_TR")).precision(.fractionLength(2)))
        return number + " " + currency
    }

    var rateText: String { PriceDraft.text(rate) }
}

struct PriceDraft {
    static let codes = ["TRY", "USD", "EUR", "GBP"]
    var currency = "TRY"
    var amount = ""
    var rate = ""

    init(fx: FxPrice? = nil, lira: Decimal? = nil) {
        currency = fx?.currency ?? "TRY"
        amount = (fx?.amount ?? lira).map(Self.text) ?? ""
        rate = fx?.rateText ?? ""
    }

    static func text(_ value: Decimal) -> String {
        NSDecimalNumber(decimal: value).stringValue.replacingOccurrences(of: ".", with: ",")
    }

    private func number(_ raw: String, _ pattern: String) -> Decimal? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ".")
        guard text.range(of: pattern, options: .regularExpression) != nil else { return nil }
        return Decimal(string: text, locale: Locale(identifier: "en_US_POSIX"))
    }

    var price: FxPrice? {
        guard Self.codes.contains(currency),
              let value = number(amount, #"^[0-9]{1,10}(?:\.[0-9]{1,2})?$"#),
              let exchange = number(currency == "TRY" ? "1" : rate, #"^[0-9]{1,6}(?:\.[0-9]{1,6})?$"#),
              exchange > 0 else { return nil }
        let result = FxPrice(currency: currency, amount: value, rate: exchange)
        guard result.lira < Decimal(10_000_000_000), value == 0 || result.lira > 0 else { return nil }
        return result
    }
}

struct DevicePriceChange: Encodable {
    let buyingFx: FxPrice
    let sellingFx: FxPrice
}

struct QuoteDevice: Decodable, Identifiable {
    let id: Int
    let brand, model: String
    let buyingPrice, sellingPrice: Decimal?
    let buyingFx, sellingFx: FxPrice?
}
