import SwiftUI

/// Only mounted while the customer card's finance tab is selected.
struct CustomerBalanceSection: View {
    let customerID: Int
    @ObservedObject private var session = SessionManager.shared
    @State private var refreshID = UUID()
    @State private var loadedKey: ReadKey?
    @State private var state: LoadState = .loading

    private struct ReadKey: Equatable {
        let customerID: Int
        let session: AuthenticatedSessionSnapshot
        let refreshID: UUID
    }

    private enum LoadState {
        case loading
        case noAccount
        case ready(CustomerLedger)
        case failure(balance: Decimal?)
    }

    private var readKey: ReadKey? {
        guard session.isAdmin, session.isFeatureEnabled("FINANCE_MODULE"),
              let snapshot = session.authenticatedSnapshot else { return nil }
        return ReadKey(customerID: customerID, session: snapshot, refreshID: refreshID)
    }

    var body: some View {
        if let key = readKey {
            Section {
                switch (loadedKey == key ? state : .loading) {
                case .loading:
                    ProgressView("Cari hesap yükleniyor…")
                        .frame(maxWidth: .infinity)
                case .noAccount:
                    Label("Bu müşterinin cari hesabı yok.", systemImage: "wallet.bifold")
                        .foregroundStyle(.secondary)
                case .failure(let balance):
                    if let balance { balanceRow(balance) }
                    ReadLoadFailureView(
                        message: "Cari hareketler yüklenemedi. Bağlantınızı kontrol edip yeniden deneyin.",
                        identifier: "customer.balance"
                    ) { refreshID = UUID() }
                case .ready(let ledger):
                    summary(ledger)
                    if ledger.transactions.isEmpty {
                        Text("Henüz cari hareket yok.").foregroundStyle(.secondary)
                    } else {
                        Text("Cari hareketler · \(ledger.transactions.count)")
                            .font(.subheadline.weight(.semibold))
                        ForEach(ledger.transactions) { entry in
                            movement(entry)
                        }
                    }
                }
            } header: {
                HStack {
                    Text("Cari özet")
                    Spacer()
                    Button { refreshID = UUID() } label: {
                        Label("Yenile", systemImage: "arrow.clockwise")
                    }
                    .buttonStyle(.borderless)
                    .disabled(loadedKey != key)
                    .accessibilityIdentifier("customer.balance.refresh")
                }
                .textCase(nil)
            }
            .task(id: key) { await load(key) }
        }
    }

    private func balanceRow(_ amount: Decimal) -> some View {
        LabeledContent("Kalan bakiye") {
            Text(money(amount))
                .monospacedDigit()
                .foregroundStyle(amount > 0 ? Color.orange : PusulaTheme.accent)
        }
        .font(.headline)
        .accessibilityIdentifier("customer.balance.remaining")
    }

    private func summary(_ ledger: CustomerLedger) -> some View {
        let totals = ledger.totals
        return VStack(spacing: 10) {
            balanceRow(ledger.currentBalance)
            Divider()
            LabeledContent("Toplam borçlandırma", value: money(totals.charges))
            LabeledContent("Toplam tahsilat", value: money(totals.payments))
            if totals.discounts != 0 {
                LabeledContent("İndirim", value: money(totals.discounts))
            }
            if totals.reversals != 0 {
                LabeledContent("İptal edilen borç", value: money(totals.reversals))
            }
            if totals.adjustments != 0 {
                LabeledContent("Net düzeltme", value: money(totals.adjustments))
            }
        }
        .font(.subheadline)
        .monospacedDigit()
        .padding(.vertical, 6)
    }

    private func movement(_ entry: CustomerLedger.Entry) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            LabeledContent(entry.title) {
                Text((entry.amount > 0 ? "+" : "") + money(entry.amount))
                    .foregroundStyle(entry.amount > 0 ? Color.orange : Color.green)
            }
            .font(.subheadline.weight(.semibold))
            if let description = entry.description, !description.isEmpty {
                Text(description).font(.subheadline)
            }
            LabeledContent(day(entry.effectiveDate), value: "Bakiye " + money(entry.balanceAfter))
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .monospacedDigit()
        .padding(.vertical, 3)
    }

    private func money(_ value: Decimal) -> String {
        value.formatted(.currency(code: "TRY").locale(Locale(identifier: "tr_TR")))
    }

    private func day(_ raw: String) -> String {
        guard let date = BusinessDateParser.parse(raw) else { return raw }
        let c = BusinessDateParser.calendar.dateComponents([.day, .month, .year], from: date)
        guard let day = c.day, let month = c.month, let year = c.year else { return raw }
        return String(format: "%02d.%02d.%04d", day, month, year)
    }

    @MainActor
    private func load(_ key: ReadKey) async {
        guard loadedKey != key, key == readKey, !Task.isCancelled else { return }
        var fallbackBalance: Decimal?
        do {
            let account = try await reference(key)
            guard key == readKey, !Task.isCancelled else { return }
            if let account {
                fallbackBalance = account.balance
                let ledger: CustomerLedger = try await NetworkManager.shared.request(
                    .GET, path: "/api/current-accounts/\(account.id)/history",
                    authTokenOverride: key.session.token
                )
                guard key == readKey, !Task.isCancelled else { return }
                guard ledger.matches(customerID: key.customerID, accountID: account.id) else {
                    fallbackBalance = nil
                    throw NetworkError.invalidResponse
                }
                state = .ready(ledger)
            } else {
                state = .noAccount
            }
        } catch {
            guard key == readKey, !LoadCancellationPolicy.isCancellation(error, taskIsCancelled: Task.isCancelled)
            else { return }
            state = .failure(balance: fallbackBalance)
        }
        loadedKey = key
    }

    @MainActor
    private func reference(_ key: ReadKey) async throws -> CustomerLedgerReference? {
        do {
            let direct: CustomerLedgerReference = try await NetworkManager.shared.request(
                .GET, path: "/api/current-accounts/by-customer/\(key.customerID)",
                authTokenOverride: key.session.token
            )
            if direct.matches(customerID: key.customerID, companyID: key.session.companyId) { return direct }
            // A conflicting owner must never be hidden by a retry.
            guard direct.customerId == nil, direct.customer?.id == nil,
                  direct.companyId == nil || direct.companyId == key.session.companyId
            else { throw NetworkError.invalidResponse }
        } catch NetworkError.serverError(404) {
            return nil
        } catch NetworkError.serverError(500) {
            // Some backend versions cannot serialize the lazy customer association.
        }
        guard key == readKey, !Task.isCancelled else { throw CancellationError() }
        let accounts: [CustomerLedgerReference] = try await NetworkManager.shared.request(
            .GET, path: "/api/current-accounts", authTokenOverride: key.session.token
        )
        return accounts.first { $0.matches(customerID: key.customerID, companyID: key.session.companyId) }
    }
}
