import SwiftUI

private enum ProposalStatusFilter: String, CaseIterable, Identifiable {
    case all = "ALL"
    case draft = "DRAFT"
    case sent = "SENT"
    case approved = "APPROVED"
    case rejected = "REJECTED"

    var id: String { rawValue }

    var title: String {
        switch self {
        case .all: return "Tümü"
        case .draft: return "Taslak"
        case .sent: return "Gönderildi"
        case .approved: return "Onaylandı"
        case .rejected: return "Reddedildi"
        }
    }
}

struct ProposalView: View {
    @State private var proposals: [ProposalDTO] = []
    @State private var customers: [CustomerDTO] = []
    @State private var searchText = ""
    @State private var selectedStatus = ProposalStatusFilter.all
    @State private var refreshRequest = RefreshRequestState()
    @State private var hasLoaded = false
    @State private var loadError: String?
    @State private var editingProposal: ProposalDTO?
    @State private var showCreate = false
    @State private var proposalPendingConversion: ProposalDTO?
    @State private var downloadingPDFId: Int?
    @State private var convertingProposalId: Int?
    @State private var pdfPreview: PDFPreviewItem?
    @State private var errorMessage: String?
    
    private var filtered: [ProposalDTO] {
        proposals.filter { proposal in
            let matchesStatus = selectedStatus == .all ||
                proposal.status?.uppercased() == selectedStatus.rawValue
            guard matchesStatus else { return false }

            let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !query.isEmpty else { return true }
            return (proposal.title ?? "").localizedCaseInsensitiveContains(query) ||
                (proposal.customerName ?? "").localizedCaseInsensitiveContains(query) ||
                (proposal.preparedByName ?? "").localizedCaseInsensitiveContains(query) ||
                (proposal.id.map { String($0) } ?? "").localizedCaseInsensitiveContains(query)
        }
    }
    
    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                TextField("Teklif ara...", text: $searchText)
            }
            .padding(10)
            .background(Color(.systemGray6))
            .clipShape(RoundedRectangle(cornerRadius: 10))
            .padding(.horizontal)
            .padding(.top)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(ProposalStatusFilter.allCases) { status in
                        Button {
                            withAnimation(.easeInOut(duration: 0.15)) {
                                selectedStatus = status
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Text(status.title)
                                Text("\(proposalCount(for: status))")
                                    .font(.caption2.weight(.bold))
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(
                                        selectedStatus == status
                                            ? Color.white.opacity(0.22)
                                            : Color.secondary.opacity(0.12)
                                    )
                                    .clipShape(Capsule())
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(selectedStatus == status ? Color.white : Color.primary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(selectedStatus == status ? PusulaTheme.accent : Color(.systemGray6))
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal)
                .padding(.vertical, 10)
            }
            
            List {
                if let loadError {
                    Section {
                        ReadLoadFailureView(message: loadError, identifier: "proposals.load") {
                            Task { await load() }
                        }
                        .disabled(refreshRequest.isLoading)
                        if hasLoaded { Text("common.cached_records").font(.caption).foregroundStyle(.secondary) }
                    }
                }
                ForEach(filtered) { proposal in
                    proposalRow(proposal)
                }
            }
            .listStyle(.plain)
            .overlay {
                if refreshRequest.isLoading && !hasLoaded {
                    ProgressView("common.loading")
                } else if hasLoaded && loadError == nil && filtered.isEmpty {
                    ContentUnavailableView(
                        "Teklif bulunamadı", systemImage: "doc.text.magnifyingglass",
                        description: Text("Aramayı veya durum kategorisini değiştirin.")
                    )
                    .allowsHitTesting(false)
                }
            }
            .refreshable { await load() }
        }
        .pusulaKeyboardDismissal()
        .navigationTitle("Teklifler")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(action: { showCreate = true }) { Image(systemName: "plus") }
                    .readOnlyProtected()
            }
        }
        .task { await load() }
        .onDisappear { refreshRequest.invalidate() }
        .sheet(isPresented: $showCreate) {
            ProposalEditorSheet(proposal: nil, customers: customers) { await load() }
        }
        .sheet(item: $editingProposal) { proposal in
            ProposalEditorSheet(proposal: proposal, customers: customers) { await load() }
        }
        .sheet(item: $pdfPreview) { item in
            PDFPreviewSheet(item: item)
        }
        .confirmationDialog(
            "Teklif işe dönüştürülsün mü?",
            isPresented: Binding(
                get: { proposalPendingConversion != nil },
                set: { if !$0 { proposalPendingConversion = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("İş Emri Oluştur") {
                guard let proposal = proposalPendingConversion else { return }
                proposalPendingConversion = nil
                Task { await convert(proposal) }
            }
            Button("Vazgeç", role: .cancel) {
                proposalPendingConversion = nil
            }
        } message: {
            Text("Teklif onaylanacak ve yeni bir servis iş emri oluşturulacak. Bu işlem yalnızca bir kez yapılabilir.")
        }
        .alert("Hata", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "") }
    }
    
    private func proposalRow(_ proposal: ProposalDTO) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(proposal.title ?? "Teklif")
                    .font(.headline)
                Spacer()
                Text(proposalStatusLabel(proposal.status))
                    .font(.caption.weight(.semibold))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .foregroundStyle(proposalStatusColor(proposal.status))
                    .background(proposalStatusColor(proposal.status).opacity(0.12))
                    .clipShape(Capsule())
            }
            
            Text(proposal.customerName ?? "Müşteri")
                .font(.subheadline)
                .foregroundStyle(.secondary)

            Label(proposal.preparedByName ?? "Hazırlayan bilgisi yok", systemImage: "signature")
                .font(.caption)
                .foregroundStyle(.secondary)
            
            Text(proposalMoney(proposal.totalPrice))
                .font(.title3.weight(.bold))
                .foregroundColor(PusulaTheme.accent)
            
            Divider()

            HStack(spacing: 10) {
                Button {
                    editingProposal = proposal
                } label: {
                    Label("Düzenle", systemImage: "pencil")
                        .frame(maxWidth: .infinity)
                        .frame(minHeight: 36)
                }
                .buttonStyle(.bordered)
                .readOnlyProtected()

                Button {
                    Task { await downloadPDF(proposal) }
                } label: {
                    HStack(spacing: 6) {
                        if downloadingPDFId == proposal.id {
                            ProgressView().controlSize(.small)
                        } else {
                            Image(systemName: "doc.richtext")
                        }
                        Text(downloadingPDFId == proposal.id ? "Açılıyor…" : "PDF")
                    }
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: 36)
                }
                .buttonStyle(.bordered)
                .disabled(proposal.id == nil || downloadingPDFId != nil)
            }

            Button {
                proposalPendingConversion = proposal
            } label: {
                HStack(spacing: 8) {
                    if convertingProposalId == proposal.id {
                        ProgressView().controlSize(.small)
                    } else {
                        Image(systemName: conversionAllowed(proposal) ? "arrow.trianglehead.branch" : "checkmark.circle")
                    }
                    Text(conversionButtonTitle(proposal))
                }
                .frame(maxWidth: .infinity)
                .frame(minHeight: 40)
            }
            .buttonStyle(.bordered)
            .tint(conversionAllowed(proposal) ? .green : .secondary)
            .disabled(!conversionAllowed(proposal) || convertingProposalId != nil)
            .readOnlyProtected()
        }
        .padding(.vertical, 8)
    }
    
    @MainActor
    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = refreshRequest.begin(for: snapshot) else { return }
        defer { refreshRequest.finish(request) }
        do {
            async let proposalRequest = ProposalService.getProposals(authToken: snapshot.token)
            async let customerRequest = CustomerService.getCustomers(authToken: snapshot.token)
            let (loadedProposals, loadedCustomers) = try await (proposalRequest, customerRequest)
            try Task.checkCancellation()
            guard refreshRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            proposals = loadedProposals
            customers = loadedCustomers.sorted {
                $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending
            }
            hasLoaded = true
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  refreshRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }

    private func proposalCount(for status: ProposalStatusFilter) -> Int {
        guard status != .all else { return proposals.count }
        return proposals.lazy.filter { $0.status?.uppercased() == status.rawValue }.count
    }
    
    private func downloadPDF(_ proposal: ProposalDTO) async {
        guard let id = proposal.id else { return }
        downloadingPDFId = id
        defer { downloadingPDFId = nil }
        do {
            let data = try await ProposalService.downloadPDF(id: id)
            pdfPreview = try PDFPreviewItem(
                data: data,
                fileName: "teklif-\(id).pdf",
                title: "Teklif #\(id)"
            )
        } catch {
            errorMessage = error.localizedDescription
        }
    }
    
    private func convert(_ proposal: ProposalDTO) async {
        guard let id = proposal.id, conversionAllowed(proposal) else { return }
        convertingProposalId = id
        defer { convertingProposalId = nil }
        do {
            _ = try await ProposalService.convertToJob(id: id)
            await load()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func conversionAllowed(_ proposal: ProposalDTO) -> Bool {
        guard proposal.id != nil else { return false }
        let status = proposal.status?.uppercased() ?? "DRAFT"
        return status != "APPROVED" && status != "REJECTED"
    }

    private func conversionButtonTitle(_ proposal: ProposalDTO) -> String {
        if convertingProposalId == proposal.id { return "İş Emri Oluşturuluyor…" }
        return conversionAllowed(proposal) ? "İşe Dönüştür" : "İşe Dönüştürülemez"
    }
}

private func proposalStatusLabel(_ status: String?) -> String {
    switch status?.uppercased() {
    case "DRAFT": return "Taslak"
    case "SENT": return "Gönderildi"
    case "APPROVED": return "Onaylandı"
    case "REJECTED": return "Reddedildi"
    default: return status ?? "Taslak"
    }
}

private func proposalStatusColor(_ status: String?) -> Color {
    switch status?.uppercased() {
    case "SENT": return .blue
    case "APPROVED": return .green
    case "REJECTED": return .red
    default: return .orange
    }
}

private func proposalMoney(_ amount: Decimal?) -> String {
    (amount ?? 0).formatted(.currency(code: "TRY").locale(Locale(identifier: "tr_TR")))
}

struct ProposalEditorSheet: View {
    let proposal: ProposalDTO?
    let customers: [CustomerDTO]
    let onSaved: () async -> Void
    
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var note = ""
    @State private var selectedCustomerId: Int?
    @State private var customerSearch = ""
    @State private var itemDescription = ""
    @State private var kind = "LABOR"
    @State private var months = ""
    @State private var provider = "SERVICE"
    @State private var sourceId: Int?
    @State private var catalogue: [QuoteChoice] = []
    @State private var recentServices: [String] = []
    @State private var quantity = "1"
    @State private var unitPrice = ""
    @State private var devicePrice = PriceDraft()
    @State private var items: [ProposalItemDraft] = []
    @State private var editingItemId: UUID?
    @State private var isSaving = false
    @State private var errorMessage: String?

    private var subtotal: Decimal {
        items.reduce(0) { $0 + $1.totalPrice }
    }

    private var taxRate: Decimal {
        proposal?.taxRate ?? 20
    }

    private var discount: Decimal {
        proposal?.discount ?? 0
    }

    private var taxAmount: Decimal {
        ProposalItemDraft.tax(on: subtotal, rate: taxRate)
    }

    private var total: Decimal {
        subtotal + taxAmount - discount
    }

    private var selectedCustomer: CustomerDTO? {
        customers.first { $0.id == selectedCustomerId }
    }

    private var filteredCustomers: [CustomerDTO] {
        let query = customerSearch.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return [] }

        return customers.filter {
            $0.name.localizedCaseInsensitiveContains(query) ||
            ($0.phone ?? "").localizedCaseInsensitiveContains(query) ||
            ($0.address ?? "").localizedCaseInsensitiveContains(query)
        }.sorted {
            $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending
        }
    }

    private var hasCustomerSearchQuery: Bool {
        !customerSearch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
    
    var body: some View {
        NavigationStack {
            Form {
                TextField("Başlık", text: $title)
                Section("Müşteri") {
                    if customers.isEmpty {
                        ContentUnavailableView(
                            "Müşteri Bulunamadı",
                            systemImage: "person.crop.circle.badge.exclamationmark",
                            description: Text("Teklif oluşturmadan önce bir müşteri kaydı ekleyin.")
                        )
                    } else if let selectedCustomer {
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
                    } else {
                        HStack {
                            Image(systemName: "magnifyingglass")
                                .foregroundStyle(.secondary)
                            TextField("Ad, telefon veya adres ara", text: $customerSearch)
                                .textInputAutocapitalization(.words)
                        }

                        if hasCustomerSearchQuery && filteredCustomers.isEmpty {
                            ContentUnavailableView(
                                "Müşteri bulunamadı",
                                systemImage: "person.crop.circle.badge.questionmark",
                                description: Text("Arama ifadesini değiştirerek tekrar deneyin.")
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
                                            if let phone = customer.phone, !phone.isEmpty {
                                                Text(phone)
                                            }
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
                                Text("İlk 8 sonuç gösteriliyor. Diğer müşteriler için aramayı daraltın.")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                TextField("Not", text: $note, axis: .vertical)
                Section(editingItemId == nil ? "Yeni Kalem" : "Kalemi Düzenle") {
                    Picker("Kalem türü", selection: Binding(get:{kind},set:{kind=$0;sourceId=nil;itemDescription="";unitPrice="";devicePrice=PriceDraft();catalogue=[]})){
                        if kind=="UNKNOWN"{Text("Tür seçin").tag("UNKNOWN")}
                        Text("İşçilik / hizmet").tag("LABOR"); Text("Parça").tag("PART"); Text("Cihaz").tag("DEVICE")
                    }
                    if kind=="LABOR" {
                        Menu("Önceki hizmetlerden seç"){ForEach(recentServices,id:\.self){name in Button(name){itemDescription=name}}}.disabled(recentServices.isEmpty)
                            .task {recentServices=(try? await NetworkManager.shared.get("/api/proposals/labor-catalog")) ?? []}
                    }
                    if kind == "PART" || kind == "DEVICE" {
                        Menu(itemDescription.isEmpty ? "Katalogdan seç" : itemDescription) {
                            ForEach(catalogue) { choice in
                                Button(choice.label) {
                                    sourceId = choice.id
                                    itemDescription = choice.name
                                    unitPrice = PriceDraft.text(choice.price)
                                    devicePrice = PriceDraft(fx: choice.fx, lira: choice.price)
                                }
                            }
                        }
                        .task(id:kind) {
                            let requested=kind
                            do {
                                let choices:[QuoteChoice]
                                if requested=="PART" {choices=try await TicketService.getInventory().map{QuoteChoice(id:$0.id,name:$0.partName,price:Decimal(string:String($0.sellPrice ?? 0)) ?? 0)}}
                                else {
                                    let devices:[QuoteDevice] = try await NetworkManager.shared.get("/api/commercial-devices")
                                    choices = devices.map { device in
                                        QuoteChoice(id: device.id, name: device.brand + " " + device.model,
                                            price: device.sellingPrice ?? 0,
                                            fx: device.sellingFx)
                                    }
                                }
                                if !Task.isCancelled && kind==requested {catalogue=choices}
                            } catch {if !Task.isCancelled {errorMessage=error.localizedDescription}}
                        }
                    }
                    TextField("Garanti süresi (ay, isteğe bağlı)",text:$months).keyboardType(.numberPad)
                    if (Int(months) ?? 0)>0 {Picker("Garanti sağlayıcısı",selection:$provider){Text("Servis").tag("SERVICE");Text("Üretici").tag("MANUFACTURER")}}
                    TextField("Açıklama", text: $itemDescription).disabled(kind != "LABOR")
                    TextField("Adet", text: $quantity).keyboardType(.numberPad)
                    if kind == "DEVICE" {
                        DevicePriceInput(title: "Birim fiyat", draft: $devicePrice)
                    } else {
                        TextField("Birim fiyat (TL)", text: $unitPrice).keyboardType(.decimalPad)
                    }

                    Button(editingItemId == nil ? "Kalem Ekle" : "Değişiklikleri Uygula") {
                        addOrUpdateItem()
                    }
                    .disabled(itemDescription.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                    if editingItemId != nil {
                        Button("Düzenlemeyi İptal", role: .cancel) {
                            resetItemEditor()
                        }
                    }
                }

                Section("Teklif Kalemleri (\(items.count))") {
                    if items.isEmpty {
                        Text("Henüz ürün veya hizmet eklenmedi.")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(items) { item in
                            Button {
                                beginEditing(item)
                            } label: {
                                HStack(alignment: .top, spacing: 12) {
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(item.description)
                                            .foregroundStyle(.primary)
                                        if let fx = item.unitFx, fx.currency != "TRY" {
                                            Text("\(item.quantity) × \(fx.display()) = \(fx.display(quantity: item.quantity))")
                                                .font(.caption)
                                            Text("1 \(fx.currency) = \(fx.rateText) TL")
                                                .font(.caption).foregroundStyle(.secondary)
                                        } else {
                                            Text("\(item.quantity) × \(proposalMoney(item.unitPrice))")
                                                .font(.caption).foregroundStyle(.secondary)
                                        }
                                    }
                                    Spacer()
                                    Text(proposalMoney(item.totalPrice))
                                        .fontWeight(.semibold)
                                        .foregroundStyle(PusulaTheme.accent)
                                }
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                        .onDelete(perform: deleteItems)
                    }
                }

                Section("Toplam") {
                    LabeledContent("Ara toplam", value: proposalMoney(subtotal))
                    if taxRate != 0 {
                        LabeledContent("KDV (%\(taxRate.formatted()))", value: proposalMoney(taxAmount))
                    }
                    if discount != 0 {
                        LabeledContent("İndirim", value: "−\(proposalMoney(discount))")
                    }
                    LabeledContent("Genel toplam") {
                        Text(proposalMoney(total))
                            .fontWeight(.bold)
                            .foregroundStyle(PusulaTheme.accent)
                    }
                }
            }
            .pusulaKeyboardDismissal()
            .navigationTitle(proposal == nil ? "Yeni Teklif" : "Teklif Düzenle")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("İptal") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Kaydet") { Task { await save() } }
                        .disabled(selectedCustomerId == nil || items.isEmpty || editingItemId != nil || isSaving)
                        .readOnlyProtected()
                }
            }
            .onAppear {
                title = proposal?.title ?? ""
                note = proposal?.note ?? ""
                selectedCustomerId = proposal?.customerId
                items = (proposal?.items ?? []).map(ProposalItemDraft.init)
            }
            .alert("Teklif Kaydedilemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
                Button("Tamam", role: .cancel) { errorMessage = nil }
            } message: { Text(errorMessage ?? "") }
        }
    }

    private func addOrUpdateItem() {
        PusulaKeyboard.dismiss()
        let description = itemDescription.trimmingCharacters(in: .whitespacesAndNewlines)
        guard (kind=="LABOR" || sourceId != nil), let term=Int(months.isEmpty ? "0":months),(0...600).contains(term) else {errorMessage="Katalog seçimini ve garanti süresini kontrol edin.";return}
        guard !description.isEmpty else {
            errorMessage = "Kalem açıklaması boş bırakılamaz."
            return
        }
        guard let qty = Int(quantity), qty > 0 else {
            errorMessage = "Adet sıfırdan büyük olmalıdır."
            return
        }
        let fx = kind == "DEVICE" ? devicePrice.price : nil
        let lira = kind == "DEVICE" ? fx?.lira : RetailInput.unitPrice(unitPrice)
        guard let lira else {
            errorMessage = "Birim fiyatı ve döviz kurunu kontrol edin."
            return
        }
        let price = lira

        if let editingItemId,
           let index = items.firstIndex(where: { $0.id == editingItemId }) {
            items[index].description = description
            items[index].quantity = qty
            items[index].unitPrice = price
            items[index].unitFx = fx
            items[index].kind=kind;items[index].sourceId=sourceId;items[index].months=term;items[index].provider=provider
        } else {
            items.append(
                ProposalItemDraft(
                    proposalItemId: nil,
                    description: description,
                    quantity: qty,
                    unitCost: nil,
                    unitPrice: price,kind:kind,sourceId:sourceId,months:term,provider:provider,unitFx:fx
                )
            )
        }
        resetItemEditor()
    }

    private func beginEditing(_ item: ProposalItemDraft) {
        editingItemId = item.id
        kind=item.kind ?? (item.sourceId==nil ? "UNKNOWN":"PART");sourceId=item.sourceId;months=String(item.months ?? 0);provider=item.provider ?? "SERVICE"
        itemDescription = item.description
        quantity = String(item.quantity)
        unitPrice = PriceDraft.text(item.unitPrice)
        devicePrice = PriceDraft(fx: item.unitFx, lira: item.unitPrice)
    }

    private func resetItemEditor() {
        editingItemId = nil
        kind="LABOR";sourceId=nil;months="";provider="SERVICE"
        devicePrice = PriceDraft()
        itemDescription = ""
        quantity = "1"
        unitPrice = ""
    }

    private func deleteItems(at offsets: IndexSet) {
        let deletedIds = offsets.map { items[$0].id }
        items.remove(atOffsets: offsets)
        if let editingItemId, deletedIds.contains(editingItemId) {
            resetItemEditor()
        }
    }
    
    private func save() async {
        PusulaKeyboard.dismiss()
        guard let selectedCustomerId else {
            errorMessage = "Lütfen teklif için bir müşteri seçin."
            return
        }
        guard !items.isEmpty else {
            errorMessage = "Teklife en az bir ürün veya hizmet ekleyin."
            return
        }
        let proposalItems = items.map(\.dto)
        let dto = ProposalDTO(
            id: proposal?.id,
            companyId: proposal?.companyId,
            customerId: selectedCustomerId,
            customerName: customers.first(where: { $0.id == selectedCustomerId })?.name,
            preparedById: proposal?.preparedById,
            preparedByName: proposal?.preparedByName,
            status: proposal?.status ?? "DRAFT",
            validUntil: proposal?.validUntil,
            note: note.nilIfEmpty,
            title: title.nilIfEmpty,
            taxRate: proposal?.taxRate ?? 20,
            discount: proposal?.discount ?? 0,
            subtotal: subtotal,
            taxAmount: taxAmount,
            totalPrice: total,
            items: proposalItems
        )
        isSaving = true
        defer { isSaving = false }
        do {
            if let id = proposal?.id {
                _ = try await ProposalService.updateProposal(id: id, proposal: dto)
            } else {
                _ = try await ProposalService.createProposal(dto)
            }
            await onSaved()
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

private struct QuoteChoice: Identifiable {
    let id: Int
    let name: String
    let price: Decimal
    var fx: FxPrice? = nil
    var label: String { name + (fx.map { " · " + $0.display() } ?? "") }
}
private extension String {
    var nilIfEmpty: String? {
        trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : self
    }
}
