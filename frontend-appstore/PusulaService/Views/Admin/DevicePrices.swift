import SwiftUI

struct DevicePriceInput: View {
    let title: String
    @Binding var draft: PriceDraft

    var body: some View {
        HStack {
            TextField(title, text: $draft.amount).keyboardType(.decimalPad)
            Picker("Para birimi", selection: Binding(
                get: { draft.currency },
                set: { code in
                    if code != draft.currency { draft.rate = ""; draft.currency = code }
                }
            )) {
                ForEach(PriceDraft.codes, id: \.self) { code in Text(code).tag(code) }
            }.labelsHidden().pickerStyle(.menu)
        }
        if draft.currency != "TRY" {
            LabeledContent("1 \(draft.currency) kaç TL?") {
                TextField("Kur", text: $draft.rate)
                    .keyboardType(.decimalPad).multilineTextAlignment(.trailing)
            }
            if let price = draft.price {
                LabeledContent("TL karşılığı", value: price.lira.formatted(.currency(code: "TRY")))
                    .font(.subheadline)
            } else {
                Text("Geçerli tutar ve pozitif kur girin (en fazla 6 ondalık).")
                    .font(.caption).foregroundStyle(.secondary)
            }
        } else if !draft.amount.isEmpty && draft.price == nil {
            Text("Fiyat en fazla 2 ondalık basamak içerebilir.").font(.caption).foregroundStyle(.red)
        }
    }
}

struct DevicePriceList: View {
    let onChange: () -> Void
    @ObservedObject private var session = SessionManager.shared
    @State private var devices: [QuoteDevice] = []
    @State private var search = ""
    @State private var loading = true
    @State private var error = false
    @State private var attempt = 0

    var body: some View {
        List {
            if loading {
                ProgressView("Cihazlar yükleniyor…")
            } else if error {
                Text("Cihazlar yüklenemedi.")
                Button("Tekrar dene") { attempt += 1 }
            } else {
                let visible = devices.filter {
                    search.isEmpty || ($0.brand + " " + $0.model).localizedCaseInsensitiveContains(search)
                }
                if visible.isEmpty { Text("Cihaz bulunamadı.") }
                ForEach(visible) { row in
                    NavigationLink {
                        DevicePriceEditor(device: row) { updated in
                            if let index = devices.firstIndex(where: { $0.id == updated.id }) {
                                devices[index] = updated
                            }
                            onChange()
                        }
                    } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(row.brand + " " + row.model)
                            if let price = row.sellingPrice {
                                Text("Satış: " + (row.sellingFx?.display() ?? price.formatted(.currency(code: "TRY"))))
                                    .foregroundStyle(.secondary).font(.caption)
                            }
                        }
                    }
                }
            }
        }
        .navigationTitle("Cihaz fiyatları")
        .searchable(text: $search, prompt: "Marka veya model")
        .task(id: "\(session.authenticatedSnapshot?.revision.uuidString ?? "")-\(attempt)") {
            devices = []; loading = true; error = false
            guard session.isAdmin, let snapshot = session.authenticatedSnapshot else { loading = false; return }
            do {
                let rows: [QuoteDevice] = try await NetworkManager.shared.request(.GET,
                    path: "/api/commercial-devices", authTokenOverride: snapshot.token)
                guard !Task.isCancelled, session.isCurrent(snapshot) else { return }
                devices = rows
            } catch {
                guard !Task.isCancelled, session.isCurrent(snapshot) else { return }
                self.error = true
            }
            loading = false
        }
    }
}

private struct DevicePriceEditor: View {
    let device: QuoteDevice
    let onSaved: (QuoteDevice) -> Void
    @ObservedObject private var session = SessionManager.shared
    @Environment(\.dismiss) private var dismiss
    @State private var buy: PriceDraft
    @State private var sell: PriceDraft
    @State private var busy = false
    @State private var failure = false

    init(device: QuoteDevice, onSaved: @escaping (QuoteDevice) -> Void) {
        self.device = device
        self.onSaved = onSaved
        _buy = State(initialValue: PriceDraft(fx: device.buyingFx, lira: device.buyingPrice))
        _sell = State(initialValue: PriceDraft(fx: device.sellingFx, lira: device.sellingPrice))
    }

    var body: some View {
        Form {
            Section("Alış fiyatı") { DevicePriceInput(title: "Alış tutarı", draft: $buy) }
            Section("Satış fiyatı") { DevicePriceInput(title: "Satış tutarı", draft: $sell) }
            Text("Daha önce kaydedilen tekliflerin fiyatları değişmez.").font(.footnote)
            if failure { Text("Fiyatlar kaydedilemedi. Tekrar deneyin.").foregroundStyle(.red) }
            Button(busy ? "Kaydediliyor…" : "Kaydet") { Task { await save() } }
                .disabled(buy.price == nil || sell.price == nil || !session.isAdmin || session.isReadOnly)
        }
        .disabled(busy)
        .navigationTitle(device.brand + " " + device.model)
        .pusulaKeyboardDismissal()
    }

    @MainActor private func save() async {
        guard !busy, session.isAdmin, !session.isReadOnly, let snapshot = session.authenticatedSnapshot,
              let buying = buy.price, let selling = sell.price else { return }
        busy = true; failure = false
        defer { busy = false }
        do {
            let row: QuoteDevice = try await NetworkManager.shared.request(.PUT,
                path: "/api/commercial-devices/\(device.id)/prices",
                body: DevicePriceChange(buyingFx: buying, sellingFx: selling), authTokenOverride: snapshot.token)
            guard session.isCurrent(snapshot), row.id == device.id else { return }
            onSaved(row)
            dismiss()
        } catch {
            if session.isCurrent(snapshot) { failure = true }
        }
    }
}
