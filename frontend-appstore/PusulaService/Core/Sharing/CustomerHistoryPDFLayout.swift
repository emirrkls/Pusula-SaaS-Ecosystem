import Foundation

/// A report receives a frozen projection of the customer list. It has no access
/// to the original tickets, technician notes, balances or contact information.
struct CustomerHistoryPDFRow: Sendable {
    let date: String
    let id: Int?
    let description: String
    let device: String
    let status: String
    let technician: String

    var columns: [String] {
        [date, id.map { "#\($0)" } ?? "—", device, description, status, technician]
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "—" : $0 }
    }
}

/// A4 landscape measurements, in points. Keep ordinary rows together and split
/// very long descriptions at measured line boundaries without losing text.
struct CustomerHistoryPDFLayout {
    static let top = 128
    static let bottom = 548
    static let lineHeight = 14
    static let padding = 7
    static let maximumLines = (bottom - top - 2 * padding) / lineHeight

    struct Fragment {
        let startsPage: Bool
        let y: Int
        let lines: Range<Int>
        var height: Int {
            lines.count * CustomerHistoryPDFLayout.lineHeight + 2 * CustomerHistoryPDFLayout.padding
        }
    }

    private var nextY = CustomerHistoryPDFLayout.bottom

    mutating func place(lineCount: Int) -> [Fragment] {
        var fragments: [Fragment] = []
        var first = 0
        while first < lineCount {
            let count = min(lineCount - first, Self.maximumLines)
            let newPage = nextY + count * Self.lineHeight + 2 * Self.padding > Self.bottom
            if newPage { nextY = Self.top }
            let fragment = Fragment(startsPage: newPage, y: nextY, lines: first..<(first + count))
            fragments.append(fragment)
            nextY += fragment.height
            first += count
        }
        return fragments
    }
}
