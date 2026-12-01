import Foundation

struct StoreProduct: Decodable, Identifiable {
    let kind:String, id:Int, label:String, price:Decimal, stock:Decimal
    var choice:String { "\(kind):\(id)" }
}
struct CartLine:Codable {
    let kind:String, productId:Int, quantity:Decimal, expectedUnitPrice:Decimal, serial:String, months:Int, provider:String?
}
struct RetailOrder:Encodable {let customerId:Int, payment:String, install:Bool, lines:[CartLine]}
struct SaleClaim:Decodable {let ticketId:Int}
struct SoldLine:Decodable { let warrantyActive:Bool, label:String, quantity:Decimal, serial:String?, warrantyEnd:String?, provider:String? }
struct SaleReceipt:Decodable, Identifiable {
    let id:Int, requestKey:UUID, total:Decimal, saleDate:String, installationTicketId:Int?, lines:[SoldLine]
}

enum RetailInput {
    static func quantity(_ raw:String)->Decimal? {
        let text=raw.trimmingCharacters(in:.whitespacesAndNewlines).replacingOccurrences(of:",", with:".")
        guard text.range(of:#"^[0-9]+(?:\.[0-9]{1,3})?$"#,options:.regularExpression) != nil,
              let value=Decimal(string:text,locale:Locale(identifier:"en_US_POSIX")),value>0,value<=1000000 else{return nil};return value
    }
}
