import SwiftUI

@MainActor
struct TicketListView: View {
    var requestedFilter: String? = nil
    var onRequestedFilterApplied: (() -> Void)? = nil
    var isNavigationBlocked = false
#if DEBUG
    var performanceFixtureCount: Int? = nil
#endif
    
    @ObservedObject private var session = SessionManager.shared
    @StateObject private var navigation = AppNavigation.shared
    @State private var tickets: [FieldTicketDTO] = []
    @State private var ticketRevision = UUID()
    @State private var processor = TicketListProcessor<FieldTicketDTO>()
    @State private var filteredTickets: [TicketListRow<FieldTicketDTO>] = []
    @State private var pendingUnassigned: [FieldTicketDTO] = []
    @State private var isProcessingTickets = false
    @State private var activeProjectionID: UUID?
    @State private var technicians: [TechnicianDTO] = []
    @State private var customers: [CustomerDTO] = []
    @State private var isLoading = true
    @State private var loadRequest = RefreshRequestState()
    @State private var customerLoadRequest = RefreshRequestState()
    @State private var loadError: String?
    @State private var hasLoaded = false
    @State private var isRefreshing = false
    @State private var selectedFilter: String = TicketFilters.defaultFilter(isAdmin: SessionManager.shared.isAdmin)
    @State private var searchText = ""
    @State private var dateFilterStart: Date?
    @State private var dateFilterEnd: Date?
    @State private var showDateFilter = false
    @State private var selectedTicket: FieldTicketDTO?
    @State private var collectionRefresh: CollectionListRefresh?
    @State private var presentingNotificationRequest: TicketNavigationRequest?
    @State private var isScreenVisible = false
    @State private var isSheetPresented = false
    @State private var showCreateTicket = false
    @State private var showBulkAssign = false
    @State private var errorMessage: String?
    
    private var isAdmin: Bool {
#if DEBUG
        if performanceFixtureCount != nil { return true }
#endif
        return session.isAdmin
    }
    private var isSyntheticTicketList: Bool {
#if DEBUG
        performanceFixtureCount != nil
#else
        false
#endif
    }
    private var availableFilters: [String] {
        isAdmin ? TicketFilters.adminFilters : TicketFilters.technicianFilters
    }
    
    private var listProjectionRequest: TicketProjectionRequest {
        TicketProjectionRequest(
            revision: ticketRevision, companyID: session.companyId,
            query: TicketListQuery(filter: selectedFilter, isAdmin: isAdmin, search: searchText,
                                   startDate: dateFilterStart, endDate: dateFilterEnd,
                                   businessDay: BusinessDateParser.startOfDay(Date())),
            isActive: isScreenVisible && navigation.isSceneActive && canProjectTickets
        )
    }

    private var canProjectTickets: Bool {
#if DEBUG
        if performanceFixtureCount != nil { return true }
#endif
        return session.isAuthenticated && !session.isRestoringSession
    }
    
    var body: some View {
        let projectionRequest = listProjectionRequest
        VStack(spacing: 0) {
            headerSection
            
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(availableFilters, id: \.self) { filter in
                        filterPill(filter)
                    }
                }
                .padding(.horizontal)
                .padding(.vertical, 12)
            }
            .background(PusulaTheme.page)
            .accessibilityIdentifier("ticket.filters")
            .guideTourTarget("ticket-filters")
            .onboardingTarget(.ticketFilters)

            ticketSearchAndDateFilter
            if let loadError, !tickets.isEmpty { ReadLoadFailureView(message: loadError) { Task { await loadTickets(refresh: true) } }.padding(.horizontal) }
            
            if isAdmin {
                adminActionBar
                    .padding(.horizontal)
                    .padding(.bottom, 8)
                    .disabled(isSyntheticTicketList)
            }
            
            if (isLoading || isProcessingTickets) && filteredTickets.isEmpty {
                Spacer()
                ProgressView("İş emirleri yükleniyor...")
                Spacer()
            } else if let loadError, tickets.isEmpty {
                ReadLoadFailureView(message: loadError) { Task { await loadTickets(refresh: true) } }.padding()
                Spacer()
            } else if !hasLoaded {
                Button("common.retry") { Task { await loadTickets(refresh: true) } }
                Spacer()
            } else if filteredTickets.isEmpty {
                Spacer()
                ContentUnavailableView(
                    isAdmin ? "İş emri yok" : "Atanmış iş bulunamadı",
                    systemImage: "tray",
                    description: Text(selectedFilter == "Tümü" ? "Yeni bir fiş açıldığında burada görünecek." : "Bu filtrede sonuç yok.")
                )
                Spacer()
            } else {
                List(filteredTickets) { row in
                    TicketCardView(ticket: row.ticket, scheduleLabel: row.scheduleLabel,
                                   isOverdue: row.isOverdue(on: projectionRequest.query.businessDay),
                                   isAdmin: isAdmin, technicians: technicians) { techId in
                        Task { await assignTechnician(ticketId: row.id, technicianId: techId) }
                    }
                    .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                    .listRowSeparator(.hidden)
                    .accessibilityIdentifier("ticket.row.\(row.id)")
                    .onTapGesture {
                        if !isSyntheticTicketList { selectedTicket = row.ticket }
                    }
                }
                .listStyle(.plain).guideTourTarget("ticket-list")
                .refreshable { await loadTickets(refresh: true) }
            }
        }
        .background(PusulaTheme.page)
        .pusulaKeyboardDismissal()
        .navigationTitle(isAdmin ? "Operasyon" : "İşlerim")
        .toolbar {
            if !isAdmin && !isNavigationBlocked {
                ToolbarItem(placement:.topBarTrailing) { TechnicianSupportBell() }
            }
        }
        .task { await loadTickets() }
        .task(id: collectionRefresh?.id) {
            guard let refresh = collectionRefresh,
                  session.isCurrent(refresh.session), !Task.isCancelled else { return }
            await loadTickets(refresh: true)
        }
        .task(id: projectionRequest) { await projectTickets(request: projectionRequest) }
        .task(id: pendingTicketTrigger) { await openPendingTicket() }
        .onAppear {
            isScreenVisible = true
            guard !GuideReadOnlyGate.shared.isActive else { return }
            if let filter = requestedFilter ?? AppNavigation.shared.consumeOperationFilter(),
               availableFilters.contains(filter) {
                selectedFilter = filter
                onRequestedFilterApplied?()
            }
        }
        .onDisappear {
            isScreenVisible = false
            loadRequest.invalidate(); customerLoadRequest.invalidate()
            isLoading = false; isRefreshing = false
        }
        .onChange(of: session.isAdmin) { _, _ in
            selectedFilter = TicketFilters.defaultFilter(isAdmin: session.isAdmin)
        }
        .sheet(item: $selectedTicket, onDismiss: {
            isSheetPresented = false
            presentingNotificationRequest = nil
        }) { ticket in
            let presentingSession = session.authenticatedSnapshot
            NavigationStack {
                TicketDetailView(ticket: ticket, isAdmin: isAdmin, technicians: technicians,
                                 onCollected: { completed in
                    guard let presentingSession, session.isCurrent(presentingSession),
                          completed.id == ticket.id else { return }
                    // Reads started before this write cannot overwrite its result.
                    loadRequest.invalidate()
                    isLoading = false; isRefreshing = false
                    loadError = nil
                    var updated = tickets
                    if let index = updated.firstIndex(where: { $0.id == completed.id }) {
                        updated[index] = completed
                    } else {
                        updated.append(completed)
                    }
                    replaceTickets(updated)
                    selectedTicket = nil
                    collectionRefresh = CollectionListRefresh(session: presentingSession)
                }) {
                    await loadTickets(refresh: true)
                }
            }
            .onAppear {
                isSheetPresented = true
                guard let request = presentingNotificationRequest,
                      request.ticketId == ticket.id else { return }
                navigation.acknowledgeTicket(request)
                presentingNotificationRequest = nil
            }
        }
        .sheet(isPresented: $showCreateTicket, onDismiss: { isSheetPresented = false }) {
            CreateTicketSheet(
                customers: customers,
                technicians: technicians,
                onCustomerCreated: { customer in
                    if let index = customers.firstIndex(where: { $0.id == customer.id }) {
                        customers[index] = customer
                    } else {
                        customers.append(customer)
                    }
                },
                onCreated: { await loadTickets(refresh: true) }
            )
            .onAppear { isSheetPresented = true }
            .task {
                if customers.isEmpty, let snapshot = session.authenticatedSnapshot,
                   let request = customerLoadRequest.begin(for: snapshot) {
                    defer { customerLoadRequest.finish(request) }
                    do {
                        let loaded = try await CustomerService.getCustomers()
                        guard customerLoadRequest.accepts(request, session: session.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
                        customers = loaded
                    } catch {
                        guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                              customerLoadRequest.accepts(request, session: session.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
                        errorMessage = error.localizedDescription
                    }
                }
            }
        }
        .sheet(isPresented: $showBulkAssign, onDismiss: { isSheetPresented = false }) {
            BulkAssignSheet(tickets: pendingUnassigned, technicians: technicians) { ticketIds, techId in
                await bulkAssign(ticketIds: ticketIds, technicianId: techId)
            }
            .onAppear { isSheetPresented = true }
        }
        .sheet(isPresented: $showDateFilter, onDismiss: { isSheetPresented = false }) {
            TicketDateFilterSheet(
                initialStartDate: dateFilterStart,
                initialEndDate: dateFilterEnd,
                onApply: { startDate, endDate in
                    dateFilterStart = startDate
                    dateFilterEnd = endDate
                },
                onClear: {
                    dateFilterStart = nil
                    dateFilterEnd = nil
                }
            )
            .onAppear { isSheetPresented = true }
        }
        .alert("Hata", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: {
            Text(errorMessage ?? "")
        }
    }

    private var pendingTicketTrigger: PendingTicketTrigger {
        PendingTicketTrigger(
            request: navigation.pendingTicketRequest,
            readiness: TicketPresentationReadiness(
                isAuthenticated: session.isAuthenticated,
                isRestoringSession: session.isRestoringSession,
                isSceneActive: navigation.isSceneActive,
                isScreenVisible: isScreenVisible,
                isPresentationBlocked: navigation.isRootPresentationBlocked || isNavigationBlocked
                    || selectedTicket != nil || isSheetPresented || showCreateTicket || showBulkAssign || showDateFilter
                    || errorMessage != nil
            ),
            selectedTicketId: selectedTicket?.id
        )
    }
    
    private var headerSection: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(isAdmin ? "Operasyon" : "İşlerim")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.secondary)
                Text("\(filteredTickets.count) iş emri")
                    .font(.title3.weight(.bold))
                    .accessibilityIdentifier("ticket.summary.count")
                    .accessibilityValue(Text(verbatim: String(filteredTickets.count)))
                if !isAdmin {
                    Text(selectedFilter)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                if isAdmin {
                    Text("\(pendingUnassigned.count) atama bekliyor")
                        .font(.caption)
                        .foregroundStyle(.orange)
                }
            }
            Spacer()
        }
        .padding(.horizontal)
        .padding(.top, 12)
        .onboardingTarget(.ticketSummary)
    }
    
    private var adminActionBar: some View {
        HStack(spacing: 12) {
            Button(action: { showCreateTicket = true }) {
                Label("Servis Fişi Oluştur", systemImage: "plus")
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: 44)
            }
            .buttonStyle(.borderedProminent)
            .tint(PusulaTheme.accent)
            .readOnlyProtected()
            
            if !pendingUnassigned.isEmpty {
                Button(action: { showBulkAssign = true }) {
                    Text("Toplu Atama (\(pendingUnassigned.count))")
                        .frame(maxWidth: .infinity)
                        .frame(minHeight: 44)
                }
                .buttonStyle(.bordered)
                .readOnlyProtected()
            }
        }
        .onboardingTarget(.createTicketAction)
    }

    private var ticketSearchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(.secondary)
            TextField("Fiş no, müşteri, telefon, iş veya teknisyen ara", text: $searchText)
                .accessibilityIdentifier("ticket.search")
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            if !searchText.isEmpty {
                Button(action: { searchText = "" }) {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(.secondary)
                }
                .accessibilityLabel("Aramayı temizle")
            }
        }
        .padding(.horizontal, 14)
        .frame(minHeight: 44)
        .background(PusulaTheme.raisedSurface)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay {
            RoundedRectangle(cornerRadius: 12)
                .stroke(PusulaTheme.border, lineWidth: 1)
        }
    }

    private var ticketSearchAndDateFilter: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                ticketSearchField

                Button(action: { showDateFilter = true }) {
                    Image(systemName: hasActiveDateFilter ? "calendar.badge.checkmark" : "calendar")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(hasActiveDateFilter ? Color.white : PusulaTheme.accent)
                        .frame(width: 44, height: 44)
                        .background(hasActiveDateFilter ? PusulaTheme.accent : PusulaTheme.raisedSurface)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .overlay {
                            RoundedRectangle(cornerRadius: 12)
                                .stroke(hasActiveDateFilter ? Color.clear : PusulaTheme.border, lineWidth: 1)
                        }
                }
                .accessibilityLabel("Tarihe göre filtrele")
            }

            if hasActiveDateFilter {
                HStack(spacing: 8) {
                    Label(dateFilterLabel, systemImage: "calendar")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PusulaTheme.accent)
                    Spacer()
                    Button("Temizle") {
                        dateFilterStart = nil
                        dateFilterEnd = nil
                    }
                    .font(.caption.weight(.semibold))
                }
                .padding(.horizontal, 4)
            }
        }
        .padding(.horizontal)
        .padding(.bottom, 10)
    }

    private var hasActiveDateFilter: Bool {
        dateFilterStart != nil || dateFilterEnd != nil
    }

    private var dateFilterLabel: String {
        func label(_ date: Date) -> String {
            let parts = BusinessDateParser.calendar.dateComponents([.day, .month, .year], from: date)
            return String(format: "%02d.%02d.%04d", parts.day ?? 0, parts.month ?? 0, parts.year ?? 0)
        }
        switch (dateFilterStart, dateFilterEnd) {
        case let (start?, end?) where BusinessDateParser.startOfDay(start) == BusinessDateParser.startOfDay(end):
            return label(start)
        case let (start?, end?):
            return "\(label(start)) – \(label(end))"
        case let (start?, nil):
            return "\(label(start)) tarihinden itibaren"
        case let (nil, end?):
            return "\(label(end)) tarihine kadar"
        default:
            return "Tüm tarihler"
        }
    }
    
    private func filterPill(_ title: String) -> some View {
        Button(action: { selectedFilter = title }) {
            Text(title)
                .font(.subheadline.weight(.medium))
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(selectedFilter == title ? PusulaTheme.accent : PusulaTheme.raisedSurface)
                .foregroundColor(selectedFilter == title ? .white : .primary)
                .clipShape(Capsule())
                .overlay {
                    Capsule()
                        .stroke(selectedFilter == title ? Color.clear : PusulaTheme.border, lineWidth: 1)
                }
        }
    }
    
    private func loadTickets(refresh: Bool = false) async {
#if DEBUG
        if let count = performanceFixtureCount {
            if refresh { isRefreshing = true } else { isLoading = true }
            defer { isLoading = false; isRefreshing = false }
            do {
                let values = try await TicketListStressFixture.makeTickets(count: count)
                try Task.checkCancellation()
                replaceTickets(values)
                loadError = nil
                hasLoaded = true
                isLoading = false
                isRefreshing = false
            } catch {
                if !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled) { loadError = error.localizedDescription }
            }
            return
        }
#endif
        guard let snapshot = session.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else {
            if loadRequest.isLoading { return }
            isLoading = false
            isRefreshing = false
            return
        }
        if refresh { isRefreshing = true } else { isLoading = true }
        defer {
            loadRequest.finish(request)
            if !loadRequest.isLoading { isLoading = false; isRefreshing = false }
        }
        do {
            if isAdmin {
                async let ticketsTask = TicketService.getAllTickets()
                async let techTask = TicketService.getTechnicians()
                let (loadedTickets, loadedTechs) = try await (ticketsTask, techTask)
                try Task.checkCancellation()
                await MainActor.run {
                    guard loadRequest.accepts(request, session: session.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
                    replaceTickets(loadedTickets)
                    loadError = nil
                    hasLoaded = true
                    technicians = loadedTechs
                    isLoading = false
                    isRefreshing = false
                }
            } else {
                let loaded = try await TicketService.getMyAssignedTickets()
                try Task.checkCancellation()
                await MainActor.run {
                    guard loadRequest.accepts(request, session: session.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
                    replaceTickets(loaded)
                    loadError = nil
                    hasLoaded = true
                    isLoading = false
                    isRefreshing = false
                }
            }
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled) else { return }
            await MainActor.run {
                guard loadRequest.accepts(request, session: session.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
                loadError = error.localizedDescription
                isLoading = false
                isRefreshing = false
            }
        }
    }

    private func replaceTickets(_ values: [FieldTicketDTO]) {
        tickets = values
        ticketRevision = UUID()
    }

    private struct CollectionListRefresh {
        let id = UUID()
        let session: AuthenticatedSessionSnapshot
    }

    private func projectTickets(request: TicketProjectionRequest) async {
        guard !Task.isCancelled, request == listProjectionRequest else { return }
        let projectionID = UUID()
        activeProjectionID = projectionID
        guard request.isActive else {
            isProcessingTickets = false
            return
        }
        isProcessingTickets = true
        defer {
            if activeProjectionID == projectionID { isProcessingTickets = false }
        }
        do {
            // Actor work stays off MainActor and cooperatively observes this
            // SwiftUI task's cancellation on disappear/query/tenant changes.
            let snapshot = try await processor.project(records: tickets, request: request)
            guard listProjectionRequest.accepts(request, isCancelled: Task.isCancelled) else { return }
            filteredTickets = snapshot.rows
            pendingUnassigned = snapshot.pendingUnassigned
        } catch is CancellationError {
            // Never display an alert for a superseded search or backgrounding.
        } catch {
            guard listProjectionRequest.accepts(request, isCancelled: Task.isCancelled) else { return }
            errorMessage = error.localizedDescription
        }
    }

    @MainActor
    private func openPendingTicket() async {
        guard let request = navigation.pendingTicketRequest else { return }
        // A repeat tap for an already visible ticket does not stack another sheet.
        if navigation.canNavigate, selectedTicket?.id == request.ticketId,
           presentingNotificationRequest == nil {
            navigation.acknowledgeTicket(request)
            return
        }
        guard pendingTicketTrigger.readiness.canPresent,
              navigation.ticketQueue.matches(request, companyId: session.companyId),
              let requestToken = session.token else { return }

        do {
            // Always re-authorize the ticket on the server; a stale list can
            // contain a job that was reassigned after the notification arrived.
            let ticket = try await TicketService.getTicket(id: request.ticketId)
            try Task.checkCancellation()
            guard pendingTicketTrigger.readiness.canPresent,
                  navigation.ticketQueue.matches(request, companyId: session.companyId),
                  SessionResponsePolicy.belongsToCurrentSession(requestToken: requestToken, currentToken: session.token)
            else { return }
            presentingNotificationRequest = request
            selectedTicket = ticket
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  navigation.ticketQueue.matches(request, companyId: session.companyId),
                  SessionResponsePolicy.belongsToCurrentSession(requestToken: requestToken, currentToken: session.token)
            else { return }
            navigation.acknowledgeTicket(request)
            errorMessage = "İş emri açılamadı: \(error.localizedDescription)"
        }
    }
    
    private func assignTechnician(ticketId: Int, technicianId: Int) async {
        do {
            let updated = try await TicketService.assignTechnician(ticketId: ticketId, technicianId: technicianId)
            await MainActor.run {
                replaceTickets(tickets.map { $0.id == ticketId ? updated : $0 })
            }
        } catch {
            await MainActor.run { errorMessage = error.localizedDescription }
        }
    }
    
    private func bulkAssign(ticketIds: [Int], technicianId: Int) async {
        do {
            let updated = try await TicketService.assignTechnicianBulk(ticketIds: ticketIds, technicianId: technicianId)
            let map = Dictionary(uniqueKeysWithValues: updated.map { ($0.id, $0) })
            await MainActor.run {
                replaceTickets(tickets.map { map[$0.id] ?? $0 })
                showBulkAssign = false
            }
        } catch {
            await MainActor.run { errorMessage = error.localizedDescription }
        }
    }
}

private struct TicketDateFilterSheet: View {
    let initialStartDate: Date?
    let initialEndDate: Date?
    let onApply: (Date, Date) -> Void
    let onClear: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var startDate: Date
    @State private var endDate: Date

    init(
        initialStartDate: Date?,
        initialEndDate: Date?,
        onApply: @escaping (Date, Date) -> Void,
        onClear: @escaping () -> Void
    ) {
        self.initialStartDate = initialStartDate
        self.initialEndDate = initialEndDate
        self.onApply = onApply
        self.onClear = onClear
        let today = Date()
        _startDate = State(initialValue: initialStartDate ?? today)
        _endDate = State(initialValue: initialEndDate ?? initialStartDate ?? today)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Tarih aralığı") {
                    DatePicker("Başlangıç", selection: $startDate, displayedComponents: .date)
                    DatePicker("Bitiş", selection: $endDate, displayedComponents: .date)
                }

                Section("Hızlı seçim") {
                    Button("Bugün") { selectToday() }
                    Button("Son 7 Gün") { selectLastSevenDays() }
                    Button("Bu Ay") { selectCurrentMonth() }
                }

                if initialStartDate != nil || initialEndDate != nil {
                    Section {
                        Button("Tarih Filtresini Temizle", role: .destructive) {
                            onClear()
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle("Tarih Filtresi")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Vazgeç") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Uygula") {
                        onApply(min(startDate, endDate), max(startDate, endDate))
                        dismiss()
                    }
                }
            }
        }
    }

    private func selectToday() {
        startDate = Date()
        endDate = Date()
    }

    private func selectLastSevenDays() {
        let calendar = businessCalendarForDateFilter()
        endDate = Date()
        startDate = calendar.date(byAdding: .day, value: -6, to: endDate) ?? endDate
    }

    private func selectCurrentMonth() {
        let calendar = businessCalendarForDateFilter()
        let now = Date()
        startDate = calendar.date(from: calendar.dateComponents([.year, .month], from: now)) ?? now
        endDate = now
    }

    private func businessCalendarForDateFilter() -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Istanbul") ?? .current
        return calendar
    }
}

// MARK: - Ticket Card

struct TicketCardView: View {
    let ticket: FieldTicketDTO
    var scheduleLabel: String? = nil
    var isOverdue: Bool = false
    var isAdmin: Bool = false
    var technicians: [TechnicianDTO] = []
    var onAssignTechnician: ((Int) -> Void)? = nil
    
    @State private var selectedTechId: Int?
    
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Label(displayStatus, systemImage: statusIcon)
                    .font(.caption.weight(.semibold))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(statusColor.opacity(0.15))
                    .foregroundColor(statusColor)
                    .clipShape(Capsule())
                
                Spacer()
                
                if ticket.isWarrantyCall == true {
                    Label("Garanti", systemImage: "shield.checkered")
                        .font(.caption2.weight(.medium))
                        .foregroundColor(.orange)
                }

                if let scheduleLabel {
                    Text(scheduleLabel)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            if isOverdue {
                Label("Geciken çağrı", systemImage: "clock.badge.exclamationmark")
                    .font(.caption.weight(.semibold))
                    .foregroundColor(.red)
            }
            
            if let name = ticket.customerName {
                Text(name).font(.headline)
            }
            
            if let desc = ticket.description, !desc.isEmpty {
                Text(desc)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }
            
            if let address = ticket.customerAddress, !address.isEmpty {
                HStack(spacing: 6) {
                    Image(systemName: "mappin.circle.fill")
                        .foregroundColor(.red.opacity(0.7))
                    Text(address)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            
            HStack {
                if let phone = ticket.customerPhone, !phone.isEmpty,
                   let phoneURL = URL(string: "tel:\(phone)") {
                    Link(destination: phoneURL) {
                        HStack(spacing: 4) {
                            Image(systemName: "phone.fill")
                            Text(phone)
                        }
                        .font(.caption)
                        .foregroundColor(PusulaTheme.accent)
                    }
                }
                
                Spacer()
                
                if ticket.hasOutstandingBalance {
                    HStack(spacing: 4) {
                        Image(systemName: "exclamationmark.triangle.fill")
                        Text("\(formatCurrency(ticket.customerBalance)) Cari Borç")
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundColor(.orange)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(.orange.opacity(0.1))
                    .clipShape(Capsule())
                }
            }
            
            if isAdmin, let onAssign = onAssignTechnician, !technicians.isEmpty,
               ticket.statusEnum == .pending || ticket.assignedTechnicianId == nil {
                Menu {
                    ForEach(technicians) { tech in
                        Button(tech.fullName ?? "Teknisyen #\(tech.id)") {
                            onAssign(tech.id)
                        }
                    }
                } label: {
                    Label(ticket.assignedTechnicianName ?? "Teknisyen Ata", systemImage: "person.badge.plus")
                        .font(.caption.weight(.semibold))
                        .foregroundColor(PusulaTheme.accent)
                }
                .readOnlyProtected()
            } else if let techName = ticket.assignedTechnicianName {
                Label(techName, systemImage: "person.fill")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .pusulaCard()
    }
    
    private var displayStatus: String {
        switch ticket.status?.uppercased() ?? "" {
        case "PENDING": return "Bekliyor"
        case "ASSIGNED": return "Atandı"
        case "IN_PROGRESS": return "Devam Ediyor"
        case "COMPLETED": return "Tamamlandı"
        case "CANCELLED": return "İptal"
        default: return ticket.statusEnum.displayName
        }
    }
    
    private var statusIcon: String {
        switch ticket.status?.uppercased() ?? "" {
        case "ASSIGNED": return "person.badge.clock"
        default: return ticket.statusEnum.iconName
        }
    }
    
    private var statusColor: Color {
        switch ticket.status?.uppercased() ?? "" {
        case "COMPLETED": return .green
        case "IN_PROGRESS": return .blue
        case "CANCELLED": return .red
        case "PENDING", "ASSIGNED": return .orange
        default: return .orange
        }
    }
    
}

// MARK: - Create Ticket Sheet

@MainActor
struct CreateTicketSheet: View {
    @State private var jobType = "OTHER"
    let customers: [CustomerDTO]
    let technicians: [TechnicianDTO]
    let fixedCustomer: CustomerDTO?
    let equipment: [CustomerDevice]
    @State private var equipmentID: Int?
    let onCustomerCreated: (CustomerDTO) -> Void
    let onCreated: () async -> Void
    
    @Environment(\.dismiss) private var dismiss
    @State private var createdCustomers: [CustomerDTO] = []
    @State private var selectedCustomerId: Int?
    @State private var customerSearch = ""
    @State private var showCreateCustomer = false
    @State private var description = ""
    @State private var notes = ""
    @State private var technicianPrivateNote = ""
    @State private var selectedTechId: Int?
    @State private var scheduledDay: Date
    @State private var scheduledStart: Date
    @State private var scheduledEnd: Date
    @State private var submissionId = UUID()
    @State private var isSaving = false
    @State private var errorMessage: String?

    init(
        customers: [CustomerDTO],
        technicians: [TechnicianDTO],
        fixedCustomer: CustomerDTO? = nil,
        equipment: [CustomerDevice] = [],
        initialEquipmentID: Int? = nil,
        onCustomerCreated: @escaping (CustomerDTO) -> Void = { _ in },
        onCreated: @escaping () async -> Void
    ) {
        self.customers = customers
        self.technicians = technicians
        self.fixedCustomer = fixedCustomer
        self.equipment = equipment
        _selectedCustomerId = State(initialValue: fixedCustomer?.id)
        _equipmentID = State(initialValue: equipment.first { $0.id == initialEquipmentID }?.id)
        self.onCustomerCreated = onCustomerCreated
        self.onCreated = onCreated
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Istanbul") ?? .current
        let start = calendar.date(bySettingHour: 9, minute: 0, second: 0, of: Date()) ?? Date()
        _scheduledDay = State(initialValue: Date())
        _scheduledStart = State(initialValue: start)
        _scheduledEnd = State(initialValue: calendar.date(byAdding: .hour, value: 2, to: start) ?? start)
    }

    private var availableCustomers: [CustomerDTO] {
        var merged = customers
        for customer in createdCustomers {
            if let index = merged.firstIndex(where: { $0.id == customer.id }) {
                merged[index] = customer
            } else {
                merged.append(customer)
            }
        }
        return merged
    }

    private var filteredCustomers: [CustomerDTO] {
        let query = customerSearch.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return [] }

        return availableCustomers.filter {
            $0.name.localizedCaseInsensitiveContains(query) ||
            ($0.phone ?? "").localizedCaseInsensitiveContains(query) ||
            ($0.address ?? "").localizedCaseInsensitiveContains(query)
        }.sorted {
            $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending
        }
    }

    private var selectedCustomer: CustomerDTO? {
        availableCustomers.first { $0.id == selectedCustomerId }
    }

    private var hasCustomerSearchQuery: Bool {
        !customerSearch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
    
    private var customerPicker: some View {
        Section("Müşteri") {
            HStack {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(.secondary)
                TextField("Ad, telefon veya adres ara", text: $customerSearch)
                    .textInputAutocapitalization(.words)
            }

            if let selectedCustomer {
                HStack {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(.green)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(selectedCustomer.name)
                            .font(.subheadline.weight(.semibold))
                        if let phone = selectedCustomer.phone, !phone.isEmpty {
                            Text(phone)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Button("Değiştir") {
                        selectedCustomerId = nil
                        customerSearch = ""
                    }
                    .font(.caption.weight(.semibold))
                }
            } else if hasCustomerSearchQuery && filteredCustomers.isEmpty {
                ContentUnavailableView(
                    "Müşteri bulunamadı",
                    systemImage: "person.crop.circle.badge.questionmark",
                    description: Text("Aramayı değiştirin veya yeni bir müşteri oluşturun.")
                )
            } else {
                ForEach(filteredCustomers.prefix(8)) { customer in
                    Button {
                        selectedCustomerId = customer.id
                        customerSearch = ""
                    } label: {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(customer.name)
                                .foregroundStyle(.primary)
                            HStack(spacing: 8) {
                                if let phone = customer.phone, !phone.isEmpty { Text(phone) }
                                if let address = customer.address, !address.isEmpty {
                                    Text(address).lineLimit(1)
                                }
                            }
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }

                if filteredCustomers.count > 8 {
                    Text("İlk 8 sonuç gösteriliyor. Aramayı daraltarak diğer sonuçlara ulaşabilirsiniz.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Button { showCreateCustomer = true } label: {
                Label("Yeni Müşteri Oluştur", systemImage: "person.badge.plus")
            }
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                if let fixedCustomer {
                    Section("Müşteri") {
                        Label(fixedCustomer.name, systemImage: "lock.fill")
                        if let phone = fixedCustomer.phone, !phone.isEmpty {
                            Text(phone).font(.footnote).foregroundStyle(.secondary)
                        }
                        if !equipment.isEmpty {
                            Picker("Cihaz", selection: $equipmentID) {
                                Text("Cihaz belirtilmemiş").tag(Optional<Int>.none)
                                ForEach(equipment) { device in Text(device.label).tag(Optional(device.id)) }
                            }
                            .accessibilityIdentifier("customers.ticket.device")
                        }
                    }
                } else {
                    customerPicker
                        .guideTourTarget("create-customer")
                }
                
                Section("İş Detayı") {
                    JobKindPicker(selection: $jobType)
                    TextField("Açıklama", text: $description, axis: .vertical)
                        .lineLimit(3...6)
                    TextField("Notlar (opsiyonel)", text: $notes, axis: .vertical)
                        .lineLimit(2...4)
                }
                .guideTourTarget("create-description")

                Section("Planlanan Zaman") {
                    DatePicker("Servis tarihi", selection: $scheduledDay, displayedComponents: .date)
                    DatePicker("Başlangıç", selection: $scheduledStart, displayedComponents: .hourAndMinute)
                    DatePicker("Bitiş", selection: $scheduledEnd, displayedComponents: .hourAndMinute)
                    Text("Teknisyen bildirimi, servis başlangıcına 24 saat veya daha az kaldığında gönderilir.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                
                if !technicians.isEmpty {
                    Section("Teknisyen") {
                        Picker("Atama", selection: $selectedTechId) {
                            Text("Atama yok").tag(Optional<Int>.none)
                            ForEach(technicians) { tech in
                                Text(tech.fullName ?? "Teknisyen").tag(Optional(tech.id))
                            }
                        }
                        TextField("Teknisyene özel not", text: $technicianPrivateNote, axis: .vertical)
                            .lineLimit(2...5)
                        Label("Yalnızca yönetici ve atanan teknisyen görür. Müşteri PDF'ine eklenmez.", systemImage: "lock.fill")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .pusulaKeyboardDismissal()
            .guideTourScrollable()
            .navigationTitle("Servis Fişi Oluştur")
            .interactiveDismissDisabled(isSaving)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("İptal") { dismiss() }.disabled(isSaving)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Oluştur") { Task { await createTicket() } }
                        .guideTourTarget("create-save")
                        .disabled(selectedCustomerId == nil || description.trimmingCharacters(in: .whitespaces).isEmpty || isSaving)
                }
            }
            .readOnlyProtected()
            .sheet(isPresented: $showCreateCustomer) {
                CustomerEditorSheet(
                    customer: nil,
                    onCustomerSaved: { customer in
                        if let index = createdCustomers.firstIndex(where: { $0.id == customer.id }) {
                            createdCustomers[index] = customer
                        } else {
                            createdCustomers.append(customer)
                        }
                        selectedCustomerId = customer.id
                        customerSearch = ""
                        onCustomerCreated(customer)
                    },
                    onSaved: { }
                )
            }
            .alert("Servis Fişi Oluşturulamadı", isPresented: Binding(
                get: { errorMessage != nil },
                set: { if !$0 { errorMessage = nil } }
            )) {
                Button("Tamam", role: .cancel) { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
        }
    }
    
    private func createTicket() async {
        PusulaKeyboard.dismiss()
        guard !isSaving else { return }
        guard let owner = SessionManager.shared.authenticatedSnapshot else { return }
        guard let customerId = fixedCustomer?.id ?? selectedCustomerId else { return }
        if fixedCustomer != nil {
            guard !SessionManager.shared.isReadOnly, SessionManager.shared.isFeatureEnabled("SERVICE_TICKETS"),
                  SessionManager.shared.isAdmin || SessionManager.shared.isTechnician else { return }
        }
        guard let start = combinedSchedule(day: scheduledDay, time: scheduledStart),
              let end = combinedSchedule(day: scheduledDay, time: scheduledEnd), end > start else {
            errorMessage = "Bitiş saati başlangıç saatinden sonra olmalıdır."
            return
        }
        isSaving = true
        do {
            var request = CreateTicketRequest(
                customerId: customerId,
                description: description,
                notes: notes.isEmpty ? nil : notes,
                technicianPrivateNote: technicianPrivateNote.isEmpty ? nil : technicianPrivateNote,
                assignedTechnicianId: selectedTechId,
                scheduledDate: backendDateTime(start),
                scheduledEndDate: backendDateTime(end)
            )
            request.jobType = jobType
            if fixedCustomer != nil { request.equipmentId = equipmentID }
            _ = try await TicketService.createTicket(request, requestId: submissionId, authToken: owner.token)
            guard SessionManager.shared.isCurrent(owner) else { dismiss(); return }
            await onCreated()
            await MainActor.run { dismiss() }
        } catch {
            await MainActor.run {
                errorMessage = error.localizedDescription
                isSaving = false
            }
        }
    }

    private func combinedSchedule(day: Date, time: Date) -> Date? {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Istanbul") ?? .current
        let dayParts = calendar.dateComponents([.year, .month, .day], from: day)
        let timeParts = calendar.dateComponents([.hour, .minute], from: time)
        return calendar.date(from: DateComponents(
            year: dayParts.year, month: dayParts.month, day: dayParts.day,
            hour: timeParts.hour, minute: timeParts.minute, second: 0
        ))
    }

    private func backendDateTime(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "Europe/Istanbul")
        formatter.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
        return formatter.string(from: date)
    }
}

// MARK: - Bulk Assign Sheet

struct BulkAssignSheet: View {
    let tickets: [FieldTicketDTO]
    let technicians: [TechnicianDTO]
    let onAssign: ([Int], Int) async -> Void
    
    @Environment(\.dismiss) private var dismiss
    @State private var selectedTicketIds: Set<Int> = []
    @State private var selectedTechId: Int?
    @State private var isAssigning = false
    
    var body: some View {
        NavigationStack {
            List {
                Section("Teknisyen") {
                    Picker("Teknisyen", selection: $selectedTechId) {
                        Text("Seçiniz").tag(Optional<Int>.none)
                        ForEach(technicians) { tech in
                            Text(tech.fullName ?? "Teknisyen").tag(Optional(tech.id))
                        }
                    }
                }
                
                Section("Atama Bekleyen Fişler") {
                    ForEach(tickets) { ticket in
                        Button(action: { toggle(ticket.id) }) {
                            HStack {
                                Image(systemName: selectedTicketIds.contains(ticket.id) ? "checkmark.circle.fill" : "circle")
                                    .foregroundColor(selectedTicketIds.contains(ticket.id) ? PusulaTheme.accent : .secondary)
                                VStack(alignment: .leading) {
                                    Text(ticket.customerName ?? "Müşteri")
                                    Text(ticket.description ?? "")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)
                                }
                            }
                        }
                        .foregroundColor(.primary)
                    }
                }
            }
            .navigationTitle("Toplu Atama")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("İptal") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Ata") {
                        guard let techId = selectedTechId else { return }
                        isAssigning = true
                        Task {
                            await onAssign(Array(selectedTicketIds), techId)
                            await MainActor.run { dismiss() }
                        }
                    }
                    .disabled(selectedTicketIds.isEmpty || selectedTechId == nil || isAssigning)
                }
            }
            .readOnlyProtected()
        }
    }
    
    private func toggle(_ id: Int) {
        if selectedTicketIds.contains(id) {
            selectedTicketIds.remove(id)
        } else {
            selectedTicketIds.insert(id)
        }
    }
}

struct TicketListView_Previews: PreviewProvider {
    static var previews: some View {
        NavigationStack {
            TicketListView()
        }
    }
}
