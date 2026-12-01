import Foundation
import XCTest
@testable import PusulaTickets

final class RetailWireTests:XCTestCase {
    func testFractionalPartUsesDecimalAndNoInstallationByDefault() throws {
        XCTAssertEqual(RetailInput.quantity("0,125"),Decimal(string:"0.125"))
        XCTAssertNil(RetailInput.quantity("2adet")); XCTAssertNil(RetailInput.quantity("-1"))
        let line=CartLine(kind:"PART",productId:9,quantity:Decimal(string:"0.125")!,expectedUnitPrice:80,serial:"",months:6,provider:"SERVICE")
        let order=RetailOrder(customerId:4,payment:"CASH",install:false,lines:[line])
        let wire=try XCTUnwrap(JSONSerialization.jsonObject(with:JSONEncoder().encode(order)) as? [String:Any])
        XCTAssertEqual(wire["install"] as? Bool,false)
        let row=try XCTUnwrap((wire["lines"] as? [[String:Any]])?.first)
        XCTAssertEqual(row["productId"] as? Int,9);XCTAssertEqual(row["expectedUnitPrice"] as? Int,80)
    }
    func testReceiptReconciliationDoesNotRequireAnInstallationTicket() throws {
        let json=#"{"id":2,"requestKey":"01234567-89ab-4cde-8001-0123456789ab","saleDate":"2026-12-01","total":30.50,"installationTicketId":null,"lines":[{"label":"Filtre","quantity":1,"serial":"","warrantyEnd":"2027-06-01","provider":"SERVICE","warrantyActive":true}]}"#
        let receipt=try JSONDecoder().decode(SaleReceipt.self,from:Data(json.utf8))
        XCTAssertNil(receipt.installationTicketId);XCTAssertEqual(receipt.total,Decimal(string:"30.50"));XCTAssertTrue(receipt.lines[0].warrantyActive)
    }
}
