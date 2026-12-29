import Foundation

struct ProposalDTO: Codable, Identifiable {
    var id: Int?
    let companyId: Int?
    let customerId: Int?
    let customerName: String?
    let preparedById: Int?
    let preparedByName: String?
    let status: String?
    let validUntil: String?
    let note: String?
    let title: String?
    let taxRate: Decimal?
    let discount: Decimal?
    let subtotal: Decimal?
    let taxAmount: Decimal?
    let totalPrice: Decimal?
    var items: [ProposalItemDTO]?
}
