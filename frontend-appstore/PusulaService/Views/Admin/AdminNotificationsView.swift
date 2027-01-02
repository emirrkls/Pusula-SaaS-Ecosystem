import SwiftUI
import UserNotifications

/// Technicians receive their own support alerts only, never the admin notification feed.
private struct ThreadLink:Identifiable { let id:Int }
struct TechnicianSupportBell:View {
    @Environment(\.scenePhase) private var phase
    @Environment(\.guideTourMode) private var tourMode
    @ObservedObject private var session=SessionManager.shared
    @State private var alerts:[SupportAlertDTO]=[]
    @State private var selection:ThreadLink?
    var body:some View {
        Menu {
            ForEach(alerts) { alert in
                Button("Destek yanıtı · DST-"+String(format:"%06d",alert.ticketId)) {
                    selection=ThreadLink(id:alert.ticketId)
                }
            }
            if alerts.isEmpty { Text("Yeni destek yanıtı yok.") }
        } label: {
            Image(systemName:alerts.isEmpty ? "bell" : "bell.badge.fill")
                .accessibilityLabel("Destek bildirimleri: "+String(alerts.count))
        }
        .sheet(item:$selection,onDismiss:{Task{await refresh()}}){ link in
            NavigationStack {
                SupportCenterView(initialID:link.id)
                    .toolbar { ToolbarItem(placement:.cancellationAction){Button("Kapat"){selection=nil}} }
            }
        }
        .task(id:phase) {
            while phase == .active && !Task.isCancelled && !tourMode {
                await refresh()
                do { try await Task.sleep(for:.seconds(30)) } catch { return }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for:.pusulaAdminNotificationReceived)){ _ in Task{await refresh()} }
        .onChange(of:session.token) { _,_ in alerts=[];selection=nil }
    }
    @MainActor private func refresh() async {
        guard !tourMode,phase == .active,let snapshot=session.authenticatedSnapshot,
              let rows=try? await SupportService.alerts(token:snapshot.token),session.isCurrent(snapshot) else{return}
        var seen=Set<Int>()
        alerts=rows.filter{seen.insert($0.ticketId).inserted}
        UNUserNotificationCenter.current().setBadgeCount(rows.count){ _ in }
    }
}

struct AdminNotificationsView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var notifications: [AdminNotificationDTO] = []
    @State private var refreshRequest = RefreshRequestState()
    @State private var hasLoaded = false
    @State private var loadError: String?
    @State private var errorMessage: String?
    let onChanged: () async -> Void

    var body: some View {
        List {
            if let loadError {
                Section {
                    ReadLoadFailureView(message: loadError, identifier: "notifications.load") {
                        Task { await load() }
                    }
                    .disabled(refreshRequest.isLoading)
                    if hasLoaded { Text("common.cached_records").font(.caption).foregroundStyle(.secondary) }
                }
            }
            ForEach(notifications) { item in
                Group {
                    if item.referenceType=="SUPPORT_TICKET",let id=item.referenceId,id>0 {
                        NavigationLink { SupportCenterView(initialID:id) } label: { notificationRow(item) }
                    } else {
                        Button { open(item) } label: { notificationRow(item) }
                    }
                }
                    .buttonStyle(.plain)
                    .listRowBackground(PusulaTheme.page)
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        if !item.read {
                            Button("Okundu") { Task { await markRead(item) } }
                                .tint(PusulaTheme.accent)
                        }
                    }
            }
        }
        .listStyle(.plain)
        .overlay {
            if refreshRequest.isLoading && !hasLoaded {
                ProgressView("common.loading")
            } else if hasLoaded && loadError == nil && notifications.isEmpty {
                ContentUnavailableView("Bildirim yok", systemImage: "bell.slash",
                                       description: Text("Önemli operasyon hareketleri burada görünür."))
                    .allowsHitTesting(false)
            }
        }
        .refreshable { await load() }
        .background(PusulaTheme.page)
        .navigationTitle("Bildirimler")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) { Button("Kapat") { dismiss() } }
            ToolbarItem(placement: .topBarTrailing) {
                if notifications.contains(where: { !$0.read }) {
                    Button("Tümünü Okundu Yap") { Task { await markAllRead() } }
                        .font(.caption.weight(.semibold))
                }
            }
        }
        .task { await load() }
        .onReceive(NotificationCenter.default.publisher(for:.pusulaAdminNotificationReceived)){ _ in
            Task { await load();await onChanged() }
        }
        .onDisappear { refreshRequest.invalidate() }
        .alert("Bildirimler yüklenemedi", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("Tamam", role: .cancel) { errorMessage = nil }
        } message: { Text(errorMessage ?? "Bilinmeyen hata") }
    }

    private func notificationRow(_ item: AdminNotificationDTO) -> some View {
        HStack(alignment: .top, spacing: 12) {
            ZStack {
                Circle().fill(iconColor(item).opacity(0.12)).frame(width: 40, height: 40)
                Image(systemName: iconName(item)).foregroundStyle(iconColor(item))
            }
            VStack(alignment: .leading, spacing: 4) {
                HStack(alignment: .firstTextBaseline) {
                    Text(item.title).font(.subheadline.weight(item.read ? .medium : .semibold))
                    Spacer(minLength: 8)
                    Text(formattedDate(item.createdAt)).font(.caption2).foregroundStyle(.secondary)
                }
                Text(item.message).font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.leading)
            }
            if !item.read { Circle().fill(PusulaTheme.accent).frame(width: 7, height: 7).padding(.top, 5) }
        }
        .padding(.vertical, 7)
        .contentShape(Rectangle())
    }

    private func open(_ item: AdminNotificationDTO) {
        Task {
            if !item.read { await markRead(item) }
            if let reference = item.referenceType, reference.hasPrefix("NETWORK_"), let id = item.referenceId {
                await MainActor.run { dismiss(); AppNavigation.shared.openNetwork(referenceType: reference, referenceId: id) }
                return
            }
            if item.referenceType == "TICKET", let id = item.referenceId {
                await MainActor.run {
                    AppNavigation.shared.openTicket(id: id)
                    dismiss()
                }
            }
        }
    }

    private func markRead(_ item: AdminNotificationDTO) async {
        do {
            let updated = try await AdminNotificationService.markRead(id: item.id)
            await MainActor.run { replace(updated) }
            await onChanged()
        } catch { await MainActor.run { errorMessage = error.localizedDescription } }
    }

    private func markAllRead() async {
        do {
            try await AdminNotificationService.markAllRead()
            await MainActor.run { notifications = notifications.map { item in
                AdminNotificationDTO(id: item.id, title: item.title, message: item.message, severity: item.severity,
                    category: item.category, referenceType: item.referenceType, referenceId: item.referenceId,
                    read: true, createdAt: item.createdAt)
            } }
            await onChanged()
        } catch { await MainActor.run { errorMessage = error.localizedDescription } }
    }

    @MainActor
    private func load() async {
        guard let snapshot = SessionManager.shared.authenticatedSnapshot,
              let request = refreshRequest.begin(for: snapshot) else { return }
        defer { refreshRequest.finish(request) }
        do {
            let loaded = try await AdminNotificationService.list(authToken: snapshot.token)
            try Task.checkCancellation()
            guard refreshRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            notifications = loaded
            hasLoaded = true
            loadError = nil
        } catch {
            guard !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled),
                  refreshRequest.accepts(request, session: SessionManager.shared.authenticatedSnapshot, isCancelled: Task.isCancelled) else { return }
            loadError = error.localizedDescription
        }
    }

    private func replace(_ updated: AdminNotificationDTO) {
        guard let index = notifications.firstIndex(where: { $0.id == updated.id }) else { return }
        notifications[index] = updated
    }

    private func iconName(_ item: AdminNotificationDTO) -> String {
        if item.referenceType=="SUPPORT_TICKET" {return "bubble.left.and.text.bubble.right"}
        switch item.category {
        case "NEW_SERVICE": return "plus.circle"
        case "SERVICE_RESCHEDULED": return "calendar.badge.clock"
        case "SERVICE_COMPLETED": return "checkmark.circle"
        case "CRITICAL_STOCK": return "shippingbox"
        case "IMPORTANT_NOTE": return "note.text.badge.plus"
        default: return "bell"
        }
    }

    private func iconColor(_ item: AdminNotificationDTO) -> Color {
        item.severity == "CRITICAL" ? .red : (item.severity == "WARNING" ? .orange : PusulaTheme.accent)
    }

    private func formattedDate(_ raw: String) -> String {
        let input = ISO8601DateFormatter()
        let date = input.date(from: raw) ?? {
            let formatter = DateFormatter(); formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.dateFormat = "yyyy-MM-dd'T'HH:mm:ss.SSSSSS"; return formatter.date(from: raw)
        }()
        guard let date else { return "" }
        return date.formatted(.relative(presentation: .named))
    }
}
