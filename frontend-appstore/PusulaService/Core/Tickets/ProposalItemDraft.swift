import Foundation

struct ProposalItemDTO: Codable, Identifiable {
    var id: Int?
    let description: String
    var quantity: Int
    let unitCost: Decimal?
    var unitPrice: Decimal
    var totalPrice: Decimal?
    var lineKind: String? = nil
    var inventoryId: Int? = nil
    var deviceId: Int? = nil
    var warrantyMonths: Int? = nil
    var warrantyProvider: String? = nil
    var unitFx: FxPrice? = nil
    var costFx: FxPrice? = nil
}

struct ProposalItemDraft: Identifiable {
    var kind:String?,sourceId:Int?,months:Int?,provider:String?
    let id: UUID
    let proposalItemId: Int?
    var description: String
    var quantity: Int
    let unitCost: Decimal?
    var unitPrice: Decimal
    var unitFx: FxPrice?

    var totalPrice: Decimal {
        Decimal(quantity) * unitPrice
    }

    static func tax(on subtotal: Decimal, rate: Decimal) -> Decimal {
        var amount = subtotal * rate / 100
        var result = Decimal.zero
        NSDecimalRound(&result, &amount, 2, .plain)
        return result
    }

    init(
        id: UUID = UUID(),
        proposalItemId: Int?,
        description: String,
        quantity: Int,
        unitCost: Decimal?,
        unitPrice: Decimal, kind:String?=nil,sourceId:Int?=nil,months:Int?=nil,provider:String?=nil,unitFx:FxPrice?=nil
    ) {
        self.kind=kind;self.sourceId=sourceId;self.months=months;self.provider=provider
        self.id = id
        self.proposalItemId = proposalItemId
        self.description = description
        self.quantity = quantity
        self.unitCost = unitCost
        self.unitPrice = unitPrice
        self.unitFx = unitFx
    }

    init(_ item: ProposalItemDTO) {
        self.init(
            proposalItemId: item.id,
            description: item.description,
            quantity: item.quantity,
            unitCost: item.unitCost,
            unitPrice: item.unitPrice,kind:item.lineKind,sourceId:item.deviceId ?? item.inventoryId,months:item.warrantyMonths,provider:item.warrantyProvider,unitFx:item.unitFx
        )
    }

    var dto: ProposalItemDTO {
        ProposalItemDTO(
            id: proposalItemId,
            description: description,
            quantity: quantity,
            unitCost: unitCost,
            unitPrice: unitPrice,
            totalPrice: totalPrice,lineKind:kind,inventoryId:kind=="PART" || kind==nil ? sourceId:nil,deviceId:kind=="DEVICE" ? sourceId:nil,warrantyMonths:months,warrantyProvider:provider,unitFx:unitFx
        )
    }
}
