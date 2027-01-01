import XCTest
@testable import PusulaSharing

final class CustomerHistoryPDFLayoutTests: XCTestCase {
    func testReportColumnsContainOnlyThePublicCustomerCopy() {
        let row = CustomerHistoryPDFRow(date: "31.12.2026", id: 23, description: "İç ünite soğutmuyor",
                                        device: "  ", status: "İşlemde", technician: "Gökçe Yıldız")
        XCTAssertEqual(row.columns, ["31.12.2026", "#23", "—", "İç ünite soğutmuyor", "İşlemde", "Gökçe Yıldız"])
    }

    func testRowsStayTogetherAndLongDescriptionsKeepEveryLine() {
        typealias Layout = CustomerHistoryPDFLayout
        var layout = Layout()
        let first = layout.place(lineCount: Layout.maximumLines - 1)
        XCTAssertEqual(first.count, 1)
        XCTAssertTrue(first[0].startsPage)
        XCTAssertEqual(first[0].y, Layout.top)
        let next = layout.place(lineCount: 2)
        XCTAssertEqual(next.count, 1)
        XCTAssertTrue(next[0].startsPage)
        XCTAssertFalse(layout.place(lineCount: 1)[0].startsPage)
        let long = layout.place(lineCount: 148)
        XCTAssertEqual(long.flatMap { Array($0.lines) }, Array(0..<148))
        XCTAssertTrue(long.allSatisfy { $0.startsPage && $0.y == Layout.top && $0.y + $0.height <= Layout.bottom })
    }
}
