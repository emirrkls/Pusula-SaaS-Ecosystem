import Foundation

/// Index only the public fields printed on a customer’s service history.
struct CustomerHistoryEntry: Sendable {
    let id: Int
    let equipmentID: Int?
    let date: Date?
    let technician: String
    let summary: String
    let status: String
    let searchText: String

    init(id: Int, equipmentID: Int?, scheduled: String?, created: String?,
         summary: String?, technician: String?, status: String) {
        self.id = id
        self.equipmentID = equipmentID
        self.date = BusinessDateParser.parse(scheduled) ?? BusinessDateParser.parse(created)
        self.summary = summary ?? "Açıklama bulunmuyor"
        let name = technician?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        self.technician = name.isEmpty ? "Atanmamış" : name
        self.status = status
        self.searchText = Self.normalize(["#\(id)", self.summary, self.technician, status].joined(separator: " "))
    }

    static func normalize(_ text: String) -> String {
        let locale = Locale(identifier: "tr_TR")
        return text.lowercased(with: locale)
            .folding(options: .diacriticInsensitive, locale: locale)
            .replacingOccurrences(of: "ı", with: "i")
    }
}

enum CustomerDeviceScope: Hashable {
    case all, unlinked, device(Int)

    var id: Int? {
        if case let .device(id) = self { return id }
        return nil
    }
}

struct CustomerHistoryFilter: Equatable {
    enum Period: String, CaseIterable {
        case week = "Son 7 gün", month = "Son 30 gün", year = "Bu yıl"
    }

    var search = ""
    var device: CustomerDeviceScope = .all
    var start: Date?
    var end: Date?

    var hasPeriod: Bool { start != nil || end != nil }
    var validRange: Bool {
        guard let start, let end else { return true }
        return BusinessDateParser.startOfDay(start) <= BusinessDateParser.startOfDay(end)
    }

    mutating func apply(_ period: Period, now: Date = Date()) {
        let calendar = BusinessDateParser.calendar
        let today = calendar.startOfDay(for: now)
        switch period {
        case .week, .month:
            start = calendar.date(byAdding: .day, value: period == .week ? -6 : -29, to: today)
            end = today
        case .year:
            let year = calendar.dateInterval(of: .year, for: today)
            start = year?.start
            end = year.flatMap { calendar.date(byAdding: .day, value: -1, to: $0.end) }
        }
    }

    func matches() -> (CustomerHistoryEntry) -> Bool {
        let terms = CustomerHistoryEntry.normalize(search).split(whereSeparator: \.isWhitespace).map(String.init)
        let lower = start.map(BusinessDateParser.startOfDay)
        let upper = end.flatMap { BusinessDateParser.calendar.date(byAdding: .day, value: 1,
                                                                    to: BusinessDateParser.startOfDay($0)) }
        return { row in
            switch device {
            case .all: break
            case .unlinked: if row.equipmentID != nil { return false }
            case .device(let id): if row.equipmentID != id { return false }
            }
            if lower != nil || upper != nil {
                guard let date = row.date else { return false }
                if let lower, date < lower { return false }
                if let upper, date >= upper { return false }
            }
            return terms.allSatisfy { row.searchText.contains($0) }
        }
    }
}

struct CustomerDevice: Identifiable, Equatable {
    let id: Int
    let label: String

    static func catalog(customerID: Int, units: [UnitRow], ticketIDs: [Int]) -> [Self] {
        var labels = [Int: String]()
        for unit in units where unit.customerId == customerID {
            let name = unit.label.trimmingCharacters(in: .whitespacesAndNewlines)
            labels[unit.id] = name.isEmpty ? "Cihaz #\(unit.id)" : name
        }
        for id in ticketIDs where labels[id] == nil { labels[id] = "Cihaz #\(id)" }
        let counts = Dictionary(grouping: labels.values, by: CustomerHistoryEntry.normalize)
        return labels.map { id, name in
            let duplicate = (counts[CustomerHistoryEntry.normalize(name)]?.count ?? 0) > 1
            return Self(id: id, label: duplicate ? "\(name) · #\(id)" : name)
        }.sorted { $0.label.localizedStandardCompare($1.label) == .orderedAscending }
    }
}

extension UnitRow {
    var isBooked: Bool { bookedTicketId != nil || status == "BOOKED" }
    var needsOfficeCall: Bool { !isBooked && dueDate != nil && (status == "OVERDUE" || status == "UPCOMING") }

    var maintenanceLabel: String {
        if let bookedTicketId { return "Randevu #\(bookedTicketId)" }
        if isBooked { return "Randevulu" }
        switch status {
        case "OVERDUE": return "Gecikmiş"
        case "UPCOMING": return "Aranacak"
        case "PLANNED": return "Planlandı"
        default: return "Plan yok"
        }
    }
}
