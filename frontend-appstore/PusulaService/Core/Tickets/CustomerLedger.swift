import Foundation

/// The customer endpoint returns an entity with a nested owner. The list endpoint
/// returns flat DTOs. A party's name is not a reliable customer identifier.
struct CustomerLedgerReference: Decodable {
    struct Owner: Decodable { let id: Int? }

    let id: Int
    let companyId: Int?
    let customerId: Int?
    let customer: Owner?
    let balance: Decimal?

    func matches(customerID: Int, companyID: Int) -> Bool {
        guard companyId == nil || companyId == companyID else { return false }
        let owners = [customerId, customer?.id].compactMap { $0 }
        return !owners.isEmpty && owners.allSatisfy { $0 == customerID }
    }
}

struct CustomerLedger: Decodable {
    struct Entry: Decodable, Identifiable {
        let id: Int
        let type: String
        let amount: Decimal
        let balanceAfter: Decimal
        let effectiveDate: String
        let description: String?

        var title: String {
            switch type {
            case "CHARGE": return "Borçlandırma"
            case "PAYMENT": return "Tahsilat"
            case "DISCOUNT": return "İndirim"
            case "REVERSAL": return "Borç iptali"
            case "ADJUSTMENT": return "Düzeltme"
            default: return "Diğer işlem"
            }
        }
    }

    let accountId: Int
    let customerId: Int?
    let currentBalance: Decimal
    let transactions: [Entry]

    func matches(customerID: Int, accountID: Int) -> Bool {
        customerId == customerID && accountId == accountID
    }

    struct Totals {
        var charges = Decimal.zero
        var payments = Decimal.zero
        var discounts = Decimal.zero
        var reversals = Decimal.zero
        var adjustments = Decimal.zero
    }

    // Transactions are signed. Discounts and reversals affect the server balance
    // but must not inflate the amount collected from the customer.
    var totals: Totals {
        transactions.reduce(into: Totals()) { result, entry in
            switch entry.type {
            case "CHARGE": result.charges += entry.amount
            case "PAYMENT": result.payments -= entry.amount
            case "DISCOUNT": result.discounts -= entry.amount
            case "REVERSAL": result.reversals -= entry.amount
            case "ADJUSTMENT": result.adjustments += entry.amount
            default: break
            }
        }
    }
}
