import Foundation

struct TrackedWarranty:Decodable, Identifiable {
    let id:String, source:String, sourceId:Int, kind:String, label:String, months:Int, defaultTerm:Bool
    let serial:String?, provider:String?, start:String?, end:String?, status:String
    var statusLabel:String { switch status {
    case "ACTIVE": return "Aktif"; case "EXPIRING": return "30 gün içinde bitiyor"; case "EXPIRED": return "Süresi doldu"; case "PENDING": return "Henüz başlamadı"; default: return "Tarih belirsiz" } }
    var reference:String { (source=="SALE" ? "Satış #" : "Servis fişi #")+String(sourceId) }
    var typeLabel:String { kind=="DEVICE" ? "Cihaz" : kind=="LABOR" ? "İşçilik" : "Parça" }
    func matches(_ text:String,status filter:String)->Bool {
        (filter.isEmpty || status==filter) && (text.isEmpty || [label,serial ?? "",reference,typeLabel].contains { $0.localizedCaseInsensitiveContains(text) })
    }
}
