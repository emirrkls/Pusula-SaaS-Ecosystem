import Foundation
import XCTest
@testable import PusulaTickets

final class RetailWireTests:XCTestCase {
    func testCatalogFiltersTypeBeforeMatchingName(){let p=StoreProduct(kind:"PART",id:1,label:"İç ünite",price:1,stock:1)
        XCTAssertTrue(p.matches("PART"," iç "));XCTAssertFalse(p.matches("DEVICE","iç"));XCTAssertFalse(p.matches("PART","pompa"))}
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
    func testNegotiationDoesNotReplaceCatalogSnapshotAndUsesBusinessDate() throws {
        let when=try XCTUnwrap(ISO8601DateFormatter().date(from:"2026-12-04T22:15:00Z"))
        XCTAssertEqual(RetailInput.businessDate(when),"2026-12-05")
        XCTAssertNil(RetailInput.unitPrice("12,345"));XCTAssertNil(RetailInput.unitPrice("-1"))
        let line=CartLine(kind:"DEVICE",productId:8,quantity:1,expectedUnitPrice:100,serial:"ABC",months:12,provider:"SERVICE",negotiatedPrice:RetailInput.unitPrice("75,25"))
        let order=RetailOrder(customerId:1,payment:"CASH",install:true,lines:[line],saleDate:"2026-12-05")
        let body=try XCTUnwrap(JSONSerialization.jsonObject(with:JSONEncoder().encode(order)) as? [String:Any])
        let row=try XCTUnwrap((body["lines"] as? [[String:Any]])?.first)
        XCTAssertEqual(row["expectedUnitPrice"] as? Int,100);XCTAssertEqual(row["negotiatedPrice"] as? Double,75.25)
        XCTAssertEqual(body["saleDate"] as? String,"2026-12-05");XCTAssertEqual(line.unitPrice,RetailInput.unitPrice("75.25"))
        let product=StoreProduct(kind:"DEVICE",id:8,label:"Kombi",price:100,stock:2)
        XCTAssertNotNil(RetailInput.cartIssue(product:product,quantity:2,serial:"",lines:[line]))
        XCTAssertNotNil(RetailInput.cartIssue(product:product,quantity:1,serial:"abc",lines:[line]))
        XCTAssertNotNil(RetailInput.cartIssue(product:product,quantity:Decimal(string:"0.5")!,serial:"",lines:[]))
        XCTAssertNil(RetailInput.cartIssue(product:product,quantity:1,serial:"XYZ",lines:[line]))
    }
    func testTrackingDistinguishesDefaultFilterAndSource() throws {
        let json=#"{"id":"TICKET-4-P-5","source":"TICKET","sourceId":4,"kind":"PART","label":"Sensör","months":6,"defaultTerm":true,"status":"EXPIRING"}"#
        let w=try JSONDecoder().decode(TrackedWarranty.self,from:Data(json.utf8))
        XCTAssertEqual(w.months,6);XCTAssertTrue(w.defaultTerm);XCTAssertEqual(w.reference,"Servis fişi #4")
        XCTAssertTrue(w.matches("sensör",status:"EXPIRING"));XCTAssertFalse(w.matches("",status:"EXPIRED"))
    }
    func testReceiptReconciliationDoesNotRequireAnInstallationTicket() throws {
        let json=#"{"id":2,"requestKey":"01234567-89ab-4cde-8001-0123456789ab","saleDate":"2026-12-01","total":30.50,"installationTicketId":null,"lines":[{"label":"Filtre","quantity":1,"serial":"","warrantyEnd":"2027-06-01","provider":"SERVICE","warrantyActive":true}]}"#
        let receipt=try JSONDecoder().decode(SaleReceipt.self,from:Data(json.utf8))
        XCTAssertNil(receipt.installationTicketId);XCTAssertEqual(receipt.total,Decimal(string:"30.50"));XCTAssertTrue(receipt.lines[0].warrantyActive)
    }
}
