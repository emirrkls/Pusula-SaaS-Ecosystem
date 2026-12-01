import Foundation

struct CustomerWarrantyCard:Codable,Identifiable,Sendable {let ref:String,description:String,kind:String,serial:String,provider:String,startDate:String,endDate:String,location:String?,active:Bool;var id:String{ref}}

struct TicketQuoteLine: Codable, Identifiable, Sendable {
    var id: Int { key }
    let key: Int, kind: String, description: String, planned: Int, used: Int?, serials: String?, covered: Bool, warrantyMonths: Int
    let provider: String?, startDate: String?, endDate: String?, amount: Decimal
    var warrantyLabel: String { "\(provider == "MANUFACTURER" ? "Üretici" : "Servis") · \(startDate ?? "") → \(endDate ?? "")" }
}
struct LineUseRequest: Encodable { let used: Int; let serials: String; let covered: Bool }
struct RecordedWarranty:Codable,Identifiable,Sendable {let key:String, kind:String,description:String,serial:String,provider:String,startDate:String,endDate:String;let months:Int;var id:String{key}}
struct WarrantyRequest:Encodable {let kind:String,description:String,serial:String,provider:String,months:Int; var usedPartId:Int? = nil}
