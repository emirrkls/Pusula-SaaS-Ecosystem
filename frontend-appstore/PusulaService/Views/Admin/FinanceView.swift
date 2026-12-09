import SwiftUI
import Charts
import PhotosUI

struct FinanceView: View {
    var body: some View {
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 155), spacing: 14)], spacing: 14) {
                financeDestination("Günlük İşlemler", "Gelir, gider ve sabit ödemeler", "calendar", .blue) {
                    FinanceDailyTab().navigationTitle("Günlük İşlemler")
                }
                financeDestination("Cari Alacaklar", "Müşteri bakiyeleri ve tahsilatlar", "person.2.fill", .orange) {
                    FinanceAccountsTab().navigationTitle("Cari Alacaklar")
                }
                financeDestination("Kurum Cari Kartları", "Garanti ve anlaşmalı işlerin ödeme sorumluları", "building.2.fill", .teal) {
                    AccountPartiesView()
                }
                financeDestination("İşletme Borçları", "Borç, ödeme ve ilave hareketleri", "creditcard.fill", .red) {
                    CompanyDebtsView().navigationTitle("İşletme Borçları")
                }
                .featureGated("COMPANY_DEBT_TRACKING", showUpgradeHint: true)
                financeDestination("Sabit Giderler", "Kira, maaş ve düzenli ödemeler", "repeat.circle.fill", .purple) {
                    FixedExpensesView().navigationTitle("Sabit Giderler")
                }
                financeDestination("Analiz ve Raporlar", "Aylık özet, analiz ve PDF", "chart.xyaxis.line", .green) {
                    FinanceInsightsView().navigationTitle("Analiz ve Raporlar")
                }
                financeDestination("İşletme Mülkiyeti", "Takım ve demirbaş değerleri", "wrench.and.screwdriver.fill", .indigo) {
                    BusinessAssetsView().navigationTitle("İşletme Mülkiyeti")
                }
                .featureGated("BUSINESS_ASSETS", showUpgradeHint: true)
            }
            .padding()
        }
        .onboardingTarget(.financeContent)
        .background(PusulaTheme.page)
        .navigationTitle("Finans")
    }

    private func financeDestination<Destination: View>(
        _ title: String,
        _ subtitle: String,
        _ icon: String,
        _ color: Color,
        @ViewBuilder destination: () -> Destination
    ) -> some View {
        NavigationLink(destination: destination()) {
            VStack(alignment: .leading, spacing: 12) {
                Image(systemName: icon)
                    .font(.title2)
                    .foregroundStyle(color)
                Text(title)
                    .font(.headline)
                    .foregroundStyle(.primary)
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, minHeight: 120, alignment: .leading)
            .padding()
            .pusulaCard()
        }
        .buttonStyle(.plain)
    }
}

struct FinanceInsightsView: View {
    @State private var selectedTab = 0

    var body: some View {
        VStack(spacing: 0) {
            Picker("Bölüm", selection: $selectedTab) {
                Text("Analiz").tag(0)
                Text("Aylık Raporlar").tag(1)
            }
            .pickerStyle(.segmented)
            .padding()
            if selectedTab == 0 { FinanceAnalysisTab() } else { FinanceReportsTab() }
        }
        .background(PusulaTheme.page)
    }
}

struct FinanceDailyTab: View {
    @State private var loadRequest = RefreshRequestState()
    @State private var loadError: String?
    @State private var selectedDate = Date()
    @State private var summary: DailySummaryDTO?
    @State private var expenses: [ExpenseDTO] = []
    @State private var editingExpense: ExpenseDTO?
    @State private var showAddExpense = false
    @State private var isLoading = true
    @State private var isClosingDay = false
    @State private var errorMessage: String?
    
    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                DatePicker("İşlem tarihi", selection: $selectedDate, displayedComponents: .date)
                    .datePickerStyle(.compact)
                    .onChange(of: selectedDate) { _, _ in
                        loadRequest.invalidate()
                        summary = nil; expenses = []
                        Task { await load() }
                    }
                if let loadError { ReadLoadFailureView(message: loadError) { Task { await load() } } }
                if let summary {
                    HStack(spacing: 12) {
                        financeMetric("Gelir", value: summary.totalIncome, color: .green)
                        financeMetric("Gider", value: summary.totalExpense, color: .red)
                        financeMetric("Net", value: summary.netCash, color: PusulaTheme.accent)
                    }
                    
                    if summary.dayClosed {
                        Label("Gün kapatıldı", systemImage: "lock.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(.orange)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    } else {
                        Button("Günü Kapat") {
                            Task { await closeDay() }
                        }
                        .disabled(isClosingDay)
                        .buttonStyle(.borderedProminent)
                        .tint(PusulaTheme.accent)
                        .readOnlyProtected()
                    }
                }
                
                Button(action: { showAddExpense = true }) {
                    Label("Gider Ekle", systemImage: "plus.circle.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .readOnlyProtected()
                
                sectionCard("Gelir Detayları") {
                    ForEach(Array((summary?.incomeDetails ?? []).enumerated()), id: \.offset) { _, item in
                        HStack {
                            Text(item.customerName ?? "Müşteri")
                            Spacer()
                            Text(formatCurrency(item.amount))
                                .foregroundColor(.green)
                        }
                        .font(.subheadline)
                    }
                }
                
                sectionCard("Gider Detayları") {
                    ForEach(expenses.filter { $0.date == financeDate(selectedDate) }, id: \.id) { item in
                        Button {
                            editingExpense = item
                            showAddExpense = true
                        } label: {
                          HStack {
                            VStack(alignment: .leading) {
                                Text(item.description)
                                if item.hasReceipt == true {Label("Fiş ekli",systemImage:"paperclip").font(.caption)}
                                Text(ExpenseCategory(rawValue: item.category)?.label ?? item.category).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text(formatCurrency(item.amount))
                                .foregroundColor(.red)
                          }
                        }.buttonStyle(.plain)
                        .font(.subheadline)
                        .swipeActions { Button("Sil", role: .destructive) { Task { await deleteExpense(item) } } }
                    }
                }
            }
            .padding()
        }
        .overlay { if isLoading { ProgressView() } }
        .task { await load() }
        .refreshable { await load() }
        .onDisappear { loadRequest.invalidate(); isLoading = false }
        .sheet(isPresented: $showAddExpense) {
            AddExpenseSheet(date: selectedDate, expense: editingExpense) { await load() }
        }
        .onChange(of: showAddExpense) { _, shown in if !shown { editingExpense = nil } }
        .alert("Finans İşlemi Başarısız", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "") }
    }
    
    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else { isLoading = loadRequest.isLoading; return }
        let date = financeDate(selectedDate)
        isLoading = true
        defer { loadRequest.finish(request); isLoading = loadRequest.isLoading }
        do {
            async let summaryTask = FinanceService.getDailySummary(date: date)
            async let expenseTask = FinanceService.getExpenses(date: date)
            let (loadedSummary, loadedExpenses) = try await (summaryTask, expenseTask)
            guard loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled),
                  date == financeDate(selectedDate) else { return }
            summary = loadedSummary
            expenses = loadedExpenses
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }

    private func deleteExpense(_ expense: ExpenseDTO) async {
        guard let id = expense.id else { return }
        do { try await FinanceService.deleteExpense(id: id); await load() } catch { errorMessage = error.localizedDescription }
    }
    
    private func closeDay() async {
        isClosingDay = true
        defer { isClosingDay = false }
        do {
            _ = try await FinanceService.closeDay(date: financeDate(selectedDate), companyId: SessionManager.shared.companyId)
            await load()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

struct FinanceAnalysisTab: View {
    @State private var loadRequest = RefreshRequestState()
    @State private var loadError: String?
    @State private var hasLoaded = false
    @State private var dailyTotals: [DailyTotalDTO] = []
    @State private var categoryReport: CategoryReportDTO?
    @State private var isLoading = true
    @State private var errorMessage: String?
    
    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                if let loadError { ReadLoadFailureView(message: loadError) { Task { await load() } } }
                sectionCard("Aylık Trend") {
                    if dailyTotals.isEmpty && hasLoaded {
                        Text("Veri yok").foregroundStyle(.secondary)
                    } else {
                        Chart(dailyTotals) { item in
                            LineMark(
                                x: .value("Tarih", item.date ?? ""),
                                y: .value("Gelir", item.income ?? 0)
                            )
                            .foregroundStyle(.green)
                            LineMark(
                                x: .value("Tarih", item.date ?? ""),
                                y: .value("Gider", item.expense ?? 0)
                            )
                            .foregroundStyle(.red)
                        }
                        .frame(height: 220)
                    }
                }
                
                sectionCard("Kategori Dağılımı") {
                    ForEach(Array((categoryReport?.breakdown ?? [:]).sorted(by: { $0.value > $1.value })), id: \.key) { key, value in
                        HStack {
                            Text(key)
                            Spacer()
                            Text(formatCurrency(value))
                        }
                        .font(.subheadline)
                    }
                }
            }
            .padding()
        }
        .overlay { if isLoading { ProgressView("Analiz yükleniyor...") } }
        .task { await load() }
        .refreshable { await load() }
        .onDisappear { loadRequest.invalidate(); isLoading = false }
        .alert("Finans Analizi Yüklenemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tekrar Dene") { Task { await load() } }
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "") }
    }
    
    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else { isLoading = loadRequest.isLoading; return }
        isLoading = true
        defer { loadRequest.finish(request); isLoading = loadRequest.isLoading }
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        let end = formatter.string(from: Date())
        let start = formatter.string(from: Calendar.current.date(from: Calendar.current.dateComponents([.year, .month], from: Date())) ?? Date())
        do {
            async let totalsTask = FinanceService.getDailyTotals()
            async let categoryTask = FinanceService.getCategoryReport(startDate: start, endDate: end)
            let (loadedTotals, loadedReport) = try await (totalsTask, categoryTask)
            guard loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            dailyTotals = loadedTotals; categoryReport = loadedReport; hasLoaded = true
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }
}

struct FinanceAccountsTab: View {
    @State private var loadRequest = RefreshRequestState()
    @State private var pdfRequest = RefreshRequestState()
    @State private var loadError: String?
    @State private var hasLoaded = false
    @State private var accounts: [CurrentAccountDTO] = []
    @State private var selectedAccount: CurrentAccountDTO?
    @State private var isLoading = true
    @State private var pdfPreview: PDFPreviewItem?
    @State private var errorMessage: String?
    
    var body: some View {
        List(Array(accounts.enumerated()), id: \.offset) { _, account in
            Button(action: {
                selectedAccount = account
            }) {
                HStack {
                    VStack(alignment: .leading) {
                        Text(account.accountName ?? account.customerName ?? "Cari taraf")
                            .font(.headline)
                        Text("Son güncelleme: \(account.lastUpdated ?? "-")")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Text(formatCurrency(account.balance))
                        .font(.headline)
                        .foregroundColor(.orange)
                }
            }
            .foregroundColor(.primary)
        }
        .listStyle(.plain)
        .overlay {
            if isLoading && accounts.isEmpty {
                ProgressView("Cari hesaplar yükleniyor...")
            } else if !hasLoaded && loadError == nil {
                Button("common.retry") { Task { await load() } }
            } else if accounts.isEmpty && loadError == nil {
                ContentUnavailableView("Cari hesap yok", systemImage: "person.crop.circle.badge.exclamationmark")
            }
        }
        .task { await load() }
        .refreshable { await load() }
        .safeAreaInset(edge: .top) { if let loadError { ReadLoadFailureView(message: loadError) { Task { await load() } }.padding() } }
        .onDisappear { loadRequest.invalidate(); pdfRequest.invalidate(); isLoading = false }
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button { Task { await downloadPDF() } } label: { Label("PDF", systemImage: "arrow.down.doc") }
                    .featureGated("ADVANCED_REPORT_EXPORT", showUpgradeHint: true)
            }
        }
        .sheet(item: $pdfPreview) { PDFPreviewSheet(item: $0) }
        .sheet(item: $selectedAccount) { account in
            CurrentAccountHistorySheet(account: account) {
                await load()
            }
        }
        .alert("Cari Hesaplar Yüklenemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tekrar Dene") { Task { await load() } }
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "") }
    }

    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else { isLoading = loadRequest.isLoading; return }
        isLoading = true
        defer { loadRequest.finish(request); isLoading = loadRequest.isLoading }
        do {
            let loaded = try await FinanceService.getCurrentAccounts()
            guard loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            accounts = loaded
            loadError = nil
            hasLoaded = true
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }

    private func downloadPDF() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = pdfRequest.begin(for: snapshot) else { return }
        defer { pdfRequest.finish(request) }
        do {
            let data = try await FinanceService.downloadCurrentAccountsPDF()
            guard pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            pdfPreview = try PDFPreviewItem(data: data, fileName: "acik-cari-hesaplar.pdf", title: "Açık Cari Hesaplar")
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            errorMessage = error.localizedDescription
        }
    }
}

struct CurrentAccountHistorySheet: View {
    @State private var loadRequest = RefreshRequestState()
    @State private var ticketRequest = RefreshRequestState()
    @State private var pdfRequest = RefreshRequestState()
    @State private var loadError: String?
    let account: CurrentAccountDTO
    let onChanged: () async -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var history: CurrentAccountHistoryDTO?
    @State private var isLoading = true
    @State private var showPaySheet = false
    @State private var errorMessage: String?
    @State private var selectedTicket: FieldTicketDTO?
    @State private var pdfPreview: PDFPreviewItem?
    @State private var isOpeningTicket = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    LabeledContent("Cari taraf", value: history?.accountName ?? account.accountName ?? account.customerName ?? "-")
                    LabeledContent("Güncel cari bakiye", value: formatCurrency(history?.currentBalance ?? account.balance))
                }
                Section("Cari hareketleri") {
                    if let loadError { ReadLoadFailureView(message: loadError) { Task { await loadHistory() } } }
                    if isLoading && history == nil {
                        HStack { Spacer(); ProgressView(); Spacer() }
                    } else if history == nil && loadError == nil {
                        Button("common.retry") { Task { await loadHistory() } }
                    } else if let history, history.transactions.isEmpty {
                        ContentUnavailableView("Cari hareket bulunamadı", systemImage: "clock.arrow.circlepath")
                    } else {
                        ForEach(history?.transactions ?? []) { transaction in
                            if transaction.sourceType == "SERVICE_TICKET", transaction.sourceId != nil {
                                Button { Task { await openTicket(transaction) } } label: {
                                    currentAccountTransactionRow(transaction, showsDisclosure: true)
                                }
                                .buttonStyle(.plain)
                                .disabled(isOpeningTicket)
                            } else {
                                currentAccountTransactionRow(transaction)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Cari Geçmişi")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Kapat") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button { showPaySheet = true } label: { Label("Tahsilat Gir", systemImage: "banknote") }
                            .disabled((history?.currentBalance ?? account.balance ?? 0) <= 0)
                            .readOnlyProtected()
                        Button { Task { await downloadStatement() } } label: { Label("Cari Ekstre PDF", systemImage: "arrow.down.doc") }
                    } label: { Image(systemName: "ellipsis.circle") }
                }
            }
            .task { await loadHistory() }
            .refreshable { await loadHistory() }
            .onDisappear { loadRequest.invalidate(); ticketRequest.invalidate(); pdfRequest.invalidate(); isLoading = false; isOpeningTicket = false }
            .sheet(isPresented: $showPaySheet) {
                PayDebtSheet(account: refreshedAccount) {
                    await onChanged()
                    await loadHistory()
                }
            }
            .sheet(item: $selectedTicket) { ticket in
                NavigationStack { TicketDetailView(ticket: ticket, isAdmin: true, onComplete: {}) }
            }
            .sheet(item: $pdfPreview) { PDFPreviewSheet(item: $0) }
            .alert("Cari Geçmişi Yüklenemedi", isPresented: Binding(
                get: { errorMessage != nil },
                set: { if !$0 { errorMessage = nil } }
            )) { Button("Tamam", role: .cancel) { errorMessage = nil } }
            message: { Text(errorMessage ?? "") }
        }
    }

    private var refreshedAccount: CurrentAccountDTO {
        CurrentAccountDTO(
            id: account.id,
            customerId: account.customerId,
            customerName: history?.customerName ?? account.customerName,
            balance: history?.currentBalance ?? account.balance,
            lastUpdated: account.lastUpdated,
            partyId: history?.partyId ?? account.partyId,
            partyType: history?.partyType ?? account.partyType,
            accountName: history?.accountName ?? account.accountName
        )
    }

    private func loadHistory() async {
        guard let accountId = account.id else {
            loadError = "Cari hesap kimliği bulunamadı."
            isLoading = false
            return
        }
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else { isLoading = loadRequest.isLoading; return }
        isLoading = true
        defer { loadRequest.finish(request); isLoading = loadRequest.isLoading }
        do {
            let loaded = try await FinanceService.getCurrentAccountHistory(accountId: accountId)
            guard loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            history = loaded
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }

    private func openTicket(_ transaction: CurrentAccountTransactionDTO) async {
        guard let ticketId = transaction.sourceId else { return }
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = ticketRequest.begin(for: snapshot) else { return }
        isOpeningTicket = true
        defer { ticketRequest.finish(request); isOpeningTicket = ticketRequest.isLoading }
        do {
            let loaded = try await TicketService.getTicket(id: ticketId)
            guard ticketRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            selectedTicket = loaded
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  ticketRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            errorMessage = "İş emri detayı açılamadı: \(error.localizedDescription)"
        }
    }

    private func downloadStatement() async {
        guard let accountId = account.id else { return }
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = pdfRequest.begin(for: snapshot) else { return }
        defer { pdfRequest.finish(request) }
        do {
            let data = try await FinanceService.downloadCurrentAccountStatementPDF(accountId: accountId)
            guard pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            pdfPreview = try PDFPreviewItem(
                data: data,
                fileName: "cari-ekstre-\(accountId).pdf",
                title: "Cari Hesap Ekstresi"
            )
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            errorMessage = error.localizedDescription
        }
    }
}

private func currentAccountTransactionRow(_ transaction: CurrentAccountTransactionDTO, showsDisclosure: Bool = false) -> some View {
    HStack(alignment: .top, spacing: 12) {
        Image(systemName: currentAccountTransactionIcon(transaction.type))
            .foregroundStyle(transaction.amount >= 0 ? Color.orange : Color.green)
            .frame(width: 28, height: 28)
            .background((transaction.amount >= 0 ? Color.orange : Color.green).opacity(0.12))
            .clipShape(Circle())
        VStack(alignment: .leading, spacing: 4) {
            Text(currentAccountTransactionTitle(transaction.type)).font(.subheadline.weight(.semibold))
            Text(transaction.description ?? "Cari hesap hareketi").font(.caption).foregroundStyle(.secondary)
            HStack(spacing: 6) {
                Text(displayFinanceDate(transaction.effectiveDate))
                if let method = transaction.paymentMethod { Text("• \(financePaymentMethodLabel(method))") }
                if let sourceId = transaction.sourceId, transaction.sourceType?.contains("TICKET") == true {
                    Text("• Fiş #\(sourceId)")
                }
            }
            .font(.caption2).foregroundStyle(.secondary)
        }
        Spacer()
        VStack(alignment: .trailing, spacing: 4) {
            Text((transaction.amount >= 0 ? "+" : "") + formatCurrency(transaction.amount))
                .font(.subheadline.weight(.bold))
                .foregroundStyle(transaction.amount >= 0 ? Color.orange : Color.green)
            Text("Bakiye \(formatCurrency(transaction.balanceAfter))")
                .font(.caption2).foregroundStyle(.secondary)
        }
        if showsDisclosure { Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary) }
    }
    .padding(.vertical, 4)
}

private func currentAccountTransactionTitle(_ type: String) -> String {
    switch type {
    case "CHARGE": return "Borç oluştu"
    case "PAYMENT": return "Tahsilat"
    case "DISCOUNT": return "İndirim"
    case "REVERSAL": return "Borç geri alındı"
    default: return "Bakiye düzeltmesi"
    }
}

private func currentAccountTransactionIcon(_ type: String) -> String {
    switch type {
    case "CHARGE": return "plus"
    case "PAYMENT": return "banknote"
    case "DISCOUNT": return "percent"
    case "REVERSAL": return "arrow.uturn.backward"
    default: return "slider.horizontal.3"
    }
}

private func financePaymentMethodLabel(_ method: String) -> String {
    switch method {
    case "CASH": return "Nakit"
    case "CREDIT_CARD": return "Kart"
    case "CURRENT_ACCOUNT": return "Cari"
    default: return method
    }
}

private func displayFinanceDate(_ value: String) -> String {
    let input = DateFormatter(); input.locale = Locale(identifier: "en_US_POSIX"); input.dateFormat = "yyyy-MM-dd"
    let output = DateFormatter(); output.locale = Locale(identifier: "tr_TR"); output.dateFormat = "dd.MM.yyyy"
    return input.date(from: value).map(output.string) ?? value
}

struct FinanceReportsTab: View {
    @State private var loadRequest = RefreshRequestState()
    @State private var pdfRequest = RefreshRequestState()
    @State private var loadError: String?
    @State private var archives: [MonthlySummaryDTO] = []
    @State private var downloadingMonth: String?
    @State private var pdfPreview: PDFPreviewItem?
    @State private var errorMessage: String?
    @State private var isLoading = true
    
    var body: some View {
        List(archives) { archive in
            DisclosureGroup {
                VStack(spacing: 8) {
                    reportLine("Satış / Ciro", archive.totalIncome, .green)
                    if (archive.totalDiscounts ?? 0) > 0 {
                        reportLine("İskonto (cirodan düşülmüş)", archive.totalDiscounts, .orange)
                    }
                    reportLine("Cariye Aktarılan", archive.currentAccountTransferred, .orange)
                    reportLine("Peşin / Kart Tahsilatı", archive.cashCardCollections, .green)
                    reportLine("Eski Cariden Tahsilat", archive.currentAccountCollections, .green)
                    reportLine("Toplam Tahsilat", archive.totalCollected, .green)
                    Divider()
                    reportLine("Servis Doğrudan Maliyeti", archive.serviceDirectCost, .red)
                    reportLine("Diğer Faaliyet Giderleri", archive.otherOperatingExpenses, .red)
                    reportLine("Toplam Kârlılık Gideri", archive.totalProfitExpenses, .red)
                    reportLine("Aylık Faaliyet Kâr / Zarar", archive.netProfit, (archive.netProfit ?? 0) >= 0 ? .green : .red)
                    reportLine("Dönem Sonu Birikimli Kâr / Zarar", archive.closingCumulativeProfit, (archive.closingCumulativeProfit ?? 0) >= 0 ? .green : .red)
                    Button { Task { await download(month: archive.period ?? "") } } label: {
                        if downloadingMonth == archive.period { ProgressView() } else { Label("PDF Raporunu Aç", systemImage: "arrow.down.doc") }
                    }
                    .disabled(archive.period == nil)
                    .buttonStyle(.bordered)
                }
                .padding(.vertical, 8)
            } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(archive.displayPeriod ?? archive.period ?? "Ay").font(.headline)
                    Text("Aylık faaliyet sonucu: \(formatCurrency(archive.netProfit))").font(.caption).foregroundStyle((archive.netProfit ?? 0) >= 0 ? .green : .red)
                }
            }
        }
        .overlay { if isLoading && archives.isEmpty { ProgressView("Raporlar yükleniyor...") } }
        .safeAreaInset(edge: .top) { if let loadError { ReadLoadFailureView(message: loadError) { Task { await load() } }.padding() } }
        .task { await load() }
        .refreshable { await load() }
        .onDisappear { loadRequest.invalidate(); pdfRequest.invalidate(); isLoading = false; downloadingMonth = nil }
        .sheet(item: $pdfPreview) { item in
            PDFPreviewSheet(item: item)
        }
        .alert("Rapor İşlemi Başarısız", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tekrar Dene") { Task { await load() } }
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "") }
    }

    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = loadRequest.begin(for: snapshot) else { isLoading = loadRequest.isLoading; return }
        isLoading = true
        defer { loadRequest.finish(request); isLoading = loadRequest.isLoading }
        do {
            let loaded = try await FinanceService.getMonthlyArchives()
            guard loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            archives = loaded
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  loadRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }
    
    private func download(month: String) async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = pdfRequest.begin(for: snapshot) else { return }
        downloadingMonth = month
        defer { pdfRequest.finish(request); if !pdfRequest.isLoading { downloadingMonth = nil } }
        do {
            let data = try await FinanceService.downloadMonthlyPDF(month: month)
            guard pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            pdfPreview = try PDFPreviewItem(
                data: data,
                fileName: "finans-\(month).pdf",
                title: "Aylık Finans Raporu"
            )
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  pdfRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            errorMessage = error.localizedDescription
        }
    }

    private func reportLine(_ title: String, _ value: Double?, _ color: Color) -> some View {
        HStack { Text(title).font(.caption); Spacer(); Text(formatCurrency(value)).font(.caption.weight(.semibold)).foregroundStyle(color) }
    }
}

struct AddExpenseSheet: View {
    let date: Date
    let expense: ExpenseDTO?
    let onSaved: () async -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var amount = ""
    @State private var description = ""
    @State private var category = ExpenseCategory.other
    @State private var treatment = FinancialTreatment.operatingExpense
    @State private var selectedDate: Date
    @State private var selection:PhotosPickerItem?
    @State private var receipt:Data?
    @State private var reading=false
    @State private var preview:UIImage?
    @State private var submissionId = UUID()
    @State private var isSaving = false
    @State private var errorMessage: String?
    
    init(date: Date = Date(), expense: ExpenseDTO? = nil, onSaved: @escaping () async -> Void) {
        self.date = date
        self.expense = expense
        self.onSaved = onSaved
        _selectedDate = State(initialValue: parseFinanceDate(expense?.date) ?? date)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Tutar", text: $amount)
                    .keyboardType(.decimalPad)
                TextField("Açıklama", text: $description)
                if expense == nil {
                    PhotosPicker(selection:$selection,matching:.images){Label(receipt == nil ? "Fiş görseli ekle (isteğe bağlı)" : "Fiş görselini değiştir",systemImage:"paperclip")}
                    if reading {ProgressView("Görsel hazırlanıyor…")}
                    if let receipt,let image=UIImage(data:receipt){Image(uiImage:image).resizable().scaledToFit().frame(maxHeight:180);Button("Görseli kaldır"){selection=nil;self.receipt=nil}}
                } else if expense?.hasReceipt == true,let id=expense?.id {
                    Button("Fiş görselini aç"){Task{do{let photo:ReceiptImage=try await NetworkManager.shared.get("/api/finance/expenses/\(id)/receipt");preview=UIImage(data:photo.image)}catch{errorMessage=error.localizedDescription}}}
                    if let preview {Image(uiImage:preview).resizable().scaledToFit()}
                }
                DatePicker("Gider tarihi", selection: $selectedDate, displayedComponents: .date)
                Picker("Kategori", selection: $category) {
                    ForEach(ExpenseCategory.allCases, id: \.self) { cat in
                        Text(cat.label).tag(cat)
                    }
                }
                Picker("Muhasebe etkisi", selection: $treatment) {
                    ForEach(FinancialTreatment.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                Section {
                    Text(treatment == .cashOnly ? "Bu işlem kasayı etkiler ancak faaliyet kârından düşmez." : treatment == .serviceDirectExpense ? "Bu gider servislerin doğrudan maliyetinde gösterilir." : "Bu gider faaliyet kârından düşer.")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .pusulaKeyboardDismissal()
            .navigationTitle("Gider Ekle")
            .interactiveDismissDisabled(isSaving)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("İptal") { dismiss() }.disabled(isSaving) }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Kaydet") {
                        Task { await save() }
                    }
                    .disabled(isSaving || reading || (selection != nil && receipt == nil) || parsedAmount <= 0 || !parsedAmount.isFinite
                              || description.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .alert("Gider Kaydedilemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
                Button("Tamam", role: .cancel) { errorMessage = nil }
            } message: { Text(errorMessage ?? "") }
        }
        .task(id:selection){let item=selection;receipt=nil;reading=item != nil;guard let item else{return}
            do{guard let raw=try await item.loadTransferable(type:Data.self) else{throw NetworkError.invalidResponse}
                let bytes=try await Task.detached{try preparedServicePhotoData(raw:raw)}.value
                guard !Task.isCancelled else{return};guard bytes.count<=2*1024*1024 else{throw NetworkError.invalidResponse};receipt=bytes
            }catch{if !Task.isCancelled{errorMessage="Görsel okunamadı. Daha küçük bir fotoğraf seçin.";selection=nil}}
            if !Task.isCancelled{reading=false}
        }.onAppear {
            guard let expense else { return }
            amount = String(expense.amount); description = expense.description
            category = ExpenseCategory(rawValue: expense.category) ?? .other
            treatment = FinancialTreatment(rawValue: expense.financialTreatment ?? "") ?? .operatingExpense
        }
    }

    private var parsedAmount: Double {
        Double(amount.replacingOccurrences(of: ",", with: ".")) ?? 0
    }

    private func save() async {
        PusulaKeyboard.dismiss()
        guard !isSaving else { return }
        guard parsedAmount.isFinite, parsedAmount > 0,
              !description.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        isSaving = true
        defer { isSaving = false }
        let value = ExpenseDTO(id: expense?.id, amount: parsedAmount, description: description, date: financeDate(selectedDate), category: category.rawValue, fixedExpenseId: expense?.fixedExpenseId, paymentMethod: expense?.paymentMethod, financialTreatment: treatment.rawValue)
        do {
            if expense == nil {
                if let receipt {let _:ExpenseDTO=try await NetworkManager.shared.post("/api/finance/expense-entries",body:ExpenseSubmission(expense:value,fixedExpenseId:value.fixedExpenseId,image:receipt),idempotencyKey:submissionId)}
                else {_ = try await FinanceService.addExpense(value, requestId: submissionId)}
            } else {
                _ = try await FinanceService.updateExpense(value)
            }
            await onSaved()
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

struct PayDebtSheet: View {
    let account: CurrentAccountDTO
    let onPaid: () async -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var payment = ""
    @State private var discount = ""
    @State private var collectionDate = Date()
    @State private var paymentMethod = FinancePaymentMethod.cash
    @State private var notes = ""
    @State private var isPaying = false
    @State private var errorMessage: String?
    
    var body: some View {
        NavigationStack {
            Form {
                Section {
                    LabeledContent("Cari taraf", value: account.accountName ?? account.customerName ?? "-")
                    LabeledContent("Bakiye", value: formatCurrency(account.balance))
                }
                TextField("Tahsilat", text: $payment).keyboardType(.decimalPad)
                TextField("İndirim", text: $discount).keyboardType(.decimalPad)
                DatePicker("Tahsilat tarihi", selection: $collectionDate, displayedComponents: .date)
                Picker("Ödeme yöntemi", selection: $paymentMethod) {
                    ForEach(FinancePaymentMethod.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                TextField("Tahsilat notu", text: $notes, axis: .vertical)
            }
            .pusulaKeyboardDismissal()
            .navigationTitle("Borç Tahsilatı")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("İptal") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Tahsil Et") {
                        Task { await payDebt() }
                    }
                    .disabled(isPaying || parsedPayment <= 0)
                    .readOnlyProtected()
                }
            }
            .alert("Tahsilat Kaydedilemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
                Button("Tamam", role: .cancel) { errorMessage = nil }
            } message: { Text(errorMessage ?? "") }
        }
    }

    private var parsedPayment: Double {
        Double(payment.replacingOccurrences(of: ",", with: ".")) ?? 0
    }

    private func payDebt() async {
        PusulaKeyboard.dismiss()
        guard let accountId = account.id else {
            errorMessage = "Cari hesap kimliği bulunamadı."
            return
        }
        isPaying = true
        defer { isPaying = false }
        do {
            _ = try await FinanceService.payDebt(
                accountId: accountId,
                paymentAmount: parsedPayment,
                discount: Double(discount.replacingOccurrences(of: ",", with: ".")) ?? 0,
                collectionDate: financeDate(collectionDate),
                paymentMethod: paymentMethod.rawValue,
                notes: notes.isEmpty ? nil : notes
            )
            await onPaid()
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

private func financeMetric(_ title: String, value: Double?, color: Color) -> some View {
    VStack(spacing: 6) {
        Text(title).font(.caption).foregroundStyle(.secondary)
        Text(formatCurrency(value))
            .font(.subheadline.weight(.bold))
            .foregroundColor(color)
    }
    .frame(maxWidth: .infinity)
    .padding(.vertical, 14)
    .background(PusulaTheme.raisedSurface)
    .overlay {
        RoundedRectangle(cornerRadius: PusulaTheme.radius)
            .stroke(PusulaTheme.border, lineWidth: 1)
    }
    .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
}

private func sectionCard<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
    VStack(alignment: .leading, spacing: 10) {
        Text(title).font(.subheadline.weight(.semibold))
        VStack(spacing: 8) { content() }
    }
    .frame(maxWidth: .infinity, alignment: .leading)
    .pusulaCard()
}
