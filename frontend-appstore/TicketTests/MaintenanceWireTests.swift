import XCTest
@testable import PusulaTickets

final class MaintenanceWireTests: XCTestCase {
    func testManualPlanDoesNotReferenceOrModifyAServiceTicket() throws {
        let p=ManualMaintenance(customerId:3,equipmentId:nil,label:"Salon",date:"2027-05-19",leadDays:0)
        let json=try XCTUnwrap(JSONSerialization.jsonObject(with:JSONEncoder().encode(p)) as? [String:Any])
        XCTAssertEqual(Set(json.keys),["customerId","label","date","leadDays"])
        XCTAssertEqual(json["leadDays"] as? Int,0)
    }
    func testPostponingNeverIncludesAppointmentAndRequiresOriginalCycle() throws {
        let change = OfficeChange(revision: 3, sourceTicketId: 50, date: "2027-02-01", appointment: nil)
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(change)) as? [String:Any])
        XCTAssertEqual(json["sourceTicketId"] as? Int, 50)
        XCTAssertEqual(json["revision"] as? Int, 3)
        XCTAssertNil(json["appointment"])
    }
    func testExistingDeviceIsNotSentAsNewDevice() throws {
        let d = UnitPlan(jobType:"MAINTENANCE",equipmentId:10,newEquipmentLabel:nil,nextMaintenanceDate:"2027-09-01",maintenanceLeadDays:0)
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with:JSONEncoder().encode(d)) as? [String:Any])
        XCTAssertNil(json["newEquipmentLabel"]);XCTAssertEqual(json["equipmentId"] as? Int,10)
        XCTAssertEqual(json["maintenanceLeadDays"] as? Int,0)
    }
}
