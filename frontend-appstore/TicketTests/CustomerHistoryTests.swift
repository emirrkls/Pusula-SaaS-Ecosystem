import Foundation
import XCTest
@testable import PusulaTickets

final class CustomerHistoryTests: XCTestCase {
    private func entry(_ equipment: Int?, scheduled: String?, created: String? = nil) -> CustomerHistoryEntry {
        CustomerHistoryEntry(id: 2112, equipmentID: equipment, scheduled: scheduled, created: created,
                             summary: "İç ünite soğutmuyor", technician: "Ömer Yıldız", status: "Tamamlandı")
    }

    func testAllSearchTermsAndEquipmentMustMatch() {
        var filter = CustomerHistoryFilter(search: "  yildiz  IC  #2112  SOĞUTMUYOR tamamlandi ", device: .device(7))
        let match = filter.matches()
        XCTAssertTrue(match(entry(7, scheduled: nil)))
        XCTAssertFalse(match(entry(8, scheduled: nil)))
        XCTAssertFalse(match(entry(nil, scheduled: nil)))
        filter.device = .unlinked
        XCTAssertTrue(filter.matches()(entry(nil, scheduled: nil)))
        filter.search += " atandı"
        XCTAssertFalse(filter.matches()(entry(nil, scheduled: nil)))
    }

    func testDayBoundariesPreferScheduledDateAndUseIstanbul() throws {
        let day = try XCTUnwrap(BusinessDateParser.parse("2026-12-31"))
        var filter = CustomerHistoryFilter(start: day, end: day)
        XCTAssertTrue(filter.matches()(entry(1, scheduled: nil, created: "2026-12-31T23:59:59")))
        XCTAssertTrue(filter.matches()(entry(1, scheduled: "2026-12-30T21:00:00Z")))
        XCTAssertFalse(filter.matches()(entry(1, scheduled: "2026-12-31T21:00:00Z", created: "2026-12-31")))
        XCTAssertFalse(filter.matches()(entry(nil, scheduled: nil)))
        filter.start = nil
        XCTAssertTrue(filter.matches()(entry(1, scheduled: "2020-02-29")))
        filter.start = BusinessDateParser.parse("2027-01-01")
        XCTAssertFalse(filter.validRange)
        XCTAssertFalse(filter.matches()(entry(1, scheduled: "2026-12-31")))
        filter.end = nil
        XCTAssertTrue(filter.matches()(entry(1, scheduled: "2027-01-01")))
    }

    func testRollingDatesIncludeTodayAndPreserveDeviceAndQuery() throws {
        let now = try XCTUnwrap(BusinessDateParser.parse("2027-01-02T22:00:00Z"))
        var filter = CustomerHistoryFilter(search: "klima", device: .device(42))
        filter.apply(.week, now: now)
        XCTAssertEqual(filter.start, BusinessDateParser.parse("2026-12-28"))
        XCTAssertEqual(filter.end, BusinessDateParser.parse("2027-01-03"))
        filter.apply(.month, now: now)
        XCTAssertEqual(filter.start, BusinessDateParser.parse("2026-12-05"))
        filter.apply(.year, now: now)
        XCTAssertEqual(filter.start, BusinessDateParser.parse("2027-01-01"))
        XCTAssertEqual(filter.end, BusinessDateParser.parse("2027-12-31"))
        XCTAssertEqual(filter.device, .device(42))
        XCTAssertEqual(filter.search, "klima")
    }

    func testDeviceIdentityAndOfficeRemindersAreIndependentOfTicketHistory() {
        func unit(_ id: Int, _ status: String, customer: Int = 1, appointment: Int? = nil) -> UnitRow {
            UnitRow(id: id, revision: 1, customerId: customer, customerName: nil, customerPhone: nil,
                    label: "Salon", dueDate: "2027-01-25", notifyOn: "2027-01-18",
                    sourceTicketId: nil, bookedTicketId: appointment, status: status)
        }
        let units = [unit(9, "UPCOMING"), unit(7, "OVERDUE"), unit(12, "PLANNED", customer: 2)]
        let devices = CustomerDevice.catalog(customerID: 1, units: units, ticketIDs: [7, 5, 5])
        XCTAssertEqual(Set(devices.map(\.label)), ["Salon · #7", "Salon · #9", "Cihaz #5"])
        XCTAssertEqual(units.filter(\.needsOfficeCall).count, 2)
        XCTAssertFalse(unit(9, "UPCOMING", appointment: 35).needsOfficeCall)
        XCTAssertFalse(unit(9, "BOOKED").needsOfficeCall)
    }

    func testNewServiceAttachesOnlyTheSelectedDevice() throws {
        var ticket = CreateTicketRequest(customerId: 77, description: "Onarım")
        func fields(_ request: CreateTicketRequest) throws -> [String: Any] {
            try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(request)) as? [String: Any])
        }
        XCTAssertNil(try fields(ticket)["equipmentId"])
        ticket.jobType = "REPAIR"
        ticket.equipmentId = 12
        let wire = try fields(ticket)
        XCTAssertEqual(wire["customerId"] as? Int, 77)
        XCTAssertEqual(wire["equipmentId"] as? Int, 12)
        XCTAssertEqual(wire["jobType"] as? String, "REPAIR")
        XCTAssertEqual(wire["status"] as? String, "PENDING")
    }
}
