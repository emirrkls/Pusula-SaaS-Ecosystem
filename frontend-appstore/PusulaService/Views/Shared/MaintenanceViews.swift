import SwiftUI

private let jobKinds = ["INSTALLATION":"Montaj", "MAINTENANCE":"Bakım", "REPAIR":"Arıza", "SURVEY":"Keşif", "OTHER":"Diğer"]
struct JobKindPicker: View {
    static func title(_ code:String)->String { jobKinds[code] ?? "Belirtilmemiş" }
    @Binding var selection: String
    var body: some View {
        Picker("İş türü", selection: $selection) {
            ForEach(["INSTALLATION","MAINTENANCE","REPAIR","SURVEY","OTHER"],id:\.self) { Text(jobKinds[$0] ?? $0).tag($0) }
        }
    }
}
private enum MaintenanceDates {
    static func formatter(_ pattern: String) -> DateFormatter {
        let f=DateFormatter();f.locale=Locale(identifier:"en_US_POSIX");f.timeZone=TimeZone(identifier:"Europe/Istanbul");f.dateFormat=pattern;return f
    }
    static let day = formatter("yyyy-MM-dd")
    static let time = formatter("yyyy-MM-dd'T'HH:mm:ss")
    static let zone = TimeZone(identifier:"Europe/Istanbul") ?? .current
}
struct MaintenanceTicketButton:View {
    let ticket:FieldTicketDTO
    let saved:(FieldTicketDTO)->Void
    @State private var open=false
    var body:some View {
        Button {open=true} label:{Label("İş türü ve sonraki bakım",systemImage:"calendar.badge.clock")}
            .sheet(isPresented:$open){MaintenanceTicketEditor(ticket:ticket){saved($0);open=false}}
    }
}
private struct MaintenanceTicketEditor:View {
    let ticket:FieldTicketDTO
    let saved:(FieldTicketDTO)->Void
    @Environment(\.dismiss) private var dismiss
    @State private var rows:[UnitRow]=[]
    @State private var kind="OTHER"
    @State private var unit=0
    @State private var label=""
    @State private var plan=false
    @State private var day=Date()
    @State private var lead=7
    @State private var busy=false
    @State private var ready=false
    @State private var error=""
    var eligible:Bool {kind=="INSTALLATION" || kind=="MAINTENANCE"}
    var body:some View {
        NavigationStack {Form {
            JobKindPicker(selection:$kind)
            Picker("Müşteri cihazı",selection:$unit){ Text("Cihaz seçilmedi").tag(0);ForEach(rows){Text($0.label).tag($0.id)};Text("Yeni cihaz").tag(-1) }
            if unit == -1 {TextField("Örn. Salon · Split klima",text:$label)}
            if eligible {
                Toggle("Sonraki bakım tarihi belirle",isOn:$plan)
                if plan {
                    DatePicker("Bakım tarihi",selection:$day,in:Date()...,displayedComponents:.date)
                    HStack {ForEach([3,6,12],id:\.self){m in Button("+\(m) ay"){day=Calendar.current.date(byAdding:.month,value:m,to:Date()) ?? day}.buttonStyle(.borderless)}}
                    Stepper("\(lead) gün önce ofise bildir",value:$lead,in:0...365)
                    Text("Plan fiş tamamlanınca başlar. Müşteriye mesaj gönderilmez.").font(.footnote)
                }
            }
            if !error.isEmpty {Text(error).foregroundStyle(.red)}
            if !ready && !busy {Button("Cihaz listesini yenile"){Task{await load()}}}
            Button("Kaydet"){Task{await submit()}}.disabled(!ready || busy || (eligible && plan && unit==0) || (unit == -1 && label.trimmingCharacters(in:.whitespaces).isEmpty))
        }.navigationTitle("İş ve bakım planı").toolbar{Button("Kapat"){dismiss()}.disabled(busy)}}
        .environment(\.timeZone,MaintenanceDates.zone)
        .task {kind=ticket.jobType ?? "OTHER";unit=ticket.equipmentId ?? 0;plan=ticket.nextMaintenanceDate != nil;lead=ticket.maintenanceLeadDays ?? 7;day=ticket.nextMaintenanceDate.flatMap(MaintenanceDates.day.date(from:)) ?? Calendar.current.date(byAdding:.month,value:6,to:Date()) ?? Date();await load()}
    }
    private func load() async {
        let id=ticket.id
        busy=true;defer{busy=false}
        do {rows=try await NetworkManager.shared.get("/api/maintenance/tickets/\(id)/equipment");ready=true;error=""}catch{self.error=error.localizedDescription}
    }
    private func submit() async {
        busy=true;defer{busy=false}
        do {let updated:FieldTicketDTO=try await NetworkManager.shared.put("/api/maintenance/tickets/\(ticket.id)/plan",body:UnitPlan(jobType:kind,equipmentId:unit>0 ? unit:nil,newEquipmentLabel:unit == -1 ? label:nil,nextMaintenanceDate:eligible && plan ? MaintenanceDates.day.string(from:day):nil,maintenanceLeadDays:eligible && plan ? lead:nil))
            saved(updated)
        } catch{self.error=error.localizedDescription}
    }
}
struct MaintenanceOfficeView:View {
    @State private var rows:[UnitRow]=[]
    @State private var adding=false
    @State private var selected:UnitRow?
    @State private var error=""
    var body:some View {List {
        if !error.isEmpty {Text(error).foregroundStyle(.red)}
        if !SessionManager.shared.isReadOnly {Button("Manuel bakım planla"){adding=true}}
        if rows.isEmpty && error.isEmpty {Text("Henüz takip edilecek bakım yok.")}
        ForEach(rows){r in Button {selected=r} label:{VStack(alignment:.leading){Text(r.customerName ?? "Müşteri").font(.headline);Text(r.label);Text("\(r.dueDate ?? "") · \(r.bookedTicketId.map{"Randevulu #\($0)"} ?? (r.status=="OVERDUE" ? "Gecikmiş":r.status=="UPCOMING" ? "Aranacak":"Planlandı"))").font(.caption)}}}
    }.navigationTitle("Bakım takibi").task{await load()}.refreshable{await load()}.sheet(isPresented:$adding){ManualOfficePlan{adding=false;Task{await load()}}}.sheet(item:$selected){r in OfficeAction(row:r){selected=nil;Task{await load()}}} }
    private func load() async {do{rows=try await NetworkManager.shared.get("/api/maintenance");error=""}catch{self.error=error.localizedDescription}}
}

@MainActor
struct CustomerMaintenanceSection: View {
    let customer: CustomerDTO
    let units: [UnitRow]
    let loading: Bool
    let error: String?
    let onRefresh: () async -> Void
    let showHistory: (Int) -> Void
    @ObservedObject private var session = SessionManager.shared
    @State private var plan: PlanSelection?
    @State private var action: UnitRow?

    private struct PlanSelection: Identifiable {
        let id: Int
    }

    private var devices: [UnitRow] {
        units.filter { $0.customerId == customer.id }.sorted { lhs, rhs in
            let left = lhs.dueDate ?? "9999-12-31"
            let right = rhs.dueDate ?? "9999-12-31"
            return left != right ? left < right : lhs.id < rhs.id
        }
    }

    var body: some View {
        let rows = devices
        let labels = CustomerDevice.catalog(customerID: customer.id ?? 0, units: rows, ticketIDs: [])
        let names = Dictionary(uniqueKeysWithValues: labels.map { ($0.id, $0.label) })
        Section {
            if let error {
                Text(error).foregroundStyle(.secondary)
                Button("Tekrar dene") { Task { await onRefresh() } }.disabled(loading)
            }
            if loading {
                ProgressView("Bakım bilgileri yükleniyor…")
            } else if error == nil {
                if !session.isReadOnly {
                    Button { plan = PlanSelection(id: 0) } label: {
                        Label("Bakım planla", systemImage: "calendar.badge.plus")
                    }
                }
                if rows.isEmpty {
                    Text("Bu müşterinin henüz kayıtlı cihazı yok.").foregroundStyle(.secondary)
                }
            }
            ForEach(rows) { unit in
                deviceRow(unit, label: names[unit.id] ?? unit.label)
            }
        } header: {
            Text("Cihazlar ve bakım")
        }
        .sheet(item: $plan) { choice in
            ManualOfficePlan(fixedCustomer: customer, initialDevice: choice.id) {
                plan = nil
                Task { await onRefresh() }
            }
        }
        .sheet(item: $action) { unit in
            OfficeAction(row: unit, customer: customer) {
                action = nil
                Task { await onRefresh() }
            }
        }
    }

    private func deviceRow(_ row: UnitRow, label: String) -> some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack(alignment: .firstTextBaseline) {
                Text(label).font(.subheadline.weight(.semibold))
                Spacer()
                Text(row.maintenanceLabel)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(row.needsOfficeCall ? Color.orange : PusulaTheme.accent)
            }
            if let due = BusinessDateParser.parse(row.dueDate) {
                LabeledContent("Bakım tarihi", value: CustomerServiceRow.reportDate.string(from: due))
                if !row.isBooked, let date = BusinessDateParser.parse(row.notifyOn) {
                    LabeledContent("Ofise hatırlatma", value: CustomerServiceRow.reportDate.string(from: date))
                }
            }
            HStack {
                Button("Servis geçmişi") { showHistory(row.id) }
                    .accessibilityIdentifier("customers.maintenance.history.\(row.id)")
                Spacer()
                if !session.isReadOnly && !row.isBooked {
                    Button(row.dueDate == nil ? "Planla" : "Yönet") {
                        if row.dueDate == nil { plan = PlanSelection(id: row.id) }
                        else { action = row }
                    }
                    .disabled(loading || error != nil)
                }
            }
            .buttonStyle(.borderless)
            .font(.subheadline.weight(.medium))
            .frame(minHeight: 36)
        }
        .font(.footnote)
        .padding(.vertical, 5)
    }
}

@MainActor
private struct ManualOfficePlan: View {
    var fixedCustomer: CustomerDTO? = nil
    var initialDevice = 0
    let done: () -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var session = SessionManager.shared
    @State private var customers: [CustomerDTO] = []
    @State private var query = ""
    @State private var customer = 0
    @State private var devices: [CustomerDevice] = []
    @State private var unit = 0
    @State private var loaded: Int?
    @State private var name = ""
    @State private var date = Date().addingTimeInterval(86400)
    @State private var lead = 7
    @State private var busy = false
    @State private var error = ""
    @State private var retry = 0
    @State private var owner: AuthenticatedSessionSnapshot?

    private var customerID: Int { fixedCustomer?.id ?? customer }
    private var canSave: Bool {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let validUnit = unit == 0 ? !trimmed.isEmpty && trimmed.count <= 160 : devices.contains { $0.id == unit }
        return !busy && customerID > 0 && loaded == customerID && validUnit
            && BusinessDateParser.startOfDay(date) > BusinessDateParser.startOfDay(Date())
            && session.isAdmin && !session.isReadOnly && session.isFeatureEnabled("SERVICE_TICKETS")
            && owner != nil && owner == session.authenticatedSnapshot
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Müşteri") {
                    if let fixedCustomer {
                        Label(fixedCustomer.name, systemImage: "lock.fill")
                    } else {
                        TextField("Müşteri ara", text: $query)
                        Picker("Müşteri", selection: $customer) {
                            Text("Seçin").tag(0)
                            ForEach(customers.filter { $0.id == customer || query.isEmpty || $0.name.localizedCaseInsensitiveContains(query) }) { item in
                                if let id = item.id { Text(item.name).tag(id) }
                            }
                        }
                    }
                }
                if customerID > 0 && loaded == customerID {
                    Section("Müşteri cihazı") {
                        Picker("Cihaz", selection: $unit) {
                            Text("Yeni cihaz").tag(0)
                            ForEach(devices) { item in Text(item.label).tag(item.id) }
                        }
                        if unit == 0 { TextField("Cihaz adı ve konumu", text: $name) }
                        Text("Planı olan cihazlar için mevcut bakım kaydını kullanın.").font(.footnote)
                    }
                } else if customerID > 0 && error.isEmpty {
                    ProgressView("Cihazlar yükleniyor…")
                }
                Section {
                    DatePicker("Sonraki bakım", selection: $date,
                               in: BusinessDateParser.startOfDay(Date().addingTimeInterval(86400))...,
                               displayedComponents: .date)
                    Stepper("\(lead) gün önce ofise bildir", value: $lead, in: 0...365)
                } footer: {
                    Text("Hatırlatma yalnızca ofise iletilir. Müşteriye mesaj gönderilmez ve iş emri açılmaz.")
                }
                if !error.isEmpty {
                    Text(error).foregroundStyle(.red)
                    Button("Bilgileri yenile") { retry += 1 }
                }
                Button(busy ? "Kaydediliyor…" : "Planı kaydet") { Task { await save() } }.disabled(!canSave)
            }
            .disabled(busy)
            .navigationTitle("Bakım planla")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Kapat") { dismiss() }.disabled(busy) }
        }
        .interactiveDismissDisabled(busy)
        .environment(\.timeZone, MaintenanceDates.zone)
        .task(id: retry) {
            guard fixedCustomer == nil, let snapshot = session.authenticatedSnapshot else { return }
            do {
                let result = try await CustomerService.getCustomers(authToken: snapshot.token)
                guard !Task.isCancelled, session.isCurrent(snapshot) else { return }
                customers = result
            } catch {
                if !Task.isCancelled { self.error = "Müşteriler yüklenemedi." }
            }
        }
        .task(id: "\(customerID)-\(retry)") { await loadDevices() }
    }

    private func loadDevices() async {
        let id = customerID
        loaded = nil
        devices = []
        unit = 0
        name = ""
        error = ""
        guard id > 0, let snapshot = session.authenticatedSnapshot else { return }
        do {
            let rows = try await CustomerService.equipment(customerID: id, snapshot: snapshot)
            guard !Task.isCancelled, customerID == id, session.isCurrent(snapshot) else { return }
            let eligible = rows.filter { $0.dueDate == nil && !$0.isBooked }
            devices = CustomerDevice.catalog(customerID: id, units: eligible, ticketIDs: [])
            guard initialDevice == 0 || devices.contains(where: { $0.id == initialDevice }) else {
                error = "Cihazın bakım durumu değişti. Listeyi yenileyin."
                return
            }
            unit = initialDevice
            owner = snapshot
            loaded = id
        } catch {
            if !Task.isCancelled, session.isCurrent(snapshot) { self.error = "Cihazlar yüklenemedi." }
        }
    }

    private func save() async {
        guard canSave, let owner else { return }
        busy = true
        defer { busy = false }
        let body = ManualMaintenance(customerId: customerID, equipmentId: unit == 0 ? nil : unit,
                                     label: unit == 0 ? name.trimmingCharacters(in: .whitespacesAndNewlines) : nil,
                                     date: MaintenanceDates.day.string(from: date), leadDays: lead)
        do {
            let _: UnitResult = try await NetworkManager.shared.request(
                .POST, path: "/api/maintenance/plans", body: body, authTokenOverride: owner.token
            )
            if session.isCurrent(owner) { done() }
        } catch {
            if session.isCurrent(owner) { self.error = error.localizedDescription }
        }
    }
}

@MainActor
private struct OfficeAction: View {
    let row: UnitRow
    var customer: CustomerDTO? = nil
    let done: () -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var session = SessionManager.shared
    @State private var value = Date().addingTimeInterval(86400)
    @State private var book = true
    @State private var busy = false
    @State private var confirming = false
    @State private var error = ""
    @State private var owner: AuthenticatedSessionSnapshot?
    private var customerName: String { customer?.name ?? row.customerName ?? "Müşteri" }

    private var validDate: Bool {
        if book { return value > Date() }
        guard let due = BusinessDateParser.parse(row.dueDate) else { return false }
        return BusinessDateParser.startOfDay(value) > max(BusinessDateParser.startOfDay(Date()), due)
    }

    var body: some View {
        NavigationStack {
            Form {
                Text(customerName)
                Text(row.label)
                if let phone = customer?.phone ?? row.customerPhone, !phone.isEmpty {
                    Text("Telefon: " + phone).textSelection(.enabled)
                }
                if let due = BusinessDateParser.parse(row.dueDate) {
                    LabeledContent("Mevcut bakım tarihi", value: CustomerServiceRow.reportDate.string(from: due))
                }
                if row.isBooked {
                    Text(row.maintenanceLabel)
                } else if !session.isReadOnly {
                    Picker("İşlem", selection: $book) {
                        Text("Randevu oluştur").tag(true)
                        Text("Bakımı ertele").tag(false)
                    }
                    DatePicker(book ? "Anlaşılan tarih ve saat" : "Yeni bakım tarihi",
                               selection: $value, in: Date()..., displayedComponents: book ? [.date, .hourAndMinute] : [.date])
                    if !validDate {
                        Text(book ? "İleri bir tarih ve saat seçin." : "Bugünden ve bakım tarihinden sonraki bir gün seçin.")
                            .font(.footnote).foregroundStyle(.secondary)
                    }
                    Button(book ? "İş emri oluştur" : "Bakımı ertele") { confirming = true }.disabled(!validDate)
                }
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }
            .disabled(busy)
            .navigationTitle("Bakım kaydı")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Kapat") { dismiss() }.disabled(busy) }
            .confirmationDialog(book ? "Bakım için yeni iş emri açılsın mı?" : "Bakım ertelensin mi?",
                                isPresented: $confirming, titleVisibility: .visible) {
                Button(book ? "İş emri aç" : "Ertele") { Task { await submit() } }
                Button("İptal", role: .cancel) {}
            } message: {
                let date = book ? CustomerServiceRow.serviceDate.string(from: value) : CustomerServiceRow.reportDate.string(from: value)
                Text("\(customerName) · \(row.label) · \(date)")
            }
        }
        .interactiveDismissDisabled(busy)
        .environment(\.timeZone, MaintenanceDates.zone)
        .onAppear {
            owner = session.authenticatedSnapshot
            if let due = BusinessDateParser.parse(row.dueDate) {
                value = BusinessDateParser.calendar.date(bySettingHour: 9, minute: 0, second: 0, of: max(value, due)) ?? value
            }
        }
    }

    private func submit() async {
        guard !busy, !row.isBooked, validDate, let owner, session.isCurrent(owner),
              session.isAdmin, !session.isReadOnly, session.isFeatureEnabled("SERVICE_TICKETS"),
              customer == nil || customer?.id == row.customerId else { return }
        busy = true
        defer { busy = false }
        let body = OfficeChange(revision: row.revision, sourceTicketId: row.sourceTicketId,
                                date: book ? nil : MaintenanceDates.day.string(from: value),
                                appointment: book ? MaintenanceDates.time.string(from: value) : nil)
        do {
            let _: UnitResult = try await NetworkManager.shared.request(
                .POST, path: "/api/maintenance/\(row.id)/\(book ? "book" : "postpone")",
                body: body, authTokenOverride: owner.token
            )
            if session.isCurrent(owner) { done() }
        } catch {
            if session.isCurrent(owner) { self.error = error.localizedDescription }
        }
    }
}
