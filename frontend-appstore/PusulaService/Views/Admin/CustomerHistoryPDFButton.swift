import CoreText
import SwiftUI
import UIKit

struct CustomerHistoryPDFButton: View {
    let customerName: String
    let start: Date?
    let end: Date?
    let hasRows: Bool
    let selectedRows: () -> [CustomerHistoryPDFRow]

    @ObservedObject private var session = SessionManager.shared
    @State private var request: CustomerHistoryPDF?
    @State private var preview: PDFPreviewItem?
    @State private var failed = false

    private var owner: AuthenticatedSessionSnapshot? {
        guard session.isAdmin, session.isFeatureEnabled("SERVICE_TICKETS"),
              session.isFeatureEnabled("SERVICE_PDF_EXPORT") else { return nil }
        return session.authenticatedSnapshot
    }

    private var canExport: Bool {
        guard owner != nil, request == nil, hasRows else { return false }
        guard let start, let end else { return true }
        return BusinessDateParser.startOfDay(start) <= BusinessDateParser.startOfDay(end)
    }

    var body: some View {
        Button {
            guard canExport, let owner else { return }
            request = CustomerHistoryPDF(sessionRevision: owner.revision, customer: customerName,
                                         start: start, end: end, rows: selectedRows())
        } label: {
            if request == nil {
                Label("PDF", systemImage: "doc.richtext")
            } else {
                ProgressView()
            }
        }
        .buttonStyle(.borderless)
        .disabled(!canExport)
        .accessibilityLabel("Servis geçmişini PDF olarak paylaş")
        .accessibilityIdentifier("customers.history.pdf")
        .task(id: request?.id) {
            guard let report = request else { return }
            defer { if request?.id == report.id { request = nil } }
            let data = await report.render()
            guard !Task.isCancelled, request?.id == report.id, report.sessionRevision == owner?.revision else { return }
            do {
                preview = try PDFPreviewItem(data: data, fileName: "servis-gecmisi.pdf", title: "Servis geçmişi")
            } catch {
                failed = true
            }
        }
        .onChange(of: owner) { _, _ in
            request = nil
            preview = nil
        }
        .sheet(item: $preview) { item in
            PDFPreviewSheet(item: item)
        }
        .alert("PDF oluşturulamadı", isPresented: $failed) {
            Button("Tamam", role: .cancel) {}
        } message: {
            Text("Cihazdaki boş alanı kontrol edip yeniden deneyin.")
        }
    }
}

private struct CustomerHistoryPDF: Identifiable, Sendable {
    let id = UUID()
    let sessionRevision: UUID
    let customer: String
    let start: Date?
    let end: Date?
    let rows: [CustomerHistoryPDFRow]

    private var period: String {
        switch (start, end) {
        case let (from?, until?): return "\(date(from)) – \(date(until))"
        case let (from?, nil): return "\(date(from)) ve sonrası"
        case let (nil, until?): return "\(date(until)) ve öncesi"
        case (nil, nil): return "Tüm tarihler"
        }
    }

    private func date(_ value: Date) -> String {
        let parts = BusinessDateParser.calendar.dateComponents([.day, .month, .year], from: value)
        return String(format: "%02d.%02d.%04d", parts.day ?? 0, parts.month ?? 0, parts.year ?? 0)
    }

    // The renderer owns all drawing state and only receives the immutable row snapshot.
    func render() async -> Data {
        typealias Layout = CustomerHistoryPDFLayout
        let page = CGRect(x: 0, y: 0, width: 842, height: 595)
        let margin: CGFloat = 36
        let width = page.width - 2 * margin
        let columns: [CGFloat] = [84, 67, 134, 244, 112, 129]
        let headings = ["Tarih", "Fiş no", "Cihaz", "Sorun", "Durum", "Teknisyen"]
        let navy = UIColor(red: 0.10, green: 0.19, blue: 0.34, alpha: 1)
        let muted = UIColor(red: 0.31, green: 0.39, blue: 0.48, alpha: 1)
        let tint = UIColor(red: 0, green: 0.50, blue: 0.59, alpha: 1)
        let stripe = UIColor(red: 0.96, green: 0.97, blue: 0.985, alpha: 1)
        let body = UIFont.systemFont(ofSize: 10)
        let caption = UIFont.systemFont(ofSize: 9)
        let meta = "\(period)     •     \(rows.count) kayıt     •     Rapor tarihi \(date(Date()))"

        return UIGraphicsPDFRenderer(bounds: page).pdfData { context in
            var pageNumber = 0
            var layout = Layout()

            func text(_ value: String, _ x: CGFloat, _ y: CGFloat, _ w: CGFloat, _ font: UIFont, _ color: UIColor) {
                let style = NSMutableParagraphStyle()
                style.lineBreakMode = .byTruncatingTail
                let rect = CGRect(x: x, y: y, width: w, height: ceil(font.lineHeight) + 2)
                (value as NSString).draw(in: rect, withAttributes: [
                    .font: font, .foregroundColor: color, .paragraphStyle: style
                ])
            }

            func newPage() {
                context.beginPage()
                pageNumber += 1
                text("Servis geçmişi", margin, 25, width, .boldSystemFont(ofSize: 22), navy)
                text(customer, margin, 56, width, .boldSystemFont(ofSize: 13), navy)
                text(meta, margin, 79, width, caption, muted)
                navy.setFill()
                UIRectFill(CGRect(x: margin, y: 102, width: width, height: 24))
                tint.setFill()
                UIRectFill(CGRect(x: margin, y: 126, width: width, height: 2))
                var x = margin
                for (index, heading) in headings.enumerated() {
                    text(heading, x + 7, 108, columns[index] - 14, .boldSystemFont(ofSize: 10), .white)
                    x += columns[index]
                }
                text("Pusula Servis Yönetimi", margin, 562, width - 80, caption, muted)
                text("Sayfa \(pageNumber)", margin + width - 64, 562, 64, caption, muted)
            }

            for (index, row) in rows.enumerated() {
                if Task.isCancelled { return }
                let cells = zip(row.columns, columns).map { value, cellWidth in
                    wrapped(value, width: cellWidth - 16, font: body)
                }
                for fragment in layout.place(lineCount: cells.map(\.count).max() ?? 1) {
                    if fragment.startsPage { newPage() }
                    let y = CGFloat(fragment.y)
                    if index.isMultiple(of: 2) {
                        stripe.setFill()
                        UIRectFill(CGRect(x: margin, y: y, width: width, height: CGFloat(fragment.height)))
                    }
                    var x = margin
                    for (column, lines) in cells.enumerated() {
                        for line in fragment.lines where line < lines.count {
                            let offset = (line - fragment.lines.lowerBound) * Layout.lineHeight + Layout.padding
                            text(lines[line], x + 7, y + CGFloat(offset), columns[column] - 14, body, navy)
                        }
                        x += columns[column]
                    }
                }
            }
        }
    }

    /// Core Text measures glyphs, including Turkish text and unbroken serial numbers.
    private func wrapped(_ value: String, width: CGFloat, font: UIFont) -> [String] {
        let attributed = NSAttributedString(string: value, attributes: [.font: font])
        let typesetter = CTTypesetterCreateWithAttributedString(attributed as CFAttributedString)
        let string = value as NSString
        var offset = 0
        var result: [String] = []
        while offset < string.length {
            let suggested = CTTypesetterSuggestLineBreak(typesetter, offset, Double(width))
            let count = suggested > 0 ? suggested : string.rangeOfComposedCharacterSequence(at: offset).length
            let part = string.substring(with: NSRange(location: offset, length: count))
            result.append(part.trimmingCharacters(in: .whitespacesAndNewlines))
            offset += count
        }
        return result
    }
}
