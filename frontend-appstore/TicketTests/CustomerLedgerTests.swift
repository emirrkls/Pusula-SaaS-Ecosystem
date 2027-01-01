import Foundation
import XCTest
@testable import PusulaTickets

final class CustomerLedgerTests: XCTestCase {
    func testRawAndListAccountReferencesRejectDifferentCustomersAndCompanies() throws {
        let rows = try JSONDecoder().decode([CustomerLedgerReference].self, from: Data("""
            [
              {"id":10,"companyId":1,"customer":{"id":7},"balance":3.28},
              {"id":10,"companyId":1,"customerId":7,"balance":3.28},
              {"id":10,"companyId":2,"customerId":7},
              {"id":10,"companyId":1,"customerId":7,"customer":{"id":8}},
              {"id":10,"companyId":1,"customerId":null}
            ]
            """.utf8))
        XCTAssertEqual(rows.map { $0.matches(customerID: 7, companyID: 1) }, [true, true, false, false, false])
        XCTAssertFalse(rows[0].matches(customerID: 8, companyID: 1))
    }

    func testOnlyPaymentsCountAsCollectionsAndServerBalanceIsPreserved() throws {
        let ledger = try JSONDecoder().decode(CustomerLedger.self, from: Data("""
            {"accountId":10,"customerId":7,"currentBalance":29.91,"transactions":[
              {"id":6,"type":"ADJUSTMENT","amount":-0.01,"balanceAfter":29.91,"effectiveDate":"2026-12-31"},
              {"id":5,"type":"REVERSAL","amount":-10,"balanceAfter":29.92,"effectiveDate":"2026-12-30"},
              {"id":4,"type":"DISCOUNT","amount":-5,"balanceAfter":39.92,"effectiveDate":"2026-12-29"},
              {"id":3,"type":"PAYMENT","amount":-55.08,"balanceAfter":44.92,"effectiveDate":"2026-12-28"},
              {"id":2,"type":"CHARGE","amount":70.10,"balanceAfter":100,"effectiveDate":"2026-12-27"},
              {"id":1,"type":"CHARGE","amount":29.90,"balanceAfter":29.90,"effectiveDate":"2026-12-26"}
            ]}
            """.utf8))
        let totals = ledger.totals
        XCTAssertTrue(ledger.matches(customerID: 7, accountID: 10))
        XCTAssertFalse(ledger.matches(customerID: 7, accountID: 20))
        XCTAssertFalse(ledger.matches(customerID: 8, accountID: 10))
        XCTAssertEqual(ledger.transactions.map(\.id), [6, 5, 4, 3, 2, 1])
        XCTAssertEqual(totals.charges, 100)
        XCTAssertEqual(totals.payments, Decimal(5508) / 100)
        XCTAssertEqual(totals.discounts, 5)
        XCTAssertEqual(totals.reversals, 10)
        XCTAssertEqual(totals.adjustments, Decimal(-1) / 100)
        XCTAssertEqual(ledger.currentBalance, Decimal(2991) / 100)
    }
}
