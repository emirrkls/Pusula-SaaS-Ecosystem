import XCTest
@testable import PusulaBilling

final class SubscriptionProductCatalogTests: XCTestCase {
    func testTrialIsExplicitAndCompanyAdminOnly() throws {
        let t = try JSONDecoder().decode(PatronTrialInfo.self, from: Data(#"{"state":"ELIGIBLE"}"#.utf8))
        XCTAssertTrue(t.canStart(role: "COMPANY_ADMIN", plan: "CIRAK", readOnly: false, guide: false))
        XCTAssertFalse(t.canStart(role: "TECHNICIAN", plan: "CIRAK", readOnly: false, guide: false))
        XCTAssertFalse(t.canStart(role: "COMPANY_ADMIN", plan: "PATRON", readOnly: false, guide: false))
        XCTAssertFalse(t.canStart(role: "COMPANY_ADMIN", plan: "CIRAK", readOnly: true, guide: false))
        XCTAssertFalse(t.canStart(role: "COMPANY_ADMIN", plan: "CIRAK", readOnly: false, guide: true))
        XCTAssertEqual([0,1,2,3,4,7].filter { PatronTrialInfo.shouldWarn($0) }, [1,2,3])
        XCTAssertFalse(PatronTrialInfo.shouldWarn(nil))
    }

    func testIdentifiersMatchTheFourAppStoreConnectSubscriptions() {
        XCTAssertEqual(SubscriptionProductCatalog.identifiers, [
            "com.pusula.usta", "com.pusula.usta.yearly",
            "com.pusula.patron", "com.pusula.patron.yearly"
        ])
    }

    func testEmptyResponseIsUnavailableNotSuccessful() {
        XCTAssertEqual(SubscriptionProductCatalog.availability(returnedIDs: []), .empty)
    }

    func testUnknownProductsDoNotMakeTheCatalogAvailable() {
        XCTAssertEqual(SubscriptionProductCatalog.availability(returnedIDs: ["com.other.product"]), .empty)
    }

    func testMonthlyOnlyResponseReportsBothYearlyProducts() {
        XCTAssertEqual(
            SubscriptionProductCatalog.availability(returnedIDs: [
                SubscriptionProductCatalog.ustaMonthly, SubscriptionProductCatalog.patronMonthly
            ]),
            .partial(missing: ["com.pusula.patron.yearly", "com.pusula.usta.yearly"])
        )
    }

    func testSingleProductDoesNotHideMissingPlans() {
        XCTAssertEqual(
            SubscriptionProductCatalog.availability(returnedIDs: [SubscriptionProductCatalog.ustaMonthly]),
            .partial(missing: ["com.pusula.patron", "com.pusula.patron.yearly", "com.pusula.usta.yearly"])
        )
    }

    func testCompleteResponseIncludingUnknownExtrasIsComplete() {
        XCTAssertEqual(
            SubscriptionProductCatalog.availability(
                returnedIDs: SubscriptionProductCatalog.identifiers.union(["com.other.product"])
            ), .complete
        )
    }
}
