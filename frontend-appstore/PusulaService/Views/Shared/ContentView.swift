import SwiftUI

/// Root content view — routes between login and the role-based dashboard.
struct ContentView: View {
    @StateObject private var session = SessionManager.shared
    @StateObject private var onboarding = OnboardingManager.shared
    @ObservedObject private var navigation = AppNavigation.shared
    @ObservedObject private var guideTour = GuideTourRuntime.shared
    @State private var showPlanUpgrade = false
    @State private var isRootSheetPresented = false
    @State private var onboardingTargetFrames: [OnboardingTarget: CGRect] = [:]
    
    var body: some View {
        Group {
            if session.isRestoringSession {
                sessionRestoreView
            } else if session.isAuthenticated {
                mainView
            } else {
                LoginView()
            }
        }
        .tint(PusulaTheme.accent)
        .task(id: session.patronTrial) {
            while !Task.isCancelled {
                var delay = 900.0
                if let value = session.patronTrial?.endsAt, session.trialDaysRemaining != nil {
                    let parser = ISO8601DateFormatter()
                    parser.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
                    if let end = parser.date(from: value) ?? ISO8601DateFormatter().date(from: value),
                       end.timeIntervalSinceNow > 0 {
                        delay = min(delay, end.timeIntervalSinceNow + 1)
                    }
                }
                do { try await Task.sleep(nanoseconds: UInt64(max(1, delay) * 1_000_000_000)) }
                catch { return }
                if navigation.isSceneActive && !guideTour.isActive && session.isAuthenticated {
                    await session.refreshSubscriptionContext()
                }
            }
        }
        .animation(.easeInOut(duration: 0.3), value: session.isAuthenticated)
        .sheet(item:$navigation.supportDestination) { target in
            NavigationStack {
                SupportCenterView(initialID:target.id)
                    .toolbar { ToolbarItem(placement:.cancellationAction) {
                        Button("Kapat") { navigation.supportDestination=nil }
                    } }
            }
        }
        .sheet(isPresented: $showPlanUpgrade, onDismiss: { isRootSheetPresented = false }) {
            NavigationStack { PlanUpgradeView() }
                .onAppear { isRootSheetPresented = true }
        }
        .fullScreenCover(isPresented: $onboarding.isShowingIntro, onDismiss: { isRootSheetPresented = false }) {
            WelcomeOnboardingView(onboarding: onboarding)
                .onAppear { isRootSheetPresented = true }
        }
        .overlay {
            if session.isAuthenticated && onboarding.isTourActive {
                OnboardingCoachOverlay(
                    onboarding: onboarding,
                    targetFrames: onboardingTargetFrames
                )
                    .zIndex(100)
            }
        }
        .onPreferenceChange(OnboardingTargetFramePreferenceKey.self) { frames in
            onboardingTargetFrames = frames
        }
        .onAppear {
            startOnboardingIfNeeded()
            updateNavigationReadiness()
        }
        .task { session.tryRestoreSession() }
        .onChange(of: rootReadiness) { _, _ in updateNavigationReadiness() }
        .onChange(of:guideTour.isActive) { _,_ in updateNavigationReadiness() }
        .onDisappear {
            navigation.updateReadiness(authenticated: false, restoring: true, blocked: true)
        }
        .onChange(of: session.isAuthenticated) { _, isAuthenticated in
            if isAuthenticated {
                startOnboardingIfNeeded()
            } else {
                onboarding.cancelRoleTour()
                guideTour.end(guideTour.activeLease)
            }
        }
        .onChange(of: onboarding.isShowingIntro) { _, isShowingIntro in
            if !isShowingIntro {
                startOnboardingIfNeeded()
            }
        }
    }

    private var rootReadiness: TicketPresentationReadiness {
        TicketPresentationReadiness(
            isAuthenticated: session.isAuthenticated,
            isRestoringSession: session.isRestoringSession,
            isSceneActive: navigation.isSceneActive,
            isScreenVisible: true,
            isPresentationBlocked: onboarding.isShowingIntro || onboarding.isTourActive
                || showPlanUpgrade || isRootSheetPresented || guideTour.isActive
        )
    }

    private func updateNavigationReadiness() {
        navigation.updateReadiness(
            authenticated: rootReadiness.isAuthenticated,
            restoring: rootReadiness.isRestoringSession,
            blocked: rootReadiness.isPresentationBlocked
        )
    }
    
    @ViewBuilder
    private var mainView: some View {
        if session.isTechnician {
            ZStack(alignment: .top) {
                TechnicianTabView(onboarding: onboarding)
                sessionBanners
            }
        } else if session.isAdmin {
            ZStack(alignment: .top) {
                AdminTabView(onboarding: onboarding)
                sessionBanners
            }
        } else {
            ContentUnavailableView(
                "Desteklenmeyen kullanıcı rolü",
                systemImage: "person.crop.circle.badge.exclamationmark",
                description: Text("Bu hesap mobil uygulamada kullanılamıyor.")
            )
            .safeAreaInset(edge: .bottom) {
                Button("Oturumu Kapat") { session.logout() }
                    .buttonStyle(.borderedProminent)
                    .padding()
            }
        }
    }

    private var sessionRestoreView: some View {
        VStack(spacing: 16) {
            PusulaBrandMark(size: 52)
            if session.restoreNeedsRetry {
                Image(systemName: "wifi.exclamationmark").font(.title)
                Text("session.restore_retry_message")
                    .font(.subheadline).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                Button("session.retry") { session.retrySessionRestore() }
                    .buttonStyle(.borderedProminent)
                    .accessibilityIdentifier("session.restore.retry")
                Button("session.other_account") { session.logout() }
                    .buttonStyle(.bordered)
            } else {
                ProgressView().tint(PusulaTheme.accent)
                Text("session.restoring")
                    .font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(PusulaTheme.page)
    }

    @ViewBuilder
    private var sessionBanners: some View {
        VStack(spacing: 6) {
            if session.isReadOnly { readOnlyBanner }
            if session.showTrialBanner { trialBanner }
        }
        .padding(.horizontal, 12)
        .padding(.top, 4)
    }
    
    private var trialBanner: some View {
        HStack {
            Image(systemName: "clock.badge.exclamationmark")
            Text("Deneme süreniz \(session.trialDaysRemaining ?? 0) gün sonra bitiyor")
                .font(.caption.weight(.medium))
            Spacer()
            if session.isAdmin {
                Button { showPlanUpgrade = true } label: {
                    Image(systemName: "arrow.up.right")
                        .font(.caption.weight(.bold))
                }
                .accessibilityLabel("Paketi yükselt")
            }
        }
        .padding(.horizontal, 12)
        .frame(minHeight: 36)
        .background(PusulaTheme.raisedSurface)
        .overlay {
            RoundedRectangle(cornerRadius: PusulaTheme.radius)
                .stroke(.orange.opacity(0.35), lineWidth: 1)
        }
        .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
        .foregroundColor(.orange)
    }
    
    private var readOnlyBanner: some View {
        HStack {
            Image(systemName: "exclamationmark.triangle.fill")
            Text("Aboneliğiniz sona erdi. Sadece görüntüleme modundasınız.")
                .font(.caption.weight(.medium))
            Spacer()
        }
        .padding(.horizontal, 12)
        .frame(minHeight: 36)
        .background(PusulaTheme.raisedSurface)
        .overlay {
            RoundedRectangle(cornerRadius: PusulaTheme.radius)
                .stroke(.red.opacity(0.35), lineWidth: 1)
        }
        .clipShape(RoundedRectangle(cornerRadius: PusulaTheme.radius))
        .foregroundColor(.red)
    }

    private func startOnboardingIfNeeded() {
        guard session.isAuthenticated else { return }
        onboarding.startRoleTourIfNeeded(
            role: session.role,
            accountIdentifier: session.onboardingAccountIdentifier,
            serverVersion: session.onboardingVersion
        )
    }
}

// MARK: - Technician Tab View (Android: İşlerim + Hesap)

struct TechnicianTabView: View {
    @ObservedObject var onboarding: OnboardingManager
    @ObservedObject private var navigation = AppNavigation.shared
    @ObservedObject private var session = SessionManager.shared
    @State private var selectedTab: TechnicianTab = .jobs

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                TicketListView()
            }
            .tabItem {
                Label("İşlerim", systemImage: "wrench.and.screwdriver")
            }
            .tag(TechnicianTab.jobs)
            if session.isFeatureEnabled("BASIC_INVENTORY") {
                NavigationStack { FieldStockView() }.tabItem{Label("Stok",systemImage:"shippingbox")}.tag(TechnicianTab.stock)
            }
            if session.isFeatureEnabled("COMMERCIAL_DEVICES") && !session.isReadOnly {
                NavigationStack { SalesCatalogEntry() }.tabItem{Label("Satış",systemImage:"cart")}.tag(TechnicianTab.sales)
            }
            
            NavigationStack {
                ProfileView()
            }
            .tabItem {
                Label("Hesap", systemImage: "person.circle")
            }
            .tag(TechnicianTab.account)
        }
        .tint(PusulaTheme.accent)
        .onAppear { routePendingTicketOrOnboarding() }
        .onChange(of: selectedTab) { _, _ in PusulaKeyboard.dismiss() }
        .onChange(of: ticketRouteSignal) { _, request in
            if request != nil { selectedTab = .jobs }
        }
        .onChange(of: onboarding.currentStepIndex) { _, _ in routeOnboardingStep() }
        .onChange(of: onboarding.activeRole) { _, _ in routeOnboardingStep() }
    }

    private var ticketRouteSignal: UUID? {
        navigation.canNavigate ? navigation.pendingTicketRequest?.id : nil
    }

    private func routePendingTicketOrOnboarding() {
        if ticketRouteSignal != nil { selectedTab = .jobs }
        else { routeOnboardingStep() }
    }

    private func routeOnboardingStep() {
        guard let destination = onboarding.currentStep?.destination,
              case let .technician(tab) = destination else { return }
        selectedTab = tab
    }
}

// MARK: - Admin Tab View (Android: Özet, Operasyon, Diğer, Finans, Hesap)

struct AdminTabView: View {
    @ObservedObject var onboarding: OnboardingManager
    @StateObject private var session = SessionManager.shared
    @StateObject private var navigation = AppNavigation.shared
    @State private var selectedTab: AdminTab = .overview
    @State private var lastRealTab: AdminTab = .overview
    @State private var showQuickActions = false
    @State private var quickActionDestination: QuickAction?
    @State private var isQuickActionSheetPresented = false
    
    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                AdminDashboardView()
            }
            .tabItem { Label("Özet", systemImage: "chart.bar") }
            .tag(AdminTab.overview)
            
            NavigationStack {
                TicketListView(
                    requestedFilter: navigation.operationFilter,
                    onRequestedFilterApplied: { navigation.operationFilter = nil },
                    isNavigationBlocked: showQuickActions || quickActionDestination != nil || isQuickActionSheetPresented
                )
            }
            .tabItem { Label("Operasyon", systemImage: "list.clipboard") }
            .tag(AdminTab.operations)
            
            Color.clear
                .tabItem { Label("Diğer", systemImage: "plus.circle.fill") }
                .tag(AdminTab.more)
            
            NavigationStack {
                FinanceView()
            }
            .tabItem { Label("Finans", systemImage: "turkishlirasign.circle") }
            .tag(AdminTab.finance)
            .featureGated("FINANCE_MODULE")
            
            NavigationStack {
                SettingsView()
            }
            .tabItem { Label("Hesap", systemImage: "gearshape") }
            .tag(AdminTab.account)
        }
        .tint(PusulaTheme.accent)
        .onChange(of: selectedTab) { oldValue, newValue in
            PusulaKeyboard.dismiss()
            if newValue == .more {
                showQuickActions = true
                selectedTab = lastRealTab
            } else {
                lastRealTab = newValue
                navigation.adminSelectedTab = newValue
            }
        }
        .onChange(of: navigation.adminSelectedTab) { _, newValue in
            if newValue != .more {
                selectedTab = newValue
            }
        }
        .confirmationDialog("Diğer Modüller", isPresented: $showQuickActions, titleVisibility: .visible) {
            Button("Müşteriler") { quickActionDestination = .customers }
            Button("Teklifler") { quickActionDestination = .proposals }
            if session.isAdmin && session.isFeatureEnabled("SERVICE_TICKETS") { Button("Bakım takibi") { quickActionDestination = .maintenance } }
            if session.isFeatureEnabled("CUSTOMER_MANAGEMENT") {
                Button("Garanti takibi") { quickActionDestination = .warranties }
            }
            if session.isFeatureEnabled("COMMERCIAL_DEVICES") && !session.isReadOnly {
                Button("Satış") { quickActionDestination = .sales }
            }
            if session.isFeatureEnabled("BASIC_INVENTORY") {
                Button("Stok") { quickActionDestination = .catalog }
            }
            Button("Servis Görselleri") { quickActionDestination = .serviceQuality }
            Button("İptal", role: .cancel) { }
        }
        .sheet(item: $quickActionDestination, onDismiss: { isQuickActionSheetPresented = false }) { destination in
            NavigationStack {
                quickActionView(for: destination)
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("Kapat") { quickActionDestination = nil }
                        }
                    }
            }
            .onAppear { isQuickActionSheetPresented = true }
        }
        .onAppear {
            if ticketRouteSignal != nil { selectedTab = .operations }
            else { routeOnboardingStep() }
        }
        .onChange(of: ticketRouteSignal) { _, request in
            if request != nil { selectedTab = .operations }
        }
        .onChange(of: onboarding.currentStepIndex) { _, _ in routeOnboardingStep() }
        .onChange(of: onboarding.activeRole) { _, _ in routeOnboardingStep() }
    }

    private var ticketRouteSignal: UUID? {
        navigation.canNavigate ? navigation.pendingTicketRequest?.id : nil
    }
    
    @ViewBuilder
    private func quickActionView(for destination: QuickAction) -> some View {
        switch destination {
        case .customers: CustomerView()
        case .maintenance: MaintenanceOfficeView()
        case .sales: SalesCatalogEntry()
        case .warranties: CustomerWorkspacePicker(workspace:.warranties)
        case .proposals: ProposalView()
        case .catalog: CatalogView()
        case .serviceQuality: ServiceQualityView()
        }
    }

    private func routeOnboardingStep() {
        guard let destination = onboarding.currentStep?.destination,
              case let .admin(tab) = destination else { return }
        selectedTab = tab
        if tab != .more {
            lastRealTab = tab
            navigation.adminSelectedTab = tab
        }
    }
}

enum QuickAction: String, Identifiable {
    case customers, proposals, catalog, serviceQuality, sales, warranties, maintenance
    var id: String { rawValue }
}

struct ContentView_Previews: PreviewProvider {
    static var previews: some View {
        ContentView()
    }
}
