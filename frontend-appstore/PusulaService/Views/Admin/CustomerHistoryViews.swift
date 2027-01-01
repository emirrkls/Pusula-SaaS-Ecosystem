import SwiftUI

enum CustomerCardTab: String, CaseIterable, Identifiable {
    case history = "Servis geçmişi"
    case maintenance = "Bakım"
    case balance = "Cari özet"
    case warranties = "Garantiler"
    case consent = "WhatsApp izni"

    var id: Self { self }

    var icon: String {
        switch self {
        case .history: return "clock.arrow.circlepath"
        case .maintenance: return "calendar.badge.clock"
        case .balance: return "wallet.pass"
        case .warranties: return "checkmark.shield"
        case .consent: return "message"
        }
    }
}

struct CustomerCardTabs: View {
    let tabs: [CustomerCardTab]
    let reminders: Int
    @Binding var selection: CustomerCardTab

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(tabs) { tab in
                        let active = selection == tab
                        Button { selection = tab } label: {
                            HStack(spacing: 6) {
                                Image(systemName: tab.icon)
                                Text(tab.rawValue)
                                if tab == .maintenance && reminders > 0 {
                                    Text(reminders, format: .number)
                                        .font(.caption.bold())
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(.orange.opacity(0.18), in: Capsule())
                                }
                            }
                            .font(.subheadline.weight(.semibold))
                            .padding(.horizontal, 13)
                            .frame(minHeight: 44)
                            .foregroundStyle(active ? PusulaTheme.accent : Color.secondary)
                            .background(active ? PusulaTheme.accent.opacity(0.12) : PusulaTheme.raisedSurface,
                                        in: Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(active ? .isSelected : [])
                        .id(tab)
                    }
                }
            }
            .onChange(of: selection) { _, value in
                withAnimation { proxy.scrollTo(value, anchor: .center) }
            }
        }
    }
}

struct CustomerServiceRow: Identifiable {
    let ticket: FieldTicketDTO
    let entry: CustomerHistoryEntry
    var id: Int { entry.id }

    init(ticket: FieldTicketDTO) {
        self.ticket = ticket
        self.entry = CustomerHistoryEntry(
            id: ticket.id, equipmentID: ticket.equipmentId, scheduled: ticket.scheduledDate,
            created: ticket.createdAt, summary: ticket.description, technician: ticket.assignedTechnicianName,
            status: ticket.statusEnum.displayName
        )
    }

    func reportRow(devices: [Int: String]) -> CustomerHistoryPDFRow {
        CustomerHistoryPDFRow(
            date: entry.date.map(CustomerServiceRow.reportDate.string(from:)) ?? "—",
            id: id, description: entry.summary, device: entry.equipmentID.flatMap { devices[$0] } ?? "—",
            status: entry.status, technician: entry.technician
        )
    }

    static let serviceDate = dateFormatter("d MMM yyyy, HH:mm")
    static let reportDate = dateFormatter("dd.MM.yyyy")

    private static func dateFormatter(_ pattern: String) -> DateFormatter {
        let value = DateFormatter()
        value.locale = Locale(identifier: "tr_TR")
        value.calendar = BusinessDateParser.calendar
        value.timeZone = BusinessDateParser.timeZone
        value.dateFormat = pattern
        return value
    }
}

struct CustomerHistoryList: View {
    let customerName: String
    let rows: [CustomerServiceRow]
    let devices: [CustomerDevice]
    let canExport: Bool
    let preview: Bool
    @Binding var filter: CustomerHistoryFilter
    let open: (FieldTicketDTO) -> Void

    var body: some View {
        let matches = filter.matches()
        let visible = filter == CustomerHistoryFilter() ? rows : rows.filter { matches($0.entry) }
        let labels = Dictionary(uniqueKeysWithValues: devices.map { ($0.id, $0.label) })
        Section {
            if !preview {
                CustomerHistoryTools(filter: $filter, devices: devices,
                                     hasUnlinked: rows.contains { $0.entry.equipmentID == nil })
                HStack {
                    Text(visible.count == rows.count ? "\(rows.count) kayıt" : "\(visible.count) / \(rows.count) kayıt")
                        .font(.footnote.weight(.medium))
                        .foregroundStyle(.secondary)
                    Spacer()
                    if filter != CustomerHistoryFilter() {
                        Button("Temizle") { filter = CustomerHistoryFilter() }
                            .font(.subheadline)
                            .buttonStyle(.borderless)
                            .accessibilityIdentifier("customers.history.clear")
                    }
                    if canExport {
                        CustomerHistoryPDFButton(customerName: customerName, start: filter.start, end: filter.end,
                                                 hasRows: !visible.isEmpty) {
                            visible.map { $0.reportRow(devices: labels) }
                        }
                            .buttonStyle(.borderless)
                    }
                }
            }
            if visible.isEmpty {
                ContentUnavailableView("Eşleşen servis kaydı yok", systemImage: "magnifyingglass",
                                       description: Text("Aramayı veya filtreleri değiştirin."))
            }
            ForEach(visible) { row in
                Button { open(row.ticket) } label: {
                    ticketLabel(row, device: row.entry.equipmentID.flatMap { labels[$0] })
                }
                .buttonStyle(.plain)
                .disabled(preview)
                .accessibilityIdentifier("customers.history.ticket.\(row.id)")
            }
        } header: {
            Text("Servis geçmişi")
        }
    }

    private func ticketLabel(_ row: CustomerServiceRow, device: String?) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            HStack {
                Text("İş emri #\(row.id)").font(.subheadline.weight(.semibold))
                Spacer()
                Label(row.entry.status, systemImage: row.ticket.statusEnum.iconName)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.secondary)
            }
            Text(row.entry.summary).font(.subheadline).lineLimit(3)
            if let device {
                Label(device, systemImage: "wrench.and.screwdriver").foregroundStyle(PusulaTheme.accent)
            }
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 12) { ticketMeta(row) }
                VStack(alignment: .leading, spacing: 5) { ticketMeta(row) }
            }
            .foregroundStyle(.secondary)
        }
        .font(.caption)
        .padding(.vertical, 4)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }

    @ViewBuilder private func ticketMeta(_ row: CustomerServiceRow) -> some View {
        if let date = row.entry.date {
            Label(CustomerServiceRow.serviceDate.string(from: date), systemImage: "calendar")
        }
        Label(row.entry.technician, systemImage: "person")
    }
}

private struct CustomerHistoryTools: View {
    @Binding var filter: CustomerHistoryFilter
    let devices: [CustomerDevice]
    let hasUnlinked: Bool
    @State private var showsDates = false

    private var deviceTitle: String {
        switch filter.device {
        case .all: return "Tüm cihazlar"
        case .unlinked: return "Cihazsız"
        case .device(let id): return devices.first { $0.id == id }?.label ?? "Cihaz #\(id)"
        }
    }

    private var selectedPeriod: String {
        let start = filter.start.map(CustomerServiceRow.reportDate.string(from:))
        let end = filter.end.map(CustomerServiceRow.reportDate.string(from:))
        switch (start, end) {
        case let (first?, last?): return "\(first) – \(last)"
        case let (first?, nil): return "Başlangıç \(first)"
        case let (nil, last?): return "Bitiş \(last)"
        default: return "Tarih"
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                TextField("Fiş, sorun, teknisyen veya durum", text: $filter.search)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.search)
                    .accessibilityIdentifier("customers.history.search")
                if !filter.search.isEmpty {
                    Button { filter.search = "" } label: { Image(systemName: "xmark.circle.fill") }
                        .accessibilityLabel("Aramayı temizle")
                        .buttonStyle(.plain)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(11)
            .background(Color(uiColor: .tertiarySystemFill), in: RoundedRectangle(cornerRadius: 12))

            ViewThatFits(in: .horizontal) {
                HStack(spacing: 16) { filterMenus }
                VStack(alignment: .leading, spacing: 10) { filterMenus }
            }
            .buttonStyle(.borderless)
            if filter.hasPeriod {
                Text(selectedPeriod).font(.caption).foregroundStyle(.secondary)
            }
        }
        .font(.subheadline)
        .padding(.vertical, 3)
        .sheet(isPresented: $showsDates) {
            CustomerDateRange(filter: $filter)
                .presentationDetents([.medium, .large])
        }
    }

    @ViewBuilder private var filterMenus: some View {
        if !devices.isEmpty {
            Menu {
                Picker("Cihaz", selection: $filter.device) {
                    Text("Tüm cihazlar").tag(CustomerDeviceScope.all)
                    ForEach(devices) { device in
                        Text(device.label).tag(CustomerDeviceScope.device(device.id))
                    }
                    if hasUnlinked { Text("Cihaz belirtilmemiş").tag(CustomerDeviceScope.unlinked) }
                }
            } label: {
                Label(deviceTitle, systemImage: "wrench.and.screwdriver")
                    .lineLimit(2).frame(minHeight: 32)
            }
            .accessibilityIdentifier("customers.history.device")
        }
        Menu {
            ForEach(CustomerHistoryFilter.Period.allCases, id: \.self) { period in
                Button(period.rawValue) { filter.apply(period) }
            }
            Button("Tarih aralığı seç") { showsDates = true }
            if filter.hasPeriod {
                Button("Tarihleri temizle") { filter.start = nil; filter.end = nil }
            }
        } label: {
            Label("Tarih", systemImage: filter.hasPeriod ? "calendar.badge.checkmark" : "calendar")
                .frame(minHeight: 32)
        }
        .accessibilityIdentifier("customers.history.date")
    }
}

private struct CustomerDateRange: View {
    @Binding var filter: CustomerHistoryFilter
    @State private var draft: CustomerHistoryFilter
    @Environment(\.dismiss) private var dismiss

    init(filter: Binding<CustomerHistoryFilter>) {
        _filter = filter
        _draft = State(initialValue: filter.wrappedValue)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    bound("Başlangıç", value: $draft.start)
                    bound("Bitiş", value: $draft.end)
                } footer: {
                    if draft.validRange {
                        Text("Seçtiğiniz günler aralığa dahildir. Servis tarihi yoksa kayıt tarihi kullanılır.")
                    } else {
                        Text("Başlangıç tarihi bitiş tarihinden sonra olamaz.").foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("Tarih aralığı")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("İptal") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Uygula") {
                        filter.start = draft.start
                        filter.end = draft.end
                        dismiss()
                    }.disabled(!draft.validRange)
                }
            }
        }
        .environment(\.timeZone, BusinessDateParser.timeZone)
    }

    @ViewBuilder private func bound(_ title: String, value: Binding<Date?>) -> some View {
        Toggle(title, isOn: Binding(get: { value.wrappedValue != nil },
                                    set: { value.wrappedValue = $0 ? BusinessDateParser.startOfDay(Date()) : nil }))
        if value.wrappedValue != nil {
            DatePicker(title, selection: Binding(get: { value.wrappedValue ?? Date() },
                                                set: { value.wrappedValue = BusinessDateParser.startOfDay($0) }),
                       displayedComponents: .date)
        }
    }
}
