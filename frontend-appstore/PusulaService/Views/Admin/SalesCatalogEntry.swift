import SwiftUI

/// The same customer-bound retail checkout handles both entry points.
struct SalesCatalogEntry:View {
    @ObservedObject private var session=SessionManager.shared
    @State private var products:[StoreProduct]=[]
    @State private var loading=true
    @State private var query = ""
    @State private var message = ""
    @State private var attempt=0
    var body:some View {
        List {
            Section {
                NavigationLink("Müşteriden başlayarak satış yap"){CustomerWorkspacePicker(workspace:.sales)}
            }
            Section("Üründen başlayarak satış yap") {
                if loading {ProgressView("Katalog yükleniyor…")}
                else if !message.isEmpty {Text(message);Button("Tekrar dene"){attempt+=1}}
                else {
                    let visible=products.filter{query.isEmpty || $0.label.localizedCaseInsensitiveContains(query)}
                    if visible.isEmpty {Text(products.isEmpty ? "Katalogda satılabilir ürün yok." : "Eşleşen ürün bulunamadı.")}
                    ForEach(visible,id:\.choice){p in
                        NavigationLink {
                            CustomerWorkspacePicker(workspace:.sales,presetProduct:p.choice)
                        } label: {
                            VStack(alignment:.leading) {
                                Text(p.label)
                                Text("\(p.kind=="DEVICE" ? "Cihaz" : "Parça") · \(p.price.formatted(.currency(code:"TRY"))) · Stok: \(p.stock.formatted())")
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }.disabled(p.stock<=0)
                    }
                }
            }
        }.navigationTitle("Cihaz ve parça satışı").searchable(text:$query,prompt:"Katalogda ara")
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
