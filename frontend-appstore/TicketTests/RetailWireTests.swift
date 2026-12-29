import Foundation
import XCTest
@testable import PusulaTickets

final class RetailWireTests:XCTestCase {
    func testExactCentsThroughConversionEncodingAndTax() throws {
        var price = PriceDraft()
        price.currency = "USD"
        price.amount = "0,01"
        price.rate = "7"
        let fx = try XCTUnwrap(price.price)
        let line = ProposalItemDraft(proposalItemId: nil, description: "Test", quantity: 3,
            unitCost: nil, unitPrice: fx.lira, kind: "DEVICE", sourceId: 42, unitFx: fx)
        let saved = try JSONEncoder().encode(line.dto)
        // Assert the actual HTTP body, not an NSNumber/Double reformat of the parsed JSON.
        let wire = String(decoding: saved, as: UTF8.self)
        XCTAssertNotNil(wire.range(of: #""unitPrice":0\.07[,}]"#, options: .regularExpression), wire)
        XCTAssertNotNil(wire.range(of: #""totalPrice":0\.21[,}]"#, options: .regularExpression), wire)
        let decoded = try JSONDecoder().decode(ProposalItemDTO.self, from: saved)
        XCTAssertEqual(decoded.unitPrice, Decimal(string: "0.07")!)
        XCTAssertEqual(decoded.totalPrice, Decimal(string: "0.21"))
        XCTAssertEqual(ProposalItemDraft.tax(on: 0.25, rate: 18), 0.05)
    }

    func testProposalRateSurvivesEditingAndExplicitLiraOverride() throws {
        let wire = #"{"id":19,"deviceId":8,"lineKind":"DEVICE","description":"Klima","quantity":1,"unitPrice":36669.81,"unitFx":{"currency":"EUR","amount":870.5,"rate":42.125}}"#
        let row = try JSONDecoder().decode(ProposalItemDTO.self, from: Data(wire.utf8))
        var draft = ProposalItemDraft(row)
        draft.quantity = 2
        let saved = try JSONEncoder().encode(draft.dto)
        let edited = try JSONDecoder().decode(ProposalItemDTO.self, from: saved)
        XCTAssertEqual(edited.id, 19)
        XCTAssertEqual(edited.deviceId, 8)
        XCTAssertEqual(edited.unitFx, row.unitFx)
        XCTAssertEqual(edited.totalPrice, 73339.62)
        XCTAssertNil(edited.costFx)
        draft.unitFx = PriceDraft(lira: 700).price
        draft.unitPrice = 700
        XCTAssertEqual(draft.dto.unitFx?.currency, "TRY")
        XCTAssertEqual(draft.dto.totalPrice, 1400)
        let legacy = #"{"description":"Eski cihaz","quantity":1,"unitPrice":10}"#
        let old = try JSONDecoder().decode(ProposalItemDTO.self, from: Data(legacy.utf8))
        XCTAssertNil(ProposalItemDraft(old).dto.unitFx)
    }

    func testDevicePricesAndCatalogSnapshot() throws {
        let wire = #"{"id":8,"brand":"Demo","model":"Klima","buyingPrice":23475,"sellingPrice":36669.81,"buyingFx":{"currency":"USD","amount":600,"rate":39.125},"sellingFx":{"currency":"EUR","amount":870.50,"rate":42.125}}"#
        let device = try JSONDecoder().decode(QuoteDevice.self, from: Data(wire.utf8))
        let buy = try XCTUnwrap(PriceDraft(fx: device.buyingFx, lira: device.buyingPrice).price)
        var draft = PriceDraft(fx: device.sellingFx, lira: device.sellingPrice)
        let sell = try XCTUnwrap(draft.price)
        XCTAssertEqual(buy.lira, 23475)
        XCTAssertEqual(sell.lira, Decimal(string: "36669.81"))
        XCTAssertEqual(sell.display(quantity: 2), "1.741,00 EUR")
        let body = try JSONEncoder().encode(DevicePriceChange(buyingFx: buy, sellingFx: sell))
        let payload = try XCTUnwrap(JSONSerialization.jsonObject(with: body) as? [String:Any])
        XCTAssertEqual(Set(payload.keys), ["buyingFx","sellingFx"])
        draft.rate = "1,005"; draft.amount = "1"
        XCTAssertEqual(draft.price?.lira, Decimal(string:"1.01"))
        for bad in ["", "0", "-1", "0.0000001", "1e3", "1,2,3", "0.000001"] {
            draft.rate = bad
            XCTAssertNil(draft.price)
        }
        draft.currency = "TRY"
        XCTAssertEqual(draft.price?.lira, 1)
        XCTAssertEqual(PriceDraft(lira: 120).price?.currency, "TRY")
    }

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
