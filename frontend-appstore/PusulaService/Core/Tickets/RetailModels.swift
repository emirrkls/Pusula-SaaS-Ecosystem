import Foundation

struct StoreProduct: Decodable, Identifiable {
    let kind:String, id:Int, label:String, price:Decimal, stock:Decimal
    var sellingFx: FxPrice? = nil
    var priceLabel: String {
        (sellingFx.map { $0.display() + " / " } ?? "") + price.formatted(.currency(code: "TRY"))
    }
    func matches(_ type:String,_ query:String)->Bool {
        let q=query.trimmingCharacters(in:.whitespacesAndNewlines)
        // First case-map dotted İ in Turkish. Stripping accents first can turn it into dotless ı.
        func searchKey(_ value:String)->String {
            value.lowercased(with:Locale(identifier:"tr_TR")).replacingOccurrences(of:"ı",with:"i")
                .folding(options:.diacriticInsensitive,locale:Locale(identifier:"tr_TR"))
        }
        return kind==type && (q.isEmpty || searchKey(label).contains(searchKey(q)))
    }
    var choice:String { "\(kind):\(id)" }
}
struct CartLine:Codable {
    let kind:String, productId:Int, quantity:Decimal, expectedUnitPrice:Decimal, serial:String, months:Int, provider:String?
    var negotiatedPrice:Decimal? = nil
    var unitPrice:Decimal { negotiatedPrice ?? expectedUnitPrice }
}
struct RetailOrder:Encodable {let customerId:Int, payment:String, install:Bool, lines:[CartLine]; var saleDate:String? = nil}
struct SaleClaim:Decodable {let ticketId:Int}
struct SoldLine:Decodable { let warrantyActive:Bool, label:String, quantity:Decimal, serial:String?, warrantyEnd:String?, provider:String? }
struct SaleReceipt:Decodable, Identifiable {
    let id:Int, requestKey:UUID, total:Decimal, saleDate:String, installationTicketId:Int?, lines:[SoldLine]
}

enum RetailInput {
    static func cartIssue(product:StoreProduct,quantity:Decimal,serial:String,lines:[CartLine])->String? {
        if product.kind=="DEVICE" && quantity != Decimal(NSDecimalNumber(decimal:quantity).intValue){return "Cihaz adedi tam sayı olmalıdır."}
        let used=lines.filter{$0.kind==product.kind && $0.productId==product.id}.reduce(Decimal.zero){$0+$1.quantity}
        if quantity+used>product.stock {return "Sepetteki toplam miktar mevcut stoğu aşıyor."}
        let s=serial.trimmingCharacters(in:.whitespacesAndNewlines)
        if !s.isEmpty && (quantity != 1 || s.count>128 || lines.contains(where:{$0.serial.trimmingCharacters(in:.whitespacesAndNewlines).caseInsensitiveCompare(s) == .orderedSame})){
            return "Her seri numarasını ayrı, tek adetlik bir satırda girin."
        }
        return nil
    }
    static func unitPrice(_ raw:String)->Decimal? {
        let text=raw.trimmingCharacters(in:.whitespacesAndNewlines).replacingOccurrences(of:",",with:".")
        guard text.range(of:#"^[0-9]{1,12}(?:\.[0-9]{1,2})?$"#,options:.regularExpression) != nil else {return nil}
        return Decimal(string:text,locale:Locale(identifier:"en_US_POSIX"))
    }
    static var businessCalendar:Calendar {
        var calendar=Calendar(identifier:.gregorian);calendar.timeZone=TimeZone(identifier:"Europe/Istanbul")!;return calendar
    }
    static func businessDate(_ date:Date)->String {
        let c=businessCalendar.dateComponents([.year,.month,.day],from:date)
        return String(format:"%04d-%02d-%02d",c.year!,c.month!,c.day!)
    }
    static func quantity(_ raw:String)->Decimal? {
        let text=raw.trimmingCharacters(in:.whitespacesAndNewlines).replacingOccurrences(of:",", with:".")
        guard text.range(of:#"^[0-9]+(?:\.[0-9]{1,3})?$"#,options:.regularExpression) != nil,
              let value=Decimal(string:text,locale:Locale(identifier:"en_US_POSIX")),value>0,value<=1000000 else{return nil};return value
    }
}
