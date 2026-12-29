import SwiftUI

struct FieldStockView:View {
    @State private var rows:[InventoryItemDTO]=[]
    @State private var query=""
    @State private var error=""
    var body:some View {
        List {
            if !error.isEmpty { Text(error);Button("Tekrar dene"){Task{await load()}} }
            let visible=rows.filter{query.isEmpty || $0.partName.localizedCaseInsensitiveContains(query) || ($0.barcode ?? "").contains(query)}
            if visible.isEmpty && error.isEmpty {Text("Gösterilecek stok yok.")}
            ForEach(visible){p in VStack(alignment:.leading){Text(p.partName);Text("Stok: \(p.quantity.formatted()) · Satış: \(p.sellPrice.map{$0.formatted(.currency(code:"TRY"))} ?? "Belirtilmedi")").font(.caption)}}
        }.navigationTitle("Stok").searchable(text:$query,prompt:"Parça adı veya barkod").task{await load()}.refreshable{await load()}
    }
    private func load() async {do{rows=try await TicketService.getInventory();error=""}catch{self.error="Stok yüklenemedi."}}
}

/// The same customer-bound retail checkout handles both entry points.
struct SalesCatalogEntry:View {
    @ObservedObject private var session=SessionManager.shared
    @State private var products:[StoreProduct]=[]
    @State private var selection="DEVICE"
    private var kind:String {session.isTechnician ? "PART":selection}
    @State private var loading=true
    @State private var query = ""
    @State private var message = ""
    @State private var attempt=0
    var body:some View {
        List {
            if !session.isTechnician {Picker("Satış türü",selection:$selection){Text("Cihaz").tag("DEVICE");Text("Yedek parça").tag("PART")}.pickerStyle(.segmented)}
            Section {
                if session.isAdmin && !session.isReadOnly && kind == "DEVICE" {
                    NavigationLink("Cihaz alış ve satış fiyatları") {
                        DevicePriceList { attempt += 1 }
                    }
                }
                NavigationLink("Müşteriden başlayarak satış yap"){CustomerWorkspacePicker(workspace:.sales,initialKind:kind)}
            }
            Section("Üründen başlayarak satış yap") {
                if loading {ProgressView("Katalog yükleniyor…")}
                else if !message.isEmpty {Text(message);Button("Tekrar dene"){attempt+=1}}
                else {
                    let visible=products.filter{$0.matches(kind,query)}
                    if visible.isEmpty {Text(products.isEmpty ? "Katalogda satılabilir ürün yok." : "Eşleşen ürün bulunamadı.")}
                    ForEach(visible,id:\.choice){p in
                        NavigationLink {
                            CustomerWorkspacePicker(workspace:.sales,presetProduct:p.choice,initialKind:kind)
                        } label: {
                            VStack(alignment:.leading) {
                                Text(p.label)
                                Text("\(p.kind=="DEVICE" ? "Cihaz" : "Parça") · \(p.priceLabel) · Stok: \(p.stock.formatted())")
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }.disabled(p.stock<=0)
                    }
                }
            }
        }.navigationTitle("Satış").searchable(text:$query,prompt:"Katalogda ara")
        .task(id:"\(session.authenticatedSnapshot?.revision.uuidString ?? "")-\(attempt)"){
            products=[];message="";loading=true
            guard let snap=session.authenticatedSnapshot else{loading=false;return}
            do{let list:[StoreProduct]=try await NetworkManager.shared.request(.GET,path:"/api/retail-sales/catalog",authTokenOverride:snap.token)
                guard !Task.isCancelled,session.isCurrent(snap) else{return};products=list
            }catch{guard !Task.isCancelled,session.isCurrent(snap) else{return};message="Ürün kataloğu yüklenemedi."}
            loading=false
        }
    }
}
