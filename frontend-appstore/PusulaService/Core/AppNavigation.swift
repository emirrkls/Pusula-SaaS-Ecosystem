import SwiftUI
import OSLog

/// Shared navigation state between admin dashboard and tab shell.
@MainActor
final class AppNavigation: ObservableObject {
    static let shared = AppNavigation()
    
    @Published var adminSelectedTab: AdminTab = .overview
    @Published var operationFilter: String?
    @Published var networkDestination: NetworkNotificationRoute?
    @Published var supportDestination: SupportRoute?
    private var pendingSupport: SupportRoute?
    @Published private(set) var ticketQueue = TicketNavigationQueue()
    @Published private(set) var isSceneActive = false
    @Published private(set) var isSessionReady = false
    @Published private(set) var isRootPresentationBlocked = true
    private var pendingNetworkDestination: NetworkNotificationRoute?
    private let logger = Logger(subsystem: "com.pusula.service", category: "Navigation")

    var pendingTicketRequest: TicketNavigationRequest? { ticketQueue.pending }
    var pendingTicketId: Int? { pendingTicketRequest?.ticketId }
    var canNavigate: Bool { isSceneActive && isSessionReady && !isRootPresentationBlocked }

    func setSceneActive(_ active: Bool) {
        if isSceneActive != active { isSceneActive = active }
        activatePendingDestination()
    }

    func updateReadiness(authenticated: Bool, restoring: Bool, blocked: Bool) {
        let ready = authenticated && !restoring
        if isSessionReady != ready { isSessionReady = ready }
        if isRootPresentationBlocked != blocked { isRootPresentationBlocked = blocked }
        activatePendingDestination()
    }

    func receive(_ destination: PushNavigationDestination) {
        pendingSupport=nil
        switch destination {
        case .support(let route):
            ticketQueue.reset()
            pendingNetworkDestination=nil
            pendingSupport=route
            activatePendingDestination()
        case .ticket(let id): openTicket(id: id)
        case .network(let reference, let id): openNetwork(referenceType: reference, referenceId: id)
        }
    }

    func openNetwork(referenceType: String, referenceId: Int) {
        guard let destination = NetworkNotificationRoute(referenceType: referenceType, referenceId: referenceId) else { return }
        ticketQueue.reset()
        pendingSupport=nil
        pendingNetworkDestination = destination
        activatePendingDestination()
    }

    private func activatePendingDestination() {
        if canNavigate,let target=pendingSupport {
            pendingSupport=nil
            let session=SessionManager.shared
            if target.matches(companyId:session.companyId,token:session.token) { supportDestination=target }
            return
        }
        guard canNavigate, SessionManager.shared.isAdmin,
              let destination = pendingNetworkDestination else { return }
        adminSelectedTab = .overview
        networkDestination = destination
        pendingNetworkDestination = nil
    }
    
    func openOperations(with filter: String) {
        operationFilter = filter
        adminSelectedTab = .operations
    }
    
    func consumeOperationFilter() -> String? {
        defer { operationFilter = nil }
        return operationFilter
    }

    func openTicket(id: Int) {
        guard id > 0 else { return }
        pendingSupport=nil
        pendingNetworkDestination = nil
        ticketQueue.enqueue(ticketId: id, companyId: SessionManager.shared.companyId)
        logger.info("Ticket navigation queued; presentation will wait for readiness")
    }

    func acknowledgeTicket(_ request: TicketNavigationRequest) {
        guard ticketQueue.pending?.id == request.id else { return }
        ticketQueue.acknowledge(request)
        logger.info("Ticket navigation consumed by the visible detail screen")
    }

    func resetForLogout() {
        pendingSupport=nil
        supportDestination=nil
        isSessionReady = false
        ticketQueue.reset()
        pendingNetworkDestination = nil
        networkDestination = nil
        operationFilter = nil
        adminSelectedTab = .overview
    }
}

enum AdminTab: Hashable {
    case overview
    case operations
    case more
    case finance
    case account
}
