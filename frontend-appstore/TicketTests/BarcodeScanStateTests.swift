import Foundation
import XCTest
@testable import PusulaTickets

final class BarcodeScanStateTests: XCTestCase {
    func testMultipleCodesInOneFrameAreNotChosenArbitrarily() throws {
        XCTAssertThrowsError(try BarcodeLookupPolicy.singleCode(from: ["123", "456"]))
        XCTAssertThrowsError(try BarcodeLookupPolicy.singleCode(from: []))
        XCTAssertEqual(try BarcodeLookupPolicy.singleCode(from: ["123", "123", " 123 "]), "123")
    }
    func testRepeatedAndDifferentCodesCannotStartConcurrentLookups() {
        var state = BarcodeScanState()
        let first = state.begin()!
        XCTAssertNil(state.begin())
        XCTAssertTrue(state.complete(first))
        XCTAssertNil(state.begin()) // Result / price confirmation freezes the selected product.
        XCTAssertTrue(state.claimSubmission())
        XCTAssertFalse(state.claimSubmission())
        XCTAssertNil(state.begin())
    }

    func testFailureRequiresAnExplicitRescanAndRejectsLateCompletions() {
        var state = BarcodeScanState()
        let first = state.begin()!
        XCTAssertTrue(state.fail(first))
        XCTAssertNil(state.begin())
        state.rescan()
        let second = state.begin()!
        XCTAssertFalse(state.complete(first))
        XCTAssertFalse(state.fail(first))
        XCTAssertTrue(state.complete(second))
    }

    func testDismissalRejectsPendingResultsAndDoesNotSubmit() {
        var state = BarcodeScanState()
        let first = state.begin()!
        state.invalidate()
        XCTAssertFalse(state.complete(first))
        XCTAssertFalse(state.fail(first))
        XCTAssertNil(state.begin())
        XCTAssertFalse(state.claimSubmission())
        state.activate()
        XCTAssertNotNil(state.begin())
    }

    func testOnlyACompletedProductCanBeSubmitted() {
        var state = BarcodeScanState()
        XCTAssertFalse(state.claimSubmission())
        let request = state.begin()!
        XCTAssertFalse(state.claimSubmission())
        state.fail(request)
        XCTAssertFalse(state.claimSubmission())
    }

    func testQRAndReservedCharactersAreSingleQueryValuesNotPaths() throws {
        for code in ["8691234567890", "https://example.com/products/1?a=b&c=+5#top",
                     "part/+?%&#=", "Ürün İstanbul 01", "../etc/passwd"] {
            let path = try BarcodeLookupPolicy.lookupPath(for: code)
            let components = URLComponents(string: "https://example.invalid" + path)!
            XCTAssertEqual(components.path, "/api/inventory/barcode")
            XCTAssertEqual(components.queryItems?.count, 1)
            XCTAssertEqual(components.queryItems?.first?.value, code)
            XCTAssertFalse(components.percentEncodedQuery!.contains("+"))
        }
    }

    func testWhitespaceAndInvalidContent() throws {
        XCTAssertEqual(try BarcodeLookupPolicy.normalizedCode("  00123\n"), "00123")
        for code in ["", " \n", "123\u{0}456", "123\n456", String(repeating: "a", count: 256)] {
            XCTAssertThrowsError(try BarcodeLookupPolicy.lookupPath(for: code))
        }
        XCTAssertNoThrow(try BarcodeLookupPolicy.lookupPath(for: String(repeating: "a", count: 255)))
    }

    func testZeroOrInvalidStockNeverProducesAnAddableQuantity() {
        for stock in [0.0, -1, .nan, .infinity] {
            XCTAssertEqual(BarcodeLookupPolicy.initialQuantity(stock: stock, fractional: false), 0)
            XCTAssertFalse(BarcodeLookupPolicy.canAdd(quantity: 1, stock: stock, price: 10, fractional: false))
        }
        XCTAssertEqual(BarcodeLookupPolicy.initialQuantity(stock: 5, fractional: false), 1)
        XCTAssertEqual(BarcodeLookupPolicy.initialQuantity(stock: 0.5, fractional: false), 0)
        XCTAssertEqual(BarcodeLookupPolicy.initialQuantity(stock: 0.5, fractional: true), 0.001)
        XCTAssertFalse(BarcodeLookupPolicy.canAdd(quantity: 1.5, stock: 5, price: 10, fractional: false))
        XCTAssertTrue(BarcodeLookupPolicy.canAdd(quantity: 1.5, stock: 5, price: 10, fractional: true))
        XCTAssertFalse(BarcodeLookupPolicy.canAdd(quantity: 6, stock: 5, price: 10, fractional: false))
        XCTAssertFalse(BarcodeLookupPolicy.canAdd(quantity: .nan, stock: 5, price: 10, fractional: false))
        XCTAssertFalse(BarcodeLookupPolicy.canAdd(quantity: 1, stock: 5, price: nil, fractional: false))
    }
}
