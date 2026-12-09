import Foundation

struct UnitRow: Decodable, Identifiable {
    let id,revision,customerId:Int
    let customerName,customerPhone:String?
    let label:String
    let dueDate,notifyOn:String?
    let sourceTicketId,bookedTicketId:Int?
    let status:String
}
struct UnitResult:Decodable {let id:Int}
struct UnitPlan:Encodable { let jobType:String;let equipmentId:Int?;let newEquipmentLabel:String?;let nextMaintenanceDate:String?;let maintenanceLeadDays:Int? }
struct ManualMaintenance:Encodable {let customerId:Int;let equipmentId:Int?;let label:String?;let date:String;let leadDays:Int}
struct OfficeChange:Encodable {let revision:Int;let sourceTicketId:Int?;let date:String?;let appointment:String?}
