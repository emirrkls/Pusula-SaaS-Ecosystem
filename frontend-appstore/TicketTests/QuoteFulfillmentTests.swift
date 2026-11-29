import Foundation
import XCTest
@testable import PusulaTickets

final class QuoteFulfillmentTests: XCTestCase {
    func testPendingLineHasNoActiveWarrantyOrUsage() throws {
        let json = #"{"key":42,"kind":"DEVICE","description":"Pompa","planned":2,"covered":false,"warrantyMonths":12,"amount":0}"#
        let line = try JSONDecoder().decode(TicketQuoteLine.self, from: Data(json.utf8))
        XCTAssertEqual(line.id,42);XCTAssertNil(line.used);XCTAssertNil(line.endDate)
    }
    func testManualAndManufacturerWarrantiesAreDistinct() throws {
        let json = #"{"key":2,"kind":"DEVICE","description":"Cihaz","planned":2,"used":1,"serials":"S1","covered":false,"warrantyMonths":24,"provider":"MANUFACTURER","startDate":"2024-02-29","endDate":"2026-02-28","amount":120.25}"#
        let line=try JSONDecoder().decode(TicketQuoteLine.self,from:Data(json.utf8))
        XCTAssertEqual(line.amount,Decimal(string:"120.25"));XCTAssertTrue(line.warrantyLabel.contains("Üretici"));XCTAssertEqual(line.serials,"S1")
        let body=try JSONSerialization.jsonObject(with:JSONEncoder().encode(LineUseRequest(used:0,serials:"",covered:false))) as? [String:Any]
        XCTAssertEqual(body?["used"] as? Int,0)
    }
}
