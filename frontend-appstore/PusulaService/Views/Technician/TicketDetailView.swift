import SwiftUI

private struct ManualWarrantyRow:View {
    let ticketId:Int; let parts:[UsedPartDTO]; @State private var usedPartId:Int? = nil; let saved:(FieldTicketDTO) async -> Void
    init(ticketId:Int, parts:[UsedPartDTO], saved:@escaping (FieldTicketDTO) async -> Void){self.ticketId=ticketId;self.parts=parts;self.saved=saved}
    @State private var show = false
    @State private var busy = false
    @State private var kind = "DEVICE"
    @State private var name = ""
    @State private var serial = ""
    @State private var provider = "SERVICE"
    @State private var months = ""
    @State private var validationMessage = ""
    @State private var key=UUID()
    var body:some View {
        Button("Parça, cihaz veya işçilik garantisi kaydet"){show=true}
            .sheet(isPresented:$show){
                NavigationStack {Form{
                    Text("Bu kayıt stok, tahsilat veya cari bakiyeyi değiştirmez. Garanti fişin tamamlanma tarihinden başlar.")
                    Picker("Tür",selection:$kind){Text("Cihaz").tag("DEVICE");Text("Parça").tag("PART");Text("İşçilik").tag("LABOR")}.onChange(of:kind){ _,k in if k=="LABOR"{provider="SERVICE";serial=""} }
                    if kind=="PART" {
                        Picker("Fişte kullanılan parça",selection:$usedPartId){Text("Seçin").tag(nil as Int?);ForEach(parts){p in Text(p.partName).tag(p.id)}}
                    } else {TextField(kind=="LABOR" ? "Yapılan işçilik" : "Ürün / model",text:$name)}
                    if kind != "LABOR" {TextField("Seri numarası (isteğe bağlı)",text:$serial)}
                    Picker("Sağlayıcı",selection:$provider){Text("Servis").tag("SERVICE");if kind != "LABOR" {Text("Üretici").tag("MANUFACTURER")}}
                    TextField("Garanti (ay)",text:$months).keyboardType(.numberPad)
                    if !validationMessage.isEmpty { Text(validationMessage) }
                    Button(busy ? "Kaydediliyor…" : "Garantiyi kaydet") {
                        Task { await saveWarranty() }
                    }.disabled(busy)
                }.navigationTitle("Garanti kaydı").toolbar{Button("Kapat"){show=false}.disabled(busy)}}
            }
    }
    @MainActor
    private func saveWarranty() async {
        guard !busy else { return }
        let title = kind=="PART" ? (parts.first { $0.id != nil && $0.id==usedPartId }?.partName ?? "") : name
        guard let term = Int(months), (1...600).contains(term),
              !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            validationMessage = "Ürün adı ve 1–600 ay arasında süre girin."
            return
        }
        busy = true
        defer { busy = false }
        do {
            let body = WarrantyRequest(kind: kind, description: title, serial: kind=="LABOR" ? "" : serial,
                                       provider: kind=="LABOR" ? "SERVICE" : provider, months: term, usedPartId: kind=="PART" ? usedPartId : nil)
            let ticket: FieldTicketDTO = try await NetworkManager.shared.put(
                "/api/tickets/\(ticketId)/warranties/\(key.uuidString)", body: body)
            await saved(ticket)
            show = false
            name = ""
            serial = ""
            months = ""
            validationMessage = ""
            key = UUID()
        } catch {
            validationMessage = error.localizedDescription
        }
    }
}

private struct QuoteUseRow: View {
    let line:TicketQuoteLine; let editable:Bool
    let save:(Int,String,Bool) async throws -> Void
    @State private var editing = false
    @State private var busy = false
    @State private var free = false
    @State private var count = ""
    @State private var serial = ""
    @State private var failure = ""
    var body:some View {
        VStack(alignment:.leading,spacing:5) {
            Text((line.kind=="DEVICE" ? "Cihaz" : line.kind=="PART" ? "Parça" : "İşçilik")+" · "+line.description).font(.headline)
            if line.used != nil {Text(line.amount,format:.currency(code:"TRY")).font(.caption)}
            Text("Planlanan: \(line.planned) · Kullanılan: \(line.used.map(String.init) ?? "Onay bekliyor")").font(.caption)
            if editable {Button("Kullanımı doğrula"){count=String(line.used ?? line.planned);serial=line.serials ?? "";free=line.covered;editing=true}}
        }.sheet(isPresented:$editing){
            NavigationStack {Form{
                Text(line.description)
                TextField("Kullanılan adet",text:$count).keyboardType(.numberPad)
                if line.kind=="DEVICE"{TextField("Seri numaraları (virgülle, isteğe bağlı)",text:$serial)}
                Toggle("Garanti kapsamında ücretsiz",isOn:$free)
                if !failure.isEmpty{Text(failure).foregroundStyle(.red)}
                Button(busy ? "Kaydediliyor…" : "Onayla"){
                    guard let n=Int(count),(0...line.planned).contains(n) else{failure="Kullanılan adet geçersiz.";return}
                    busy=true;Task {defer{busy=false};do{try await save(n,serial,free);editing=false;failure=""}catch{failure=error.localizedDescription}}
                }.disabled(busy)
            }.navigationTitle("Kullanım onayı").toolbar{Button("Kapat"){editing=false}.disabled(busy)}}
        }
    }
}

@MainActor
struct TicketDetailView: View {
    let ticket: FieldTicketDTO
    var isAdmin: Bool = false
    var technicians: [TechnicianDTO] = []
    let onComplete: () async -> Void
    let onCollected: ((FieldTicketDTO) -> Void)?
    
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var navigation = AppNavigation.shared
    @State private var partsState = TicketDetailSectionState<UsedPartDTO>()
    @State private var timelineState = TicketDetailSectionState<AuditLogDTO>()
    @State private var notesState = TicketDetailSectionState<TechnicianNoteDTO>()
#if DEBUG
    // Only supplied by the offline simulator harness; never establishes a session.
    var testLoaders: TicketDetailTestLoaders?
    var collectionTestLoaders: CollectionTestLoaders?
#endif
    @State private var newTechnicianNote = ""
    @State private var noteSubmission = TechnicianNoteSubmissionState()
    @State private var isImportantTechnicianNote = false
    @State private var showScanner = false
    @State private var showPartPicker = false
    @State private var editingPart: UsedPartDTO?
    @State private var partPendingDeletion: UsedPartDTO?
    @State private var showCollection = false
    @State private var completedCollection: FieldTicketDTO?
    @State private var collectionSession: AuthenticatedSessionSnapshot?
    @State private var showSignature = false
    @State private var showPhotos = false
    @State private var showReschedule = false
    @State private var isAddingPart = false
    @State private var isMutatingPart = false
    @State private var isGeneratingPDF = false
    @State private var pdfPreview: PDFPreviewItem?
    @State private var isUpdatingTicket = false
    @State private var showCancelConfirmation = false
    @State private var showFollowUpConfirmation = false
    @State private var operationMessage: String?
    @State private var errorMessage: String?
    @State private var currentTicket: FieldTicketDTO

    init(
        ticket: FieldTicketDTO,
        isAdmin: Bool = false,
        technicians: [TechnicianDTO] = [],
        onCollected: ((FieldTicketDTO) -> Void)? = nil,
        onComplete: @escaping () async -> Void
    ) {
        self.ticket = ticket
        self.isAdmin = isAdmin
        self.technicians = technicians
        self.onComplete = onComplete
        self.onCollected = onCollected
        _currentTicket = State(initialValue: ticket)
    }
    
    private var isEditable: Bool {
        currentTicket.statusEnum != .completed && currentTicket.statusEnum != .cancelled
    }

    private var isSavingTechnicianNote: Bool { noteSubmission.isSubmitting }

    private var usedParts: [UsedPartDTO] {
        get { partsState.items }
        nonmutating set { partsState.updateVisibleItems(newValue) }
    }

    private var timeline: [AuditLogDTO] { timelineState.items }

    private var technicianNotes: [TechnicianNoteDTO] {
        get { notesState.items }
        nonmutating set { notesState.updateVisibleItems(newValue) }
    }

    private var availableOperationalStatuses: [TicketStatus] {
        if isAdmin {
            return [.pending, .assigned, .inProgress].filter {
                $0 != .assigned || currentTicket.assignedTechnicianId != nil
            }
        }
        return currentTicket.statusEnum == .assigned ? [.inProgress] : []
    }
    
    var totalPartsValue: Double {
        usedParts.reduce(NSDecimalNumber(decimal: currentTicket.quotePartsTotal ?? 0).doubleValue) { $0 + $1.totalPrice }
    }
    
    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                heroCard.guideTourTarget("ticket-schedule")
                customerCard.guideTourTarget("ticket-customer").guideTourTarget("customer-contact")
                
                if let kind=currentTicket.jobType { Text("İş türü: "+JobKindPicker.title(kind)).frame(maxWidth:.infinity,alignment:.leading) }
                if let desc = currentTicket.description, !desc.isEmpty {
                    infoCard(title: "İş Açıklaması", icon: "doc.text", content: desc)
                }

                if let privateNote = currentTicket.technicianPrivateNote, !privateNote.isEmpty {
                    infoCard(title: "Teknisyene Özel Not", icon: "lock.fill", content: privateNote)
                }

                statusSection.guideTourTarget("ticket-status")

                if let progressReasonTitle {
                    VStack(alignment: .leading, spacing: 8) {
                        Label(progressReasonTitle, systemImage: "clock.badge.exclamationmark")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.orange)
                        if let note = currentTicket.workProgressNote, !note.isEmpty {
                            Text(note).font(.body).foregroundStyle(.secondary)
                        }
                        if let scheduleText { Text("Yeni randevu: \(scheduleText)").font(.caption.weight(.medium)) }
                        Button("İşe Devam Et") { Task { await resumeTicket() } }
                            .buttonStyle(.bordered)
                            .disabled(isUpdatingTicket)
                            .readOnlyProtected()
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .pusulaCard()
                }

                if let operationMessage {
                    Label(operationMessage, systemImage: "checkmark.circle.fill")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.green)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                
                if let lines=currentTicket.quoteLines, !lines.isEmpty {
                    VStack(alignment:.leading,spacing:12) {
                        Text("Tekliften aktarılan kalemler").font(.headline)
                        ForEach(lines){ line in
                            QuoteUseRow(line:line, editable:isEditable && !SessionManager.shared.isReadOnly && currentTicket.quoteUsageLocked != true) { qty, serials, covered in
                                let updated:FieldTicketDTO = try await NetworkManager.shared.put("/api/tickets/\(ticket.id)/quote-lines/\(line.key)",body:LineUseRequest(used:qty,serials:serials,covered:covered))
                                currentTicket=updated
                            }
                        }
                    }.padding()
                }
                if isEditable && !SessionManager.shared.isReadOnly {
                    MaintenanceTicketButton(ticket: currentTicket) { currentTicket = $0 }
                }
                if isAdmin && currentTicket.statusEnum == .completed && !SessionManager.shared.isReadOnly {
                    ManualWarrantyRow(ticketId:ticket.id, parts:usedParts) { updated in currentTicket=updated;await onComplete() }
                }
                partsSection.guideTourTarget("ticket-parts")
                if currentTicket.statusEnum == .completed { financialSummarySection }
                technicianNotesSection.guideTourTarget("ticket-notes")
                timelineSection.guideTourTarget("ticket-history")
                
                if isEditable {
                    quickActionsGrid
                        .guideTourTarget("ticket-actions")
                        .disabled(isSavingTechnicianNote)
                    primaryActions
                        .disabled(isSavingTechnicianNote)
                } else {
                    secondaryActions
                        .guideTourTarget("ticket-actions")
                }
            }
            .padding()
        }
        .guideTourScrollable()
        .background(PusulaTheme.page)
        .pusulaKeyboardDismissal()
        .navigationTitle("İş Emri #\(ticket.id)")
        .navigationBarTitleDisplayMode(.inline)
        .interactiveDismissDisabled(isSavingTechnicianNote)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("Kapat") { dismiss() }
                    .disabled(isSavingTechnicianNote)
            }
        }
        .task { await loadDetailData() }
        .onAppear { acknowledgeRepeatNotification() }
        .onChange(of: navigation.pendingTicketRequest) { _, _ in acknowledgeRepeatNotification() }
        .sheet(isPresented: $showScanner) {
            BarcodeScannerView { item, quantity, unitPrice in
                Task { await addPart(from: item, quantity: quantity, unitPrice: unitPrice) }
            }
        }
        .sheet(isPresented: $showPartPicker) {
            InventoryPartPickerView { item, quantity, unitPrice in
                Task { await addPart(from: item, quantity: quantity, unitPrice: unitPrice) }
            }
        }
        .sheet(item: $editingPart) { part in
            UsedPartEditorSheet(part: part) { quantity, unitPrice in
                try await updatePart(part, quantity: quantity, unitPrice: unitPrice)
            }
        }
        .sheet(isPresented: $showCollection, onDismiss: finishCollectionPresentation) {
            collectionView
        }
        .sheet(isPresented: $showSignature) {
            SignatureView(ticketId: ticket.id)
        }
        .sheet(isPresented: $showPhotos) {
            NavigationStack {
                ServicePhotoView(ticketId: ticket.id)
            }
        }
        .sheet(isPresented: $showReschedule) {
            RescheduleTicketSheet(ticket: currentTicket) { updated in
                currentTicket = updated
                operationMessage = "İş emri yeniden planlandı."
                Task {
                    await loadTimeline()
                    await onComplete()
                }
            }
        }
        .sheet(item: $pdfPreview) { item in
            PDFPreviewSheet(item: item)
        }
        .alert("Hata", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: {
            Text(errorMessage ?? "")
        }
        .confirmationDialog("Servis fişi iptal edilsin mi?", isPresented: $showCancelConfirmation, titleVisibility: .visible) {
            Button("Servis Fişini İptal Et", role: .destructive) {
                Task { await cancelTicket() }
            }
            Button("Vazgeç", role: .cancel) {}
        } message: {
            Text("Kullanılan parçalar stoğa geri alınacak, işlem geçmişine kaydedilecek ve teknisyen tarafından yapıldığında yöneticiye bildirilecek.")
        }
        .confirmationDialog("Takip kaydı oluşturulsun mu?", isPresented: $showFollowUpConfirmation, titleVisibility: .visible) {
            Button("Takip Kaydı Oluştur") {
                Task { await createFollowUp() }
            }
            Button("Vazgeç", role: .cancel) {}
        }
        .confirmationDialog(
            "Kullanılan parça silinsin mi?",
            isPresented: Binding(
                get: { partPendingDeletion != nil },
                set: { if !$0 { partPendingDeletion = nil } }
            ),
            titleVisibility: .visible,
            presenting: partPendingDeletion
        ) { part in
            Button("Parçayı Sil", role: .destructive) {
                Task { await deletePart(part) }
            }
            Button("Vazgeç", role: .cancel) { partPendingDeletion = nil }
        } message: { part in
            Text("\(part.partName) kaydı kaldırılacak ve kullanılan miktar stoğa geri eklenecek.")
        }
    }

    private var collectionView: CollectionView {
        var view = CollectionView(
            ticket: currentTicket,
            partsTotal: CollectionPricing.round(usedParts.reduce(currentTicket.quotePartsTotal ?? Decimal.zero) { sum, part in
                sum + (Decimal(string: String(part.quantityUsed)) ?? 0)
                    * (Decimal(string: String(part.sellingPriceSnapshot)) ?? 0)
            }),
            onComplete: { completed in
                currentTicket = completed
                completedCollection = completed
                collectionSession = SessionManager.shared.authenticatedSnapshot
            }
        )
#if DEBUG
        view.testLoaders = collectionTestLoaders
#endif
        return view
    }

    private func finishCollectionPresentation() {
        guard let completed = completedCollection else { return } // Cancel keeps the detail open.
        completedCollection = nil
        if let onCollected {
            onCollected(completed) // Owner patches its list and owns the refresh task.
        } else {
            // Customer/finance details also close without waiting for a read.
            let expectedSession = collectionSession
            dismiss()
            Task {
                guard let expectedSession, SessionManager.shared.isCurrent(expectedSession) else { return }
                await onComplete()
            }
        }
        collectionSession = nil
    }

    private func acknowledgeRepeatNotification() {
        guard !GuideReadOnlyGate.shared.isActive else { return }
        guard let request = navigation.pendingTicketRequest,
              request.ticketId == ticket.id,
              navigation.ticketQueue.matches(request, companyId: SessionManager.shared.companyId)
        else { return }
        navigation.acknowledgeTicket(request)
    }
    
    private var heroCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Servis fişi #\(ticket.id)")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.secondary)
            Text(currentTicket.customerName ?? "Müşteri")
                .font(.title2.weight(.bold))
            Label(currentTicket.statusEnum.displayName, systemImage: currentTicket.statusEnum.iconName)
                .font(.caption.weight(.semibold))
                .foregroundStyle(.secondary)
            if let schedule = scheduleText {
                Label(schedule, systemImage: "calendar.badge.clock")
                    .font(.subheadline.weight(.semibold))
                    .foregroundColor(PusulaTheme.accent)
            }
            if totalPartsValue > 0 {
                Text(formatCurrency(totalPartsValue))
                    .font(.headline)
                    .foregroundColor(PusulaTheme.accent)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pusulaCard()
    }
    
    private var customerCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Label("Müşteri", systemImage: "person.crop.circle")
                .font(.subheadline.weight(.semibold))
            
            if let phone = currentTicket.customerPhone, !phone.isEmpty {
                HStack {
                    Label(phone, systemImage: "phone.fill")
                        .font(.subheadline)
                    Spacer()
                    if let phoneURL = URL(string: "tel:\(phone)") {
                        Link(destination: phoneURL) {
                            Image(systemName: "phone.circle.fill")
                                .font(.title2)
                                .foregroundColor(.green)
                        }
                    }
                }
            }
            
            if let address = currentTicket.customerAddress, !address.isEmpty {
                Button(action: { openMaps(address: address) }) {
                    HStack(alignment: .top) {
                        Image(systemName: "mappin.and.ellipse")
                            .foregroundColor(.red)
                        Text(address)
                            .font(.subheadline)
                            .foregroundStyle(.primary)
                            .multilineTextAlignment(.leading)
                        Spacer()
                        Image(systemName: "arrow.up.right")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            
            if isAdmin, !technicians.isEmpty, isEditable {
                Menu {
                    ForEach(technicians) { tech in
                        Button(tech.fullName ?? "Teknisyen") {
                            Task { await assign(techId: tech.id) }
                        }
                    }
                } label: {
                    Label(currentTicket.assignedTechnicianName ?? "Teknisyen Seç", systemImage: "person.badge.plus")
                        .font(.subheadline.weight(.medium))
                        .foregroundColor(PusulaTheme.accent)
                }
                .readOnlyProtected()
            }
            
            if currentTicket.hasOutstandingBalance {
                HStack {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundColor(.orange)
                    Text("Geçmiş Cari Borç: \(formatCurrency(currentTicket.customerBalance))")
                        .font(.subheadline.weight(.semibold))
                        .foregroundColor(.orange)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(.orange.opacity(0.12))
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }
        }
        .pusulaCard()
    }

    private var statusSection: some View {
        HStack(spacing: 12) {
            Label("Durum", systemImage: currentTicket.statusEnum.iconName)
                .font(.subheadline.weight(.semibold))
            Spacer()

            if isEditable {
                Menu {
                    if !availableOperationalStatuses.isEmpty {
                        ForEach(availableOperationalStatuses, id: \.self) { status in
                            Button {
                                Task { await updateStatus(status) }
                            } label: {
                                Label(status.displayName, systemImage: status.iconName)
                            }
                            .disabled(status == currentTicket.statusEnum)
                        }
                        Divider()
                    }
                    Button(role: .destructive) {
                        showCancelConfirmation = true
                    } label: {
                        Label("İş Emrini İptal Et", systemImage: "xmark.circle")
                    }
                } label: {
                    HStack(spacing: 6) {
                        if isUpdatingTicket { ProgressView().controlSize(.small) }
                        Text(currentTicket.statusEnum.displayName)
                        Image(systemName: "chevron.up.chevron.down")
                            .font(.caption2)
                    }
                    .font(.subheadline.weight(.medium))
                }
                .disabled(isUpdatingTicket)
                .readOnlyProtected()
            } else {
                Text(currentTicket.statusEnum.displayName)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)
            }
        }
        .pusulaCard()
    }
    
    private func infoCard(title: String, icon: String, content: String) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(title, systemImage: icon)
                .font(.subheadline.weight(.semibold))
            Text(content)
                .font(.body)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pusulaCard()
    }
    
    private var partsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Label("Kullanılan Parçalar", systemImage: "shippingbox")
                    .font(.subheadline.weight(.semibold))
                    .accessibilityIdentifier("ticket.parts.heading")
                Spacer()
                if isEditable {
                    Menu {
                        Button { showPartPicker = true } label: {
                            Label("Listeden Seç", systemImage: "magnifyingglass")
                        }
                        Button { showScanner = true } label: {
                            Label("Barkod Okut", systemImage: "barcode.viewfinder")
                        }
                    } label: {
                        Label("Parça Ekle", systemImage: "plus.circle")
                            .font(.caption.weight(.semibold))
                    }
                    .readOnlyProtected()
                    .disabled(isAddingPart || !partsState.isLoaded)
                }
            }
            
            sectionLoadFeedback(partsState, title: "ticket.detail.parts.load_failed", id: "ticket.parts") {
                Task { await loadParts() }
            }
            if partsState.showsEmpty {
                Text((currentTicket.quoteLines ?? []).isEmpty ? LocalizedStringKey("ticket.detail.parts.empty") : LocalizedStringKey("Teklif dışında eklenmiş parça yok."))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.vertical, 8)
                    .accessibilityIdentifier("ticket.parts.empty")
            } else if !usedParts.isEmpty {
                ForEach(usedParts) { part in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(part.partName)
                                .font(.subheadline.weight(.medium))
                            Text("\(formatCurrency(part.sellingPriceSnapshot)) × \(formatQuantity(part.quantityUsed)) \(unitLabel(part.unitOfMeasure))")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text(formatCurrency(part.totalPrice))
                            .font(.subheadline.weight(.semibold))
                        if isEditable {
                            Menu {
                                Button { editingPart = part } label: {
                                    Label("Düzenle", systemImage: "pencil")
                                }
                                Button(role: .destructive) { partPendingDeletion = part } label: {
                                    Label("Sil", systemImage: "trash")
                                }
                            } label: {
                                Text("İşlemler")
                                    .font(.caption.weight(.semibold))
                                    .frame(minWidth: 44, minHeight: 44)
                                    .accessibilityLabel("\(part.partName) için işlemler")
                            }
                            .disabled(isMutatingPart || !partsState.isLoaded)
                            .readOnlyProtected()
                        }
                    }
                    Divider()
                }
                
                HStack {
                    Text("Parça Toplamı")
                        .font(.subheadline.weight(.bold))
                    Spacer()
                    Text(formatCurrency(totalPartsValue))
                        .font(.headline.weight(.bold))
                        .foregroundColor(PusulaTheme.accent)
                }
            }
        }
        .pusulaCard()
    }

    private var timelineSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Label("İşlem Geçmişi", systemImage: "clock.arrow.circlepath")
                    .font(.subheadline.weight(.semibold))
                    .accessibilityIdentifier("ticket.timeline.heading")
                Spacer()
                if !timeline.isEmpty {
                    Text("\(timeline.count) kayıt")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            sectionLoadFeedback(timelineState, title: "ticket.detail.timeline.load_failed", id: "ticket.timeline") {
                Task { await loadTimeline() }
            }
            if timelineState.showsEmpty {
                Text("ticket.detail.timeline.empty")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .accessibilityIdentifier("ticket.timeline.empty")
            } else if !timeline.isEmpty {
                ForEach(Array(timeline.enumerated()), id: \.offset) { index, log in
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: timelineIcon(log.actionType))
                            .foregroundStyle(PusulaTheme.accent)
                            .frame(width: 22)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(log.description ?? actionLabel(log.actionType))
                                .font(.subheadline.weight(.medium))
                            HStack(spacing: 5) {
                                if let user = log.userName, !user.isEmpty { Text(user) }
                                if let date = formattedTimelineDate(log.timestamp) { Text(date) }
                            }
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        }
                    }

                    if index < timeline.count - 1 { Divider() }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pusulaCard()
    }

    private var financialSummarySection: some View {
        VStack(alignment: .leading, spacing: 10) {
            let partsTotal = currentTicket.partsTotal ?? (partsState.isLoaded ? totalPartsValue : nil)
            let fallbackInvoiceTotal = partsTotal.flatMap { parts in
                currentTicket.laborFee.map { parts + $0 }
            }
            Label("Ücret ve Tahsilat Özeti", systemImage: "creditcard")
                .font(.subheadline.weight(.semibold))
            financialRow("Kullanılan malzemeler", partsTotal, id: "ticket.financial.parts")
            financialRow("İşçilik / servis", currentTicket.laborFee, id: "ticket.financial.labor")
            if let discount = currentTicket.discountAmount, discount > 0 {
                financialRow("Ara toplam", (currentTicket.invoiceTotal ?? fallbackInvoiceTotal ?? 0) + discount, id: "ticket.financial.subtotal")
                financialRow("İskonto", -discount, id: "ticket.financial.discount")
            }
            Divider()
            financialRow("Fiş toplamı", currentTicket.invoiceTotal ?? fallbackInvoiceTotal, id: "ticket.financial.invoice", emphasized: true)
            financialRow("Müşteriden tahsil edilen", currentTicket.collectedAmount, id: "ticket.financial.collected", color: .green)
            if let amount = currentTicket.billingPartyAmount, amount > 0 {
                financialRow("\(currentTicket.billingPartyName ?? "Kurum") carisine aktarılan", amount, id: "ticket.financial.institutionDebt", color: .orange)
            }
            let customerDebt = max(0, (currentTicket.outstandingAmount ?? 0) - (currentTicket.billingPartyAmount ?? 0))
            if customerDebt > 0 { financialRow("Müşteri carisine aktarılan", customerDebt, id: "ticket.financial.customerDebt", color: .orange) }
        }
        .pusulaCard()
    }

    private func financialRow(_ title: String, _ amount: Double?, id: String, emphasized: Bool = false, color: Color = .primary) -> some View {
        HStack {
            Text(title).font(emphasized ? .subheadline.weight(.semibold) : .subheadline)
            Spacer()
            Text(amount.map(formatCurrency) ?? String(localized: "ticket.detail.amount_unavailable"))
                .font(emphasized ? .headline : .subheadline.weight(.semibold)).foregroundStyle(color)
                .accessibilityIdentifier(id)
        }
    }

    private var technicianNotesSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Label("Teknisyen Notları", systemImage: "note.text")
                .font(.subheadline.weight(.semibold))
                .accessibilityIdentifier("ticket.notes.heading")
            sectionLoadFeedback(notesState, title: "ticket.detail.notes.load_failed", id: "ticket.notes") {
                Task { await loadTechnicianNotes() }
            }
            if notesState.showsEmpty {
                Text(currentTicket.statusEnum == .completed
                     ? LocalizedStringKey("ticket.detail.notes.completed_empty")
                     : LocalizedStringKey("ticket.detail.notes.empty"))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .accessibilityIdentifier("ticket.notes.empty")
            } else if !technicianNotes.isEmpty {
                ForEach(technicianNotes) { note in
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 5) {
                            Text(note.authorName).font(.caption.weight(.semibold))
                            if note.important {
                                Label("Önemli", systemImage: "exclamationmark.circle.fill")
                                    .font(.caption2.weight(.semibold)).foregroundStyle(.orange)
                            }
                        }
                        Text(note.content).font(.subheadline)
                    }
                    Divider()
                }
            }
            if isEditable {
                TextField("Yeni teknisyen notu", text: $newTechnicianNote, axis: .vertical)
                    .lineLimit(3...8)
                    .textFieldStyle(.roundedBorder)
                    .disabled(!noteSubmission.canEdit)
                    .accessibilityIdentifier("ticket.notes.input")
                if !SessionManager.shared.isAdmin {
                    Toggle("Yöneticiye önemli olarak bildir", isOn: $isImportantTechnicianNote)
                        .font(.caption).tint(.orange)
                        .disabled(!noteSubmission.canEdit)
                }
                if noteSubmission.showsRetry {
                    Text("ticket.notes.save_unconfirmed")
                        .font(.caption).foregroundStyle(.orange)
                        .accessibilityIdentifier("ticket.notes.unconfirmed")
                }
                Button {
                    Task { await saveTechnicianNote() }
                } label: {
                    if isSavingTechnicianNote { ProgressView() }
                    else { Label(noteSubmission.showsRetry ? LocalizedStringKey("ticket.detail.retry") : LocalizedStringKey("ticket.notes.add"),
                                 systemImage: noteSubmission.showsRetry ? "arrow.clockwise" : "plus") }
                }
                .disabled(newTechnicianNote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                          || isSavingTechnicianNote || (!notesState.isLoaded && !noteSubmission.showsRetry))
                .accessibilityIdentifier("ticket.notes.submit")
                .readOnlyProtected()
            }
        }
        .pusulaCard()
    }

    private var scheduleText: String? {
        guard let start = TicketFilters.parseBusinessDate(currentTicket.scheduledDate) else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "tr_TR")
        formatter.timeZone = TimeZone(identifier: "Europe/Istanbul")
        formatter.dateFormat = "d MMMM EEEE, HH:mm"
        var value = formatter.string(from: start)
        if let end = TicketFilters.parseBusinessDate(currentTicket.scheduledEndDate) {
            formatter.dateFormat = "HH:mm"
            value += "–\(formatter.string(from: end))"
        }
        return value
    }

    private var progressReasonTitle: String? {
        switch currentTicket.workProgressReason {
        case "PART_PENDING": return "İşlemde · Parça Bekleniyor"
        case "CUSTOMER_AVAILABILITY": return "İşlemde · Müşteri Uygunluğu Bekleniyor"
        case "CUSTOMER_APPROVAL": return "İşlemde · Müşteri Onayı Bekleniyor"
        case "EXTERNAL_SUPPORT": return "İşlemde · Harici Destek Bekleniyor"
        case "RESCHEDULED": return "İşlemde · Yeniden Planlandı"
        case "OTHER": return "İşlemde · Diğer"
        default: return nil
        }
    }
    
    private var quickActionsGrid: some View {
        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
            actionTile("Parça Seç", icon: "magnifyingglass", color: PusulaTheme.accent) { showPartPicker = true }
                .disabled(!partsState.isLoaded || isAddingPart)
            actionTile("Barkod Okut", icon: "barcode.viewfinder", color: PusulaTheme.accent) { showScanner = true }
                .disabled(!partsState.isLoaded || isAddingPart)
            actionTile("Görseller", icon: "photo.on.rectangle", color: PusulaTheme.accent) { showPhotos = true }
            actionTile("İmza", icon: "pencil.tip.crop.circle", color: PusulaTheme.accent) { showSignature = true }
            if currentTicket.assignedTechnicianId != nil {
                actionTile("Yeniden Planla", icon: "calendar.badge.clock", color: .orange) { showReschedule = true }
            }
            actionTile("PDF", icon: "doc.richtext", color: .orange) { Task { await generatePDF() } }
                .disabled(isGeneratingPDF)
        }
    }
    
    private var primaryActions: some View {
        VStack(spacing: 10) {
            Button(action: { PusulaKeyboard.dismiss(); showCollection = true }) {
                Label("Servisi Tamamla & Tahsilat", systemImage: "checkmark.circle.fill")
                    .frame(maxWidth: .infinity)
                    .frame(minHeight: PusulaTheme.controlHeight)
                    .font(.headline)
            }
            .background(PusulaTheme.accent)
            .foregroundColor(.white)
            .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
            .readOnlyProtected()
            .disabled(!partsState.isLoaded || isAddingPart || isMutatingPart)

        }
    }
    
    private var secondaryActions: some View {
        VStack(spacing: 10) {
            Button { showPhotos = true } label: {
                Label("Servis Görselleri", systemImage: "photo.on.rectangle.angled")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
            }
            .buttonStyle(.bordered)
            .readOnlyProtected()

            Button(action: { Task { await generatePDF() } }) {
                Label(isGeneratingPDF ? "PDF Hazırlanıyor..." : "Servis Formu PDF", systemImage: "doc.richtext")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
            }
            .buttonStyle(.borderedProminent)
            .tint(.orange)
            .disabled(isGeneratingPDF)

            if isAdmin && currentTicket.statusEnum == .completed {
                Button { showFollowUpConfirmation = true } label: {
                    Label("Takip / Garanti Kaydı", systemImage: "arrow.clockwise.circle")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .disabled(isUpdatingTicket)
                .readOnlyProtected()
            }
        }
    }
    
    private func actionTile(_ title: String, icon: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.title3)
                    .foregroundColor(color)
                Text(title)
                    .font(.caption.weight(.medium))
                    .foregroundColor(.primary)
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
        .readOnlyProtected()
    }
    
    @ViewBuilder
    private func sectionLoadFeedback<Item>(
        _ state: TicketDetailSectionState<Item>, title: LocalizedStringKey,
        id: String, retry: @escaping () -> Void
    ) -> some View {
        if state.phase == .idle || state.isLoading {
            HStack(spacing: 8) {
                ProgressView()
                Text("ticket.detail.loading").font(.caption).foregroundStyle(.secondary)
            }
            .accessibilityIdentifier("\(id).loading")
        } else if state.phase == .cancelled {
            VStack(alignment: .leading, spacing: 8) {
                Text("ticket.detail.interrupted").font(.caption).foregroundStyle(.secondary)
                Button(action: retry) { Label("ticket.detail.retry", systemImage: "arrow.clockwise") }
                    .buttonStyle(.bordered)
                    .accessibilityIdentifier("\(id).retry")
            }
        } else if let failure = state.failure {
            VStack(alignment: .leading, spacing: 8) {
                Label(title, systemImage: "exclamationmark.triangle")
                    .font(.subheadline.weight(.medium)).foregroundStyle(.orange)
                    .accessibilityIdentifier("\(id).error")
                Text(LocalizedStringKey(failure.messageKey))
                    .font(.caption).foregroundStyle(.secondary)
                if !state.items.isEmpty {
                    Text("ticket.detail.cached_records")
                        .font(.caption).foregroundStyle(.secondary)
                }
                Button(action: retry) {
                    Label("ticket.detail.retry", systemImage: "arrow.clockwise")
                }
                .buttonStyle(.bordered)
                .accessibilityIdentifier("\(id).retry")
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func loadSection<Item>(
        _ state: Binding<TicketDetailSectionState<Item>>,
        fetch: @MainActor (String?) async throws -> [Item]
    ) async {
        guard let request = state.wrappedValue.beginLoading() else { return }
        let snapshot = SessionManager.shared.authenticatedSnapshot
        do {
            let items = try await fetch(snapshot?.token)
            guard !Task.isCancelled, isDetailSessionCurrent(snapshot) else {
                state.wrappedValue.cancel(request: request)
                return
            }
            state.wrappedValue.succeed(items, request: request)
        } catch {
            if Task.isCancelled || TicketDetailLoadFailure.isCancellation(error) || !isDetailSessionCurrent(snapshot) {
                state.wrappedValue.cancel(request: request)
            } else {
                state.wrappedValue.fail(TicketDetailLoadFailure(error: error), request: request)
            }
        }
    }

    private func isDetailSessionCurrent(_ snapshot: AuthenticatedSessionSnapshot?) -> Bool {
#if DEBUG
        if testLoaders != nil { return true }
#endif
        guard let snapshot else { return false }
        return SessionManager.shared.isCurrent(snapshot)
    }

    private func loadParts() async {
        guard !isAddingPart, !isMutatingPart else { return }
        await loadSection($partsState) { token in
#if DEBUG
            if let testLoaders { return try await testLoaders.parts() }
#endif
            guard let token else { throw NetworkError.unauthorized }
            return try await TicketService.getUsedParts(ticketId: ticket.id, authToken: token)
        }
    }

    private func loadDetailData() async {
        async let partsRequest: Void = loadParts()
        async let timelineRequest: Void = loadTimeline()
        async let notesRequest: Void = loadTechnicianNotes()
        _ = await (partsRequest, timelineRequest, notesRequest)
    }

    private func loadTechnicianNotes() async {
        guard !isSavingTechnicianNote else { return }
        await loadSection($notesState) { token in
#if DEBUG
            if let testLoaders { return try await testLoaders.notes() }
#endif
            guard let token else { throw NetworkError.unauthorized }
            return try await TicketService.getTechnicianNotes(ticketId: ticket.id, authToken: token)
        }
    }

    private func saveTechnicianNote() async {
        PusulaKeyboard.dismiss()
        let content = newTechnicianNote.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !content.isEmpty, !isSavingTechnicianNote, notesState.isLoaded || noteSubmission.showsRetry,
              let snapshot = SessionManager.shared.authenticatedSnapshot else { return }
        guard let intent = noteSubmission.begin(ticketID: ticket.id, sessionRevision: snapshot.revision,
                                                content: content, important: isImportantTechnicianNote) else { return }
        do {
            let saved = try await TicketService.addTechnicianNote(ticketId: intent.ticketID, content: intent.content,
                important: intent.important, requestId: noteSubmission.requestID, authToken: snapshot.token)
            guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else {
                noteSubmission.fail(allowsCorrection: false)
                return
            }
            if !technicianNotes.contains(where: { $0.id == saved.id }) { technicianNotes.append(saved) }
            noteSubmission.succeed()
            newTechnicianNote = ""
            isImportantTechnicianNote = false
        } catch {
            guard SessionManager.shared.isCurrent(snapshot) else {
                noteSubmission.fail(allowsCorrection: false)
                return
            }
            switch error {
            case NetworkError.badRequest, NetworkError.forbidden, NetworkError.unauthorized,
                 NetworkError.quotaExceeded, NetworkError.payloadTooLarge:
                noteSubmission.fail(allowsCorrection: true)
            default:
                noteSubmission.fail(allowsCorrection: false)
            }
            if !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled) {
                errorMessage = error.localizedDescription
            }
        }
    }

    private func loadTimeline() async {
        await loadSection($timelineState) { token in
#if DEBUG
            if let testLoaders { return try await testLoaders.timeline() }
#endif
            guard let token else { throw NetworkError.unauthorized }
            return try await TicketService.getTimeline(ticketId: ticket.id, authToken: token)
        }
    }

    private func actionLabel(_ action: String?) -> String {
        switch action?.uppercased() {
        case "CREATE": return "İş emri oluşturuldu"
        case "UPDATE": return "İş emri güncellendi"
        case "ASSIGN": return "Teknisyen atandı"
        case "COMPLETE": return "Servis tamamlandı"
        case "RESCHEDULE": return "İş yeniden planlandı"
        case "RESUME": return "İşe devam edildi"
        default: return action ?? "İşlem yapıldı"
        }
    }

    private func timelineIcon(_ action: String?) -> String {
        switch action?.uppercased() {
        case "CREATE": return "plus.circle"
        case "ASSIGN": return "person.badge.plus"
        case "COMPLETE": return "checkmark.circle"
        case "RESCHEDULE": return "calendar.badge.clock"
        case "RESUME": return "play.circle"
        default: return "pencil.circle"
        }
    }

    private func formattedTimelineDate(_ value: String?) -> String? {
        guard let value else { return nil }
        let iso = ISO8601DateFormatter()
        iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        guard let date = iso.date(from: value) ?? ISO8601DateFormatter().date(from: value) else { return value }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "tr_TR")
        formatter.dateFormat = "d MMM, HH:mm"
        return formatter.string(from: date)
    }
    
    @MainActor
    private func addPart(from item: InventoryItemDTO, quantity: Double, unitPrice: Double) async {
        guard !isAddingPart, !isMutatingPart, partsState.isLoaded,
              let snapshot = SessionManager.shared.authenticatedSnapshot else { return }
        isAddingPart = true
        errorMessage = nil
        operationMessage = nil
        defer { isAddingPart = false }

        let requestId = UUID().uuidString
        let part = UsedPartDTO(
            id: nil,
            ticketId: ticket.id,
            inventoryId: item.id,
            partName: item.partName,
            quantityUsed: quantity,
            sellingPriceSnapshot: unitPrice,
            unitOfMeasure: item.unitCode,
            sourceVehicleId: nil,
            clientRequestId: requestId
        )
        do {
            let saved = try await TicketService.addUsedPart(ticketId: ticket.id, part: part)
            guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else { return }
            if !usedParts.contains(where: { $0.id == saved.id }) { usedParts.append(saved) }
            operationMessage = "Parça eklendi: \(saved.partName)"
        } catch {
            guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else { return }
            // If the response was interrupted after commit, reconcile from the server
            // before showing an error or encouraging a duplicate retry.
            let refreshed = try? await TicketService.getUsedParts(ticketId: ticket.id, authToken: snapshot.token)
            guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else { return }
            if let refreshed, refreshed.contains(where: { $0.clientRequestId == requestId }) {
                partsState.replaceVerifiedItems(refreshed)
                operationMessage = "Parça eklendi. Bağlantı sonrası liste yenilendi."
            } else {
                errorMessage = error.localizedDescription
            }
        }
    }

    @MainActor
    private func updatePart(_ part: UsedPartDTO, quantity: Double, unitPrice: Double) async throws {
        guard let partId = part.id, !isMutatingPart else { return }
        guard partsState.isLoaded, !isAddingPart,
              let snapshot = SessionManager.shared.authenticatedSnapshot else {
            throw NetworkError.badRequest(String(localized: "ticket.detail.parts.reload_before_edit"))
        }
        isMutatingPart = true
        defer { isMutatingPart = false }

        let request = UsedPartDTO(
            id: part.id,
            ticketId: ticket.id,
            inventoryId: part.inventoryId,
            partName: part.partName,
            quantityUsed: quantity,
            sellingPriceSnapshot: unitPrice,
            unitOfMeasure: part.unitOfMeasure,
            sourceVehicleId: part.sourceVehicleId,
            clientRequestId: part.clientRequestId
        )
        let updated = try await TicketService.updateUsedPart(
            ticketId: ticket.id,
            partId: partId,
            part: request
        )
        guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else { throw CancellationError() }
        if let index = usedParts.firstIndex(where: { $0.id == partId }) {
            usedParts[index] = updated
        }
        operationMessage = "Parça bilgileri güncellendi: \(updated.partName)"
        await loadTimeline()
    }

    @MainActor
    private func deletePart(_ part: UsedPartDTO) async {
        guard let partId = part.id, !isMutatingPart, !isAddingPart, partsState.isLoaded,
              let snapshot = SessionManager.shared.authenticatedSnapshot else { return }
        isMutatingPart = true
        defer {
            isMutatingPart = false
            partPendingDeletion = nil
        }
        do {
            try await TicketService.deleteUsedPart(ticketId: ticket.id, partId: partId)
            guard !Task.isCancelled, SessionManager.shared.isCurrent(snapshot) else { return }
            usedParts.removeAll { $0.id == partId }
            operationMessage = "Parça silindi ve miktar stoğa iade edildi: \(part.partName)"
            await loadTimeline()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
    
    private func assign(techId: Int) async {
        do {
            let updated = try await TicketService.assignTechnician(ticketId: ticket.id, technicianId: techId)
            await MainActor.run {
                currentTicket = updated
                operationMessage = "Teknisyen ataması güncellendi."
            }
            await loadTimeline()
            await onComplete()
        } catch {
            await MainActor.run { errorMessage = error.localizedDescription }
        }
    }

    private func updateStatus(_ status: TicketStatus) async {
        guard status != currentTicket.statusEnum, !isUpdatingTicket else { return }
        isUpdatingTicket = true
        operationMessage = nil
        defer { isUpdatingTicket = false }

        do {
            let updated = try await TicketService.updateStatus(ticketId: ticket.id, status: status)
            currentTicket = updated
            operationMessage = "İş emri durumu güncellendi."
            await loadTimeline()
            await onComplete()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func cancelTicket() async {
        guard !isUpdatingTicket else { return }
        isUpdatingTicket = true
        operationMessage = nil
        defer { isUpdatingTicket = false }

        do {
            let updated = try await TicketService.cancelService(ticketId: ticket.id)
            currentTicket = updated
            partsState.replaceVerifiedItems([])
            operationMessage = "Servis fişi iptal edildi."
            await loadTimeline()
            await onComplete()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func createFollowUp() async {
        guard !isUpdatingTicket else { return }
        isUpdatingTicket = true
        operationMessage = nil
        defer { isUpdatingTicket = false }

        do {
            let followUp = try await TicketService.createFollowUp(ticketId: ticket.id)
            operationMessage = followUp.isWarrantyCall == true
                ? "#\(followUp.id) garanti kaydı oluşturuldu."
                : "#\(followUp.id) takip kaydı oluşturuldu."
            await onComplete()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
    
    private func generatePDF() async {
        guard !isGeneratingPDF else { return }
        isGeneratingPDF = true
        defer { isGeneratingPDF = false }
        do {
            let data = try await TicketService.downloadServiceReportPDF(ticketId: ticket.id)
            pdfPreview = try PDFPreviewItem(
                data: data,
                fileName: "servis-formu-\(ticket.id).pdf",
                title: "Servis Formu #\(ticket.id)"
            )
        } catch {
            errorMessage = error.localizedDescription
        }
    }
    
    private func openMaps(address: String) {
        let encoded = address.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? address
        if let url = URL(string: "http://maps.apple.com/?q=\(encoded)") {
            UIApplication.shared.open(url)
        }
    }

    private func resumeTicket() async {
        guard !isUpdatingTicket else { return }
        isUpdatingTicket = true
        operationMessage = nil
        defer { isUpdatingTicket = false }
        do {
            currentTicket = try await TicketService.resume(ticketId: ticket.id)
            operationMessage = "İşe devam edildi."
            await loadTimeline()
            await onComplete()
        } catch { errorMessage = error.localizedDescription }
    }

    private func formatQuantity(_ value: Double) -> String {
        value.formatted(.number.precision(.fractionLength(0...3)).locale(Locale(identifier: "tr_TR")))
    }

    private func unitLabel(_ unit: String?) -> String {
        switch unit ?? "ADET" {
        case "KG": return "kg"
        case "GRAM": return "gr"
        case "METRE": return "m"
        case "LITRE": return "lt"
        default: return "adet"
        }
    }
}

private struct UsedPartEditorSheet: View {
    let part: UsedPartDTO
    let onSave: (Double, Double) async throws -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var quantityText: String
    @State private var unitPriceText: String
    @State private var isSaving = false
    @State private var errorMessage: String?

    init(part: UsedPartDTO, onSave: @escaping (Double, Double) async throws -> Void) {
        self.part = part
        self.onSave = onSave
        _quantityText = State(initialValue: String(part.quantityUsed))
        _unitPriceText = State(initialValue: String(part.sellingPriceSnapshot))
    }

    private var parsedQuantity: Double? { parseNumber(quantityText) }
    private var parsedUnitPrice: Double? { parseNumber(unitPriceText) }
    private var allowsFractionalQuantity: Bool { (part.unitOfMeasure ?? "ADET") != "ADET" }
    private var isValid: Bool {
        guard let quantity = parsedQuantity, quantity > 0,
              let price = parsedUnitPrice, price >= 0 else { return false }
        return allowsFractionalQuantity || quantity.rounded() == quantity
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Parça") {
                    LabeledContent("Ürün", value: part.partName)
                    LabeledContent("Birim", value: unitDisplayName(part.unitOfMeasure))
                }
                Section("Kullanım") {
                    TextField(allowsFractionalQuantity ? "Kullanılan miktar" : "Adet", text: $quantityText)
                        .keyboardType(allowsFractionalQuantity ? .decimalPad : .numberPad)
                    TextField("Birim satış fiyatı (₺)", text: $unitPriceText)
                        .keyboardType(.decimalPad)
                    if !allowsFractionalQuantity, let quantity = parsedQuantity, quantity.rounded() != quantity {
                        Text("Adet birimli ürünlerde tam sayı girilmelidir.")
                            .font(.caption)
                            .foregroundStyle(.red)
                    }
                }
            }
            .pusulaKeyboardDismissal()
            .navigationTitle("Kullanılan Parçayı Düzenle")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Vazgeç") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Kaydet") { Task { await save() } }
                        .disabled(!isValid || isSaving)
                }
            }
            .alert("Parça Güncellenemedi", isPresented: Binding(
                get: { errorMessage != nil },
                set: { if !$0 { errorMessage = nil } }
            )) {
                Button("Tamam", role: .cancel) { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
        }
        .presentationDetents([.medium, .large])
    }

    @MainActor
    private func save() async {
        PusulaKeyboard.dismiss()
        guard let quantity = parsedQuantity, let unitPrice = parsedUnitPrice, isValid else { return }
        isSaving = true
        defer { isSaving = false }
        do {
            try await onSave(quantity, unitPrice)
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func parseNumber(_ value: String) -> Double? {
        Double(value.replacingOccurrences(of: ",", with: "."))
    }

    private func unitDisplayName(_ unit: String?) -> String {
        switch unit ?? "ADET" {
        case "KG": return "Kilogram"
        case "GRAM": return "Gram"
        case "METRE": return "Metre"
        case "LITRE": return "Litre"
        default: return "Adet"
        }
    }
}

import UIKit
